package com.liubai.app

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityWindowInfo
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/** 只用来知道现在前台是哪个 App，不读取屏幕内容。 */
class AutoAccessibilityService : AccessibilityService() {

    /** 亮屏 / 息屏 / 解锁时重新判断。 */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = AutoMode.evaluate(context)
    }
    private var receiverRegistered = false
    private var contentEventsOn = true
    private val handler = Handler(Looper.getMainLooper())
    private val checkWindows = Runnable { readWindows() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        contentEventsOn = true
        onStateChanged?.invoke()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            try {
                registerReceiver(screenReceiver, filter)
                receiverRegistered = true
            } catch (e: Exception) {
                Log.w(TAG, "registerReceiver failed", e)
            }
        }
        AutoMode.evaluate(this)

        val markedAt = prefs.getLong(KEY_RETURN, 0L)
        if (markedAt != 0L) {
            clearReturn(prefs)
            if (System.currentTimeMillis() - markedAt < RETURN_TTL_MS) {
                Toast.makeText(this, "无障碍已开启，返回留白即可", Toast.LENGTH_SHORT).show()
                try {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                } catch (e: Exception) {
                    Log.w(TAG, "return to app failed", e)
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            scheduleWindowCheck()
        } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            AutoMode.onWindow(this, pkg, event.className)
            trimEventTypes()
            scheduleWindowCheck()
        } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            !AutoMode.hasForeground) {
            AutoMode.onForeground(this, pkg)
            trimEventTypes()
        }
    }

    /** 认出前台软件后不再订阅内容变化事件（弹幕、进度条会产生大量事件），省电。 */
    private fun trimEventTypes() {
        if (!contentEventsOn || !AutoMode.hasForeground) return
        try {
            val info = serviceInfo ?: return
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOWS_CHANGED
            serviceInfo = info
            contentEventsOn = false
        } catch (e: Exception) {
            Log.w(TAG, "trim event types failed", e)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AutoMode.evaluate(this)
        scheduleWindowCheck()
    }

    /** 窗口事件很密（弹窗、输入法都会触发），合并成一次再读。 */
    private fun scheduleWindowCheck() {
        handler.removeCallbacks(checkWindows)
        handler.postDelayed(checkWindows, 150)
    }

    /**
     * 小窗 / 分屏恢复成全屏时前台软件没变、也没有新窗口，只能靠窗口列表判断：
     * 取当前获得焦点的应用窗口，看它占没占满屏幕。Shizuku 就绪时再用系统的窗口模式覆盖一次。
     */
    private fun readWindows() {
        try {
            val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            val win = apps.firstOrNull { it.isActive } ?: apps.firstOrNull { it.isFocused }
            val root = win?.root
            val pkg = root?.packageName?.toString()
            if (win != null && !pkg.isNullOrEmpty()) {
                val bounds = Rect().also { win.getBoundsInScreen(it) }
                val screen = ScreenMetrics.raw(this)
                val full = bounds.width().toLong() * bounds.height() >=
                    screen.widthPixels.toLong() * screen.heightPixels * 0.8
                AutoMode.onFocus(this, pkg, full)
            }
        } catch (e: Exception) {
            Log.w(TAG, "read windows failed", e)
        }
        AutoMode.requestFocusCheck(this)
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        serviceGone()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        handler.removeCallbacks(checkWindows)
        serviceGone()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun serviceGone() {
        connected = false
        AutoMode.onServiceGone(this)
        onStateChanged?.invoke()
    }

    companion object {
        private const val TAG = "LiubaiA11y"
        /** 用时间戳：用户中途放弃时标志不会日后突然把界面拉到前台。 */
        private const val KEY_RETURN = "return_after_a11y_at"
        private const val KEY_RETURN_LEGACY = "return_after_a11y"
        private const val RETURN_TTL_MS = 5 * 60 * 1000L

        @Volatile var connected = false
            private set
        @Volatile var onStateChanged: (() -> Unit)? = null

        fun markReturn(sp: SharedPreferences) {
            sp.edit().remove(KEY_RETURN_LEGACY).putLong(KEY_RETURN, System.currentTimeMillis()).apply()
        }

        fun clearReturn(sp: SharedPreferences) {
            sp.edit().remove(KEY_RETURN_LEGACY).remove(KEY_RETURN).apply()
        }
    }
}
