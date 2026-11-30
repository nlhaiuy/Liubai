package com.liubai.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.roundToInt

/** 横屏在左右两侧各盖一块白色悬浮窗；开启“竖屏遮罩”后，竖屏时改盖上下两侧。 */
class MaskService : Service() {

    /** 一块遮罩。first = 横屏的左边 / 竖屏的上边。 */
    private class Bar(val view: View, val first: Boolean)

    /** 当前这批遮罩是按什么尺寸建的。a / b = 两侧遮罩厚度。 */
    private data class Geometry(val portrait: Boolean, val sw: Int, val sh: Int, val a: Int, val b: Int)

    private lateinit var wm: WindowManager
    private val bars = mutableListOf<Bar>()
    private var built: Geometry? = null
    private var notifActive = false

    private val notifications get() = getSystemService(NotificationManager::class.java)

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_ACTIVE, "遮罩状态", NotificationManager.IMPORTANCE_LOW))
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_IDLE, "遮罩待命", NotificationManager.IMPORTANCE_MIN))
        // 系统要求几秒内 startForeground：先挂“待命”通知，真正盖上遮罩后再换成“已开启”
        val n = buildNotification(false)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        running = true
        instance = this
        refreshTile()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        update()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        update()
    }

    private fun buildNotification(active: Boolean): Notification =
        Notification.Builder(this, if (active) CHANNEL_ACTIVE else CHANNEL_IDLE)
            .setContentTitle(if (active) "遮罩已开启" else "遮罩待命中")
            .setContentText(if (active) "点按进入设置" else "切到横屏后自动显示")
            .setContentIntent(PendingIntent.getActivity(this, 0,
                Intent(this, MainActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setSmallIcon(R.drawable.ic_tile)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun setNotificationActive(active: Boolean) {
        if (notifActive == active) return
        notifActive = active
        runCatching { notifications.notify(NOTIF_ID, buildNotification(active)) }
    }

    /**
     * 没有遮罩可显示：该停服务就停，并且不再碰通知（停服务后再 notify 会留下残留通知）；
     * 还要留着服务（全局模式）才退回待命通知。
     */
    private fun goIdle() {
        if (!AutoMode.shouldRun(this)) {
            AutoMode.evaluate(this)
            return
        }
        setNotificationActive(false)
    }

    private fun refreshTile() {
        runCatching {
            TileService.requestListeningState(this, ComponentName(this, MaskTileService::class.java))
        }
    }

    private fun update() {
        val m = ScreenMetrics.raw(this)
        val w = m.widthPixels
        val h = m.heightPixels
        val portrait = w <= h
        val sp = prefs
        val layers = sp.getInt(Prefs.LAYERS, Prefs.DEFAULT_LAYERS).coerceIn(1, Prefs.MAX_LAYERS)

        val a: Int
        val b: Int
        if (portrait) {
            if (!sp.getBoolean(Prefs.PORTRAIT, false)) {
                removeBars(false)
                goIdle()
                return
            }
            val ratio = Prefs.DEFAULT_RATIO
            val shift = (sp.getInt(Prefs.SHIFT_P, 0) * m.density).roundToInt()   // 正数 = 视频往上移
            val free = max(0f, h - w / ratio)
            val pos = ScreenMetrics.portraitPos(
                this, sp.getFloat(Prefs.POS_P, Prefs.POS_CENTER), h.toFloat(), w.toFloat(), ratio)
            val freePx = free.roundToInt()
            // 微调是“移动视频”：上下两条加起来始终等于剩余高度
            a = ((free * pos).roundToInt() - shift).coerceIn(0, freePx)
            b = freePx - a
        } else {
            val ratio = sp.getFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO)
            val offset = (sp.getInt(Prefs.OFFSET, 0) * m.density).roundToInt()
            a = (((w - h * ratio) / 2f).roundToInt() + offset).coerceIn(0, w / 2)
            b = a
        }
        if (a == 0 && b == 0) {
            removeBars(false)
            goIdle()
            return
        }

        val next = Geometry(portrait, w, h, a, b)
        val old = built
        // 屏幕尺寸、朝向没变：原地改厚度、增减层数，不拆不建（拖动时不闪）
        val reusable = bars.isNotEmpty() && old != null && old.portrait == portrait &&
            old.sw == w && old.sh == h && (old.a > 0) == (a > 0) && (old.b > 0) == (b > 0)
        if (reusable) {
            if (old != next) bars.forEach { resize(it, next) }
            built = next
            val per = (if (a > 0) 1 else 0) + (if (b > 0) 1 else 0)
            val have = bars.size / per
            if (have < layers) {
                val added = mutableListOf<Bar>()
                repeat(layers - have) { added += addLayer(next) }
                fade(added, 0f, 1f, FADE_IN_MS, false)
            } else if (have > layers) {
                val tail = bars.subList(layers * per, bars.size)
                val gone = tail.toList()
                tail.clear()
                fade(gone, 1f, 0f, FADE_OUT_MS, true)
            }
        } else {
            removeBars(false)
            repeat(layers) { addLayer(next) }
            built = next
            fade(bars.toList(), 0f, 1f, FADE_IN_MS, false)
        }
        setNotificationActive(true)
    }

    private fun resize(bar: Bar, g: Geometry) {
        runCatching {
            val lp = bar.view.layoutParams as WindowManager.LayoutParams
            val t = if (bar.first) g.a else g.b
            if (g.portrait) {
                lp.height = t
                if (!bar.first) lp.y = g.sh - t
            } else {
                lp.width = t
                if (!bar.first) lp.x = g.sw - t
            }
            wm.updateViewLayout(bar.view, lp)
        }
    }

    /** 加一层；厚度为 0 的那一侧不加。 */
    private fun addLayer(g: Geometry): List<Bar> {
        val out = mutableListOf<Bar>()
        if (g.a > 0) out += addBar(g, true)
        if (g.b > 0) out += addBar(g, false)
        return out
    }

    private fun addBar(g: Geometry, first: Boolean): Bar {
        val t = if (first) g.a else g.b
        val view = View(this).apply { setBackgroundColor(Color.WHITE) }
        val lp = WindowManager.LayoutParams(
            if (g.portrait) g.sw else t,
            if (g.portrait) t else g.sh,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE)
        // 一律从左上角起算再偏移：贴底 / 贴右对齐会排除导航条那一截
        lp.gravity = Gravity.TOP or Gravity.START
        lp.alpha = 0f
        lp.x = if (!g.portrait && !first) g.sw - t else 0
        lp.y = if (g.portrait && !first) g.sh - t else 0
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(view, lp)
        return Bar(view, first).also { bars += it }
    }

    /** 用窗口自身的透明度淡入淡出，不改像素格式。 */
    private fun fade(targets: List<Bar>, from: Float, to: Float, ms: Long, removeAtEnd: Boolean) {
        val manager = wm
        val animator = ValueAnimator.ofFloat(from, to).setDuration(ms)
        animator.addUpdateListener {
            val alpha = it.animatedValue as Float
            targets.forEach { bar ->
                runCatching {
                    val lp = bar.view.layoutParams as WindowManager.LayoutParams
                    lp.alpha = alpha
                    manager.updateViewLayout(bar.view, lp)
                }
            }
        }
        if (removeAtEnd) {
            animator.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    targets.forEach { runCatching { manager.removeView(it.view) } }
                }
            })
        }
        animator.start()
    }

    private fun removeBars(animate: Boolean) {
        if (bars.isEmpty()) return
        if (animate) fade(bars.toList(), 1f, 0f, FADE_OUT_MS, true)
        else bars.forEach { runCatching { wm.removeView(it.view) } }
        bars.clear()
        built = null
    }

    override fun onDestroy() {
        removeBars(true)
        running = false
        AutoMode.onMaskStopped()
        runCatching { notifications.cancel(NOTIF_ID) }
        if (instance === this) instance = null
        refreshTile()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 1
        private const val CHANNEL_ACTIVE = "mask"
        private const val CHANNEL_IDLE = "mask_idle"
        private const val FADE_IN_MS = 180L
        private const val FADE_OUT_MS = 160L

        var running = false
            private set
        private var instance: MaskService? = null

        /** 设置变了：让正在运行的服务原地更新。 */
        fun refresh(): Boolean {
            val s = instance ?: return false
            s.update()
            return true
        }
    }
}
