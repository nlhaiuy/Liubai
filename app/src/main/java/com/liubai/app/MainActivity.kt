package com.liubai.app

import android.Manifest
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.liubai.app.ui.HomeActions
import com.liubai.app.ui.HomeScreen
import com.liubai.app.ui.LiubaiTheme
import com.liubai.app.ui.SettingsScreen

class MainActivity : ComponentActivity(), HomeActions {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var state: MutableState<HomeState>
    private var nudge by mutableIntStateOf(0)
    private var editPortrait = false
    private var showSettings by mutableStateOf(false)
    private var awaitingAccessibility = false
    private var lastUpdateError = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        // 界面固定浅色：系统深色模式下状态栏图标也要用深色
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // 旧版可能存过其他比例：统一回到两个可选值之一
        val ratio = prefs.getFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO)
        if (kotlin.math.abs(ratio - Prefs.RATIO_4_3) >= 0.001f) {
            prefs.edit().putFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO).apply()
        }
        // 和旧版一样：当前编辑哪一侧 = 竖屏遮罩开没开
        editPortrait = prefs.getBoolean(Prefs.PORTRAIT, false)
        showSettings = savedInstanceState?.getBoolean(KEY_SETTINGS) ?: false
        state = mutableStateOf(HomeState.read(this, editPortrait))
        setContent {
            LiubaiTheme {
                if (showSettings) {
                    BackHandler { showSettings = false }
                    SettingsScreen(state.value, this)
                } else {
                    HomeScreen(state.value, nudge, this)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SETTINGS, showSettings)
    }

    override fun onResume() {
        super.onResume()
        if (awaitingAccessibility) {
            awaitingAccessibility = false
            AutoAccessibilityService.clearReturn(prefs)
            // “允许受限制的设置”是 Android 13 才有的限制
            if (Build.VERSION.SDK_INT >= 33 && AutoMode.isWhitelist(this) &&
                !AutoMode.isAccessibilityEnabled(this)) {
                showRestrictedHelp()
            }
        }
        AutoAccessibilityService.onStateChanged = { runOnUiThread { refresh() } }
        PlaybackDetector.onStateChanged = { runOnUiThread { refresh() } }
        AutoMode.evaluate(this)
        // 无障碍没连上、Shizuku 又已授权：等系统先有机会自己连上，再自动重开
        handler.postDelayed({
            ShizukuGrant.restoreAccessibility(this) { handler.postDelayed(::refresh, 1500) }
        }, 1500)
        Updater.appVisible = true
        Updater.onChanged = { runOnUiThread { onUpdateChanged() } }
        UpdateJobService.schedule(this, Updater.auto(this))
        if (Updater.state == Updater.State.NEED_PERM && packageManager.canRequestPackageInstalls()) {
            Updater.run(this, true)
        } else if (Updater.auto(this)) {
            Updater.maybeCheck(this)
        }
        onUpdateChanged()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
        AutoAccessibilityService.onStateChanged = null
        PlaybackDetector.onStateChanged = null
        Updater.onChanged = null
        Updater.appVisible = false
    }

    private fun refresh() {
        state.value = HomeState.read(this, editPortrait)
    }

    /** 出错时把原因弹一次。 */
    private fun onUpdateChanged() {
        if (Updater.state != Updater.State.ERROR) {
            lastUpdateError = ""
        } else if (Updater.message.isNotEmpty() && Updater.message != lastUpdateError) {
            lastUpdateError = Updater.message
            toast(Updater.message, Toast.LENGTH_LONG)
        }
        refresh()
    }

    /** 设置变了：让正在显示的遮罩立刻刷新。 */
    private fun settingsChanged() {
        applyToMask()
        refresh()
    }

    private fun applyToMask() {
        if (MaskService.running && !MaskService.refresh()) {
            startForegroundService(Intent(this, MaskService::class.java))
        }
        AutoMode.evaluate(this)
    }

    // ---------------- 界面操作 ----------------

    override fun toggleMaster() {
        if (!AutoMode.isMaster(this) && !Settings.canDrawOverlays(this)) {
            toast("先开启悬浮窗权限")
            nudge++
            vibrator()?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 8, 40, 8), -1))
            return
        }
        AutoMode.setMaster(this, !AutoMode.isMaster(this))
        refresh()
    }

    /** 切到竖屏就开启竖屏遮罩，切回横屏就关闭。 */
    override fun selectOrientation(portrait: Boolean) {
        if (portrait == editPortrait) return
        editPortrait = portrait
        prefs.edit().putBoolean(Prefs.PORTRAIT, portrait).apply()
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        settingsChanged()
    }

    override fun openSettings() {
        showSettings = true
    }

    override fun closeSettings() {
        showSettings = false
    }

    override fun setRatio(ratio: Float) {
        // 换画幅后黑边可能变窄，微调跟着收回到新的下限
        val lowest = ScreenMetrics.offsetRange(this, false, ratio, 0f).first
        val offset = prefs.getInt(Prefs.OFFSET, 0).coerceAtLeast(lowest)
        prefs.edit().putFloat(Prefs.RATIO, ratio).putInt(Prefs.OFFSET, offset).apply()
        settingsChanged()
    }

    override fun setPosition(pos: Float) {
        prefs.edit().putFloat(Prefs.POS_P, pos).putInt(Prefs.SHIFT_P, 0).apply()
        settingsChanged()
    }

    override fun setOffset(value: Int) {
        // 读当前最新状态：长按连续调时一帧内可能多次进来
        val now = state.value
        val v = value.coerceIn(now.range.first, now.range.last)
        val key = if (editPortrait) Prefs.SHIFT_P else Prefs.OFFSET
        if (v == now.offset && prefs.getInt(key, 0) == v) return
        prefs.edit().putInt(key, v).apply()
        tick(v, now.range)
        // 拖动时每一格都会进来：只改这一个值，不整份重读权限和应用列表
        state.value = now.copy(offset = v)
        applyToMask()
    }

    override fun setStrong(strong: Boolean) {
        prefs.edit().putInt(Prefs.LAYERS, if (strong) 3 else 1).apply()
        settingsChanged()
    }

    override fun setWhitelist(whitelist: Boolean) {
        prefs.edit().putBoolean(Prefs.WHITELIST, whitelist).apply()
        settingsChanged()
    }

    override fun pickApps() {
        startActivity(Intent(this, AppPickerActivity::class.java)
            .putExtra(AppPickerActivity.EXTRA_PORTRAIT, editPortrait))
    }

    override fun setPlayOnly(playOnly: Boolean) {
        prefs.edit().putBoolean(Prefs.PLAY_ONLY, playOnly).apply()
        settingsChanged()
    }

    override fun setAutoUpdate(auto: Boolean) {
        prefs.edit().putBoolean(Prefs.UPDATE_AUTO, auto).apply()
        UpdateJobService.schedule(this, auto)
        if (auto) Updater.run(this, false)
        refresh()
    }

    override fun update() {
        when (Updater.state) {
            Updater.State.CHECKING, Updater.State.DOWNLOADING -> Unit
            Updater.State.NEED_PERM -> startActivity(Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri()))
            else -> Updater.run(this, true)
        }
    }

    // ---------------- 权限 ----------------

    /** Shizuku 已授权时直接替留白开启；否则或没生效时走系统授权页。 */
    override fun grant(permission: Permission) {
        if (permission != Permission.SHIZUKU && PlaybackDetector.shizukuState(this) == 3) {
            ShizukuGrant.grant(this, permission.ordinal) { onShizukuGranted(permission, it) }
        } else {
            openSystemPage(permission)
        }
    }

    private fun onShizukuGranted(permission: Permission, error: String) {
        if (isFinishing || isDestroyed) return
        refresh()
        if (error.isEmpty() && permission == Permission.ACCESSIBILITY) {
            toast("已通过 Shizuku 开启无障碍")   // 系统重新绑定要一两秒
            handler.postDelayed(::refresh, 1200)
            handler.postDelayed(::refresh, 3000)
            return
        }
        if (error.isEmpty() && !permission.missing(this)) {
            toast("已通过 Shizuku 开启${permission.title}")
            return
        }
        if (error.isNotEmpty()) toast("Shizuku 开启失败：$error", Toast.LENGTH_LONG)
        openSystemPage(permission)
    }

    private fun openSystemPage(permission: Permission) {
        try {
            when (permission) {
                Permission.OVERLAY -> startActivity(Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri()))
                Permission.NOTIFICATION -> if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                }
                Permission.BATTERY -> try {
                    startActivity(Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri()))
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                Permission.ACCESSIBILITY -> {
                    AutoAccessibilityService.markReturn(prefs)
                    awaitingAccessibility = true
                    openAccessibility()
                }
                Permission.LISTENER -> openListenerSettings()
                Permission.SHIZUKU -> openShizuku()
            }
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        refresh()
    }

    private fun openAccessibility() {
        val flat = ComponentName(this, AutoAccessibilityService::class.java).flattenToString()
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startActivity(Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra("android.intent.extra.COMPONENT_NAME", flat))
                return
            } catch (ignored: Exception) {
            }
        }
        val args = Bundle().apply { putString(":settings:fragment_args_key", flat) }
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key", flat)
            .putExtra(":settings:show_fragment_args", args))
    }

    private fun openListenerSettings() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(this, PlaybackListenerService::class.java).flattenToString()))
                return
            } catch (ignored: Exception) {
            }
        }
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun openShizuku() {
        when (PlaybackDetector.shizukuState(this)) {
            0 -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/")))
            1 -> packageManager.getLaunchIntentForPackage(PlaybackDetector.SHIZUKU_PKG)
                ?.let { startActivity(it) }
            else -> PlaybackDetector.requestShizukuPermission(this)
        }
    }

    private fun showRestrictedHelp() {
        AlertDialog.Builder(this)
            .setTitle("无障碍选项是灰色的")
            .setMessage("如果刚才没能打开，且“留白”那一项是灰色的：\n" +
                "1. 先回到无障碍页面，点一下灰色的“留白”（系统会提示受限制）\n" +
                "2. 打开应用信息页，右上角 ⋮ → 允许受限制的设置\n" +
                "3. 回到留白，再点一次“开启”")
            .setPositiveButton("应用信息") { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------------- 小工具 ----------------

    private fun packageUri() = Uri.parse("package:$packageName")

    private fun toast(text: String, length: Int = Toast.LENGTH_SHORT) =
        Toast.makeText(this, text, length).show()

    @Suppress("DEPRECATION")
    private fun vibrator(): Vibrator? =
        (getSystemService(VIBRATOR_SERVICE) as Vibrator?)?.takeIf { it.hasVibrator() }

    /** 每 1dp 一下轻震，每 10dp 稍实，到 0 或两端最明显。 */
    private fun tick(value: Int, range: IntRange) {
        val edge = value == 0 || value == range.first || value == range.last
        val major = value % 10 == 0
        val v = vibrator()
        if (v != null && v.hasAmplitudeControl()) {
            v.vibrate(VibrationEffect.createOneShot(
                if (edge) 10L else if (major) 6L else 3L,
                if (edge) 70 else if (major) 36 else 14))
        } else if (v != null && Build.VERSION.SDK_INT >= 29 && (edge || major)) {
            v.vibrate(VibrationEffect.createPredefined(
                if (edge) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK))
        } else {
            window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private companion object {
        const val KEY_SETTINGS = "ui_show_settings"
    }
}
