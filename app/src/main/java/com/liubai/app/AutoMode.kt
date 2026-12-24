package com.liubai.app

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.Log
import android.view.inputmethod.InputMethodManager
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 开关逻辑：
 *  - 总开关关：任何地方都不显示。
 *  - 总开关开 + 白名单模式：只在白名单软件里显示（靠无障碍服务识别前台软件）。
 *  - 总开关开 + 全局模式：始终显示。
 * 白名单横屏、竖屏各一份；“仅播放时显示”还要求该软件此刻在播放。
 */
object AutoMode {
    private const val TAG = "LiubaiAuto"
    private const val IME_CACHE_MS = 30_000L

    /** 临时盖在视频软件上、关闭后不一定再发窗口事件的系统弹窗：不算切换前台。 */
    private val TRANSIENT = setOf(
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.intentresolver")

    @Volatile private var foreground = ""
    /** 前台软件此刻是不是在小窗 / 分屏里（没占满屏幕）：遮罩按全屏算的，这时不显示。 */
    @Volatile private var floating = false
    private val focusIo = Executors.newSingleThreadExecutor()
    private val focusPending = AtomicBoolean(false)
    private val TOP_ACTIVITY = Regex("""ActivityRecord\{\S+ u\d+ ([\w.$]+)/\S+ t(\d+)""")
    private val TASK_MODE = Regex("""Task\{\S+ #(\d+) .*? mode=([\w-]+)""")
    @Volatile private var appContext: Context? = null
    /** 启动请求已发出但服务还没 onCreate：只看 running 会漏发停止。 */
    @Volatile private var requested = false
    @Volatile private var appsLand: Set<String>? = null
    @Volatile private var appsPort: Set<String>? = null
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    @Volatile private var imeCache: Set<String> = emptySet()
    private var imeCacheAt = -1L

    val hasForeground: Boolean get() = foreground.isNotEmpty()

    fun isMaster(c: Context) = c.prefs.getBoolean(Prefs.MASTER, false)
    fun isWhitelist(c: Context) = c.prefs.getBoolean(Prefs.WHITELIST, true)
    fun isPlayOnly(c: Context) = c.prefs.getBoolean(Prefs.PLAY_ONLY, true)

    fun setMaster(c: Context, on: Boolean) {
        c.prefs.edit().putBoolean(Prefs.MASTER, on).apply()
        evaluate(c)
        runCatching {
            TileService.requestListeningState(
                c.applicationContext, ComponentName(c, MaskTileService::class.java))
        }
    }

    /** 竖屏没单独设置过时沿用横屏那份。 */
    fun selectedApps(c: Context, portrait: Boolean): Set<String> {
        val sp = c.prefs
        val own = if (portrait) sp.getStringSet(Prefs.APPS_P, null) else null
        return HashSet(own ?: sp.getStringSet(Prefs.APPS, null) ?: DefaultApps.all)
    }

    private fun isSelected(c: Context, pkg: String, portrait: Boolean): Boolean {
        val cached = if (portrait) appsPort else appsLand
        val set = cached ?: selectedApps(c, portrait).also {
            if (portrait) appsPort = it else appsLand = it
        }
        return pkg in set
    }

    private fun ensureListener(c: Context) {
        if (prefListener != null) return
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == Prefs.APPS || key == Prefs.APPS_P) {
                appsLand = null
                appsPort = null
            }
        }
        prefListener = l
        c.prefs.registerOnSharedPreferenceChangeListener(l)
    }

    fun isAccessibilityEnabled(c: Context): Boolean = try {
        Settings.Secure.getInt(c.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1 &&
            containsComponent(
                Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                ComponentName(c, AutoAccessibilityService::class.java))
    } catch (e: Exception) {
        Log.w(TAG, "isAccessibilityEnabled failed", e)
        false
    }

    fun containsComponent(list: String?, me: ComponentName): Boolean =
        list.orEmpty().split(':').any { ComponentName.unflattenFromString(it.trim()) == me }

    fun onServiceGone(c: Context) {
        foreground = ""
        floating = false
        evaluate(c)
    }

    /** 后台软件的悬浮小窗 / 气泡多半是框架类，要忽略。 */
    fun onWindow(c: Context, pkg: String, className: CharSequence?) {
        val cls = className?.toString().orEmpty()
        if (cls.startsWith("android.widget.") || cls.startsWith("android.view.") ||
            cls.startsWith("android.inputmethodservice.")) return
        onForeground(c, pkg)
    }

    fun onForeground(c: Context, pkg: String) {
        if (pkg.isEmpty() || pkg == c.packageName) return
        if (pkg == "com.android.systemui" || pkg == "android") return
        if (pkg in TRANSIENT || isIme(c, pkg)) return
        foreground = pkg
        evaluate(c)
    }

    /**
     * 前台窗口的完整信息：哪个软件，以及它是不是占满屏幕。
     * 小窗 / 分屏恢复成全屏时没有新窗口出现，靠这里重新判断。
     */
    fun onFocus(c: Context, pkg: String, fullscreen: Boolean) {
        if (pkg.isEmpty() || pkg == c.packageName) return
        if (pkg == "com.android.systemui" || pkg == "android") return
        if (pkg in TRANSIENT || isIme(c, pkg)) return
        val changed = foreground != pkg || floating == fullscreen
        foreground = pkg
        floating = !fullscreen
        if (changed) evaluate(c)
    }

    /**
     * Shizuku 就绪时，读系统的前台任务和它的窗口模式（比无障碍的窗口列表更准）。
     * 异步执行，同时只排一次；读不出来就当没有，不影响无障碍那条路。
     */
    fun requestFocusCheck(c: Context) {
        val shell = PlaybackDetector.connectedShell ?: return
        if (!isMaster(c) || !isWhitelist(c)) return
        val app = c.applicationContext
        if (focusPending.getAndSet(true)) return
        focusIo.execute {
            focusPending.set(false)
            try {
                val (pkg, fullscreen) = parseFocus(shell.focusDump().orEmpty()) ?: return@execute
                onFocus(app, pkg, fullscreen)
            } catch (e: Exception) {
                Log.w(TAG, "focusDump failed", e)
            }
        }
    }

    private fun parseFocus(text: String): Pair<String, Boolean>? {
        val lines = text.lines()
        // topResumedActivity 优先，其次任意 ResumedActivity
        val top = lines.firstOrNull { "topResumedActivity" in it && TOP_ACTIVITY.containsMatchIn(it) }
            ?: lines.firstOrNull { TOP_ACTIVITY.containsMatchIn(it) }
        val m = top?.let { TOP_ACTIVITY.find(it) } ?: return null
        val pkg = m.groupValues[1]
        val taskId = m.groupValues[2]
        val mode = lines.firstNotNullOfOrNull { line ->
            TASK_MODE.find(line)?.takeIf { it.groupValues[1] == taskId }?.groupValues?.get(2)
        } ?: return null
        return pkg to (mode == "fullscreen")
    }

    /** 算出该不该显示，和实际状态不一致就开 / 关。 */
    fun evaluate(c: Context) {
        val app = c.applicationContext
        appContext = app
        ensureListener(app)
        // 只有需要时才监听播放状态，否则整个关掉省电
        PlaybackDetector.sync(app, isMaster(app) && isWhitelist(app) && isPlayOnly(app))
        val desired = shouldShow(app)
        if (desired != (MaskService.running || requested)) apply(app, desired)
    }

    fun shouldRun(c: Context): Boolean {
        val app = c.applicationContext
        appContext = app
        ensureListener(app)
        return shouldShow(app)
    }

    fun onMaskStopped() { requested = false }

    private fun shouldShow(c: Context): Boolean {
        if (!isMaster(c)) return false
        if (!isWhitelist(c)) return true
        val f = foreground
        if (f.isEmpty() || floating || !isScreenActive(c)) return false
        val land = isLandscape(c)
        if (!land && !c.prefs.getBoolean(Prefs.PORTRAIT, false)) return false
        if (!isSelected(c, f, !land)) return false
        return !isPlayOnly(c) || PlaybackDetector.isPlaying(c, f)
    }

    private fun isLandscape(c: Context): Boolean = try {
        val m = ScreenMetrics.raw(c)
        m.widthPixels > m.heightPixels
    } catch (e: Exception) {
        true
    }

    private fun isScreenActive(c: Context): Boolean = try {
        c.getSystemService(PowerManager::class.java).isInteractive &&
            !c.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    } catch (e: Exception) {
        true
    }

    private fun apply(c: Context, on: Boolean) {
        val intent = Intent(c, MaskService::class.java)
        if (!on) {
            requested = false
            c.stopService(intent)
            return
        }
        if (!Settings.canDrawOverlays(c)) {
            Log.w(TAG, "mask not started: overlay permission missing")
            return
        }
        try {
            c.startForegroundService(intent)
            requested = true
        } catch (e: Exception) {
            requested = false
            Log.w(TAG, "mask not started: startForegroundService failed", e)
        }
    }

    private fun isIme(c: Context, pkg: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (imeCacheAt < 0 || now - imeCacheAt > IME_CACHE_MS) {
            runCatching {
                imeCache = c.getSystemService(InputMethodManager::class.java)
                    .enabledInputMethodList.map { it.packageName }.toSet()
            }
            imeCacheAt = now
        }
        return pkg in imeCache
    }
}
