package com.liubai.app.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import com.liubai.app.AutoMode
import com.liubai.app.Prefs
import com.liubai.app.R
import com.liubai.app.ScreenMetrics
import com.liubai.app.prefs
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 演示屏：中间放一张示意画面；开启后，两边（横屏）或上下（竖屏）的黑边变成白色。
 * 比例、微调与真实遮罩算法一致。
 *
 * 竖屏下直接操作演示屏：上下滑动 = 移动视频；点上 / 下半部分 = 移 1dp，按住先慢后快连续调。
 */
class PreviewView(c: Context) : View(c) {
    /** 范围、当前值、写回都由主页负责。 */
    interface ShiftListener {
        fun min(): Int
        fun max(): Int
        fun value(): Int
        fun onShift(v: Int)
    }

    var shiftListener: ShiftListener? = null

    /** 竖屏演示屏的高度(px)：主页按横屏那张卡的大小传入，切换时页面不跳。 */
    var portraitHeightPx = 0f
        set(v) {
            field = v
            requestLayout()
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val triangle = Path()
    private val scene = c.getDrawable(R.drawable.demo_scene)!!.mutate()

    private var amount = if (AutoMode.isMaster(c)) 1f else 0f   // 0 = 黑边，1 = 白边
    private var amountAnim: ValueAnimator? = null
    private var shownRatio = 0f            // 切换 16:9 / 4:3 时平滑过渡
    private var ratioAnim: ValueAnimator? = null

    private var downY = 0f
    private var downValue = 0
    private var tapDirection = 1           // +1 = 点的是上半部分（视频上移）
    private var dragging = false
    private var repeating = false
    private var repeats = 0
    private var pressAmount = 0f
    private var pressAnim: ValueAnimator? = null
    private val hold = Handler(Looper.getMainLooper())
    private val repeatTask: Runnable = object : Runnable {
        override fun run() {
            repeating = true
            step(tapDirection)
            repeats++
            hold.postDelayed(this, if (repeats < 6) 130L else if (repeats < 16) 75L else 40L)
        }
    }

    init {
        shownRatio = currentRatio()
        contentDescription = "效果演示"
        setLayerType(LAYER_TYPE_SOFTWARE, null)   // 让屏幕阴影在所有机型上都能画出来
    }

    private fun portrait() = context.prefs.getBoolean(Prefs.PORTRAIT, false)

    private fun currentRatio() =
        if (portrait()) Prefs.DEFAULT_RATIO
        else context.prefs.getFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO)

    private fun currentOffset() =
        context.prefs.getInt(if (portrait()) Prefs.SHIFT_P else Prefs.OFFSET, 0)

    fun setOn(on: Boolean) {
        val to = if (on) 1f else 0f
        amountAnim?.cancel()
        if (!isLaidOut) {
            amount = to
            invalidate()
            return
        }
        amountAnim = ValueAnimator.ofFloat(amount, to).apply {
            duration = 380
            addUpdateListener { amount = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    /** 画幅改了：画面平滑地变宽 / 变窄。 */
    fun ratioChanged() {
        val to = currentRatio()
        ratioAnim?.cancel()
        if (!isLaidOut || abs(to - shownRatio) < 0.001f) {
            shownRatio = to
            invalidate()
            return
        }
        ratioAnim = ValueAnimator.ofFloat(shownRatio, to).apply {
            duration = 260
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { shownRatio = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    /** 切换了横屏 / 竖屏：演示屏高度不同，直接换。 */
    fun tabChanged() {
        ratioAnim?.cancel()
        shownRatio = currentRatio()
        requestLayout()
        invalidate()
    }

    private fun pressTo(to: Float, ms: Long) {
        pressAnim?.cancel()
        pressAnim = ValueAnimator.ofFloat(pressAmount, to).apply {
            duration = ms
            addUpdateListener { pressAmount = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun step(direction: Int) {
        val l = shiftListener ?: return
        val v = (l.value() + direction).coerceIn(l.min(), l.max())
        if (v != l.value()) l.onShift(v)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val l = shiftListener
        if (l == null || !portrait()) return super.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downY = e.y
                downValue = l.value()
                dragging = false
                repeating = false
                repeats = 0
                val middle = context.dpf(PAD_T.toFloat()) + screenSize().second / 2f
                tapDirection = if (e.y < middle) 1 else -1
                hold.removeCallbacks(repeatTask)
                hold.postDelayed(repeatTask, 380)
                pressTo(1f, 70)
            }
            MotionEvent.ACTION_MOVE -> {
                if (repeating) return true
                if (!dragging) {
                    if (abs(e.y - downY) <= ViewConfiguration.get(context).scaledTouchSlop) return true
                    dragging = true                    // 动起来了：是滑动，不是点按
                    hold.removeCallbacks(repeatTask)
                    pressTo(0f, 160)
                }
                val screen = ScreenMetrics.real(context)
                val scale = screenSize().first / screen.shortPx
                // 手指往上滑 → 视频往上移（正数 = 往上移）；演示屏上的像素换回真实 dp
                val moved = -(e.y - downY) / (scale * screen.density)
                val v = (downValue + moved).roundToInt().coerceIn(l.min(), l.max())
                if (v != l.value()) l.onShift(v)
            }
            MotionEvent.ACTION_UP -> {
                hold.removeCallbacks(repeatTask)
                pressTo(0f, 260)
                if (!dragging && !repeating) {
                    step(tapDirection)
                    performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                hold.removeCallbacks(repeatTask)
                pressTo(0f, 160)
            }
            else -> return super.onTouchEvent(e)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        hold.removeCallbacks(repeatTask)
        pressAnim?.cancel()
        pressAmount = 0f
        super.onDetachedFromWindow()
    }

    /** 演示屏的尺寸（px，不含阴影留白）。 */
    private fun screenSize(): Pair<Float, Float> {
        if (portrait()) {
            val screen = ScreenMetrics.real(context)
            val h = portraitHeight()
            return h * screen.shortPx / screen.longPx to h
        }
        val w = width - 2 * context.dpf(PAD_X.toFloat())
        return w to w / aspect(context)
    }

    private fun portraitHeight() =
        if (portraitHeightPx > 0f) portraitHeightPx else context.dpf(210f)

    override fun onMeasure(w: Int, h: Int) {
        val c = context
        val vertical = c.dpf((PAD_T + PAD_B).toFloat())
        if (portrait()) {
            // 竖屏：只有一只小手机，宽度跟着手机走，不撑满整行
            val (sw, sh) = screenSize()
            setMeasuredDimension((sw + 2 * c.dpf(PAD_X.toFloat())).roundToInt(),
                (sh + vertical).roundToInt())
            return
        }
        val full = MeasureSpec.getSize(w)
        val inner = full - 2 * c.dpf(PAD_X.toFloat())
        setMeasuredDimension(full, (inner / aspect(c) + vertical).roundToInt())
    }

    /** 示意画面按“铺满并居中裁切”画进视频区域。 */
    private fun drawScene(canvas: Canvas, left: Float, top: Float, w: Float, h: Float) {
        if (w < 1f || h < 1f) return
        val scale = max(w / SCENE_W, h / SCENE_H)
        val dw = SCENE_W * scale
        val dh = SCENE_H * scale
        val x = left + (w - dw) / 2f
        val y = top + (h - dh) / 2f
        canvas.save()
        canvas.clipRect(left, top, left + w, top + h)
        scene.setBounds(x.roundToInt(), y.roundToInt(), (x + dw).roundToInt(), (y + dh).roundToInt())
        scene.draw(canvas)
        canvas.restore()
    }

    private fun gradient(x0: Float, y0: Float, x1: Float, y1: Float, from: Int, to: Int) =
        LinearGradient(x0, y0, x1, y1, from, to, Shader.TileMode.CLAMP)

    override fun onDraw(canvas: Canvas) {
        val c = context
        val screen = ScreenMetrics.real(c)
        val isPortrait = portrait()
        val areaW = width - 2 * c.dpf(PAD_X.toFloat())
        val (sw, sh) = screenSize()
        // 演示屏上 1 个真实 px 对应多少
        val scale = if (isPortrait) sw / screen.shortPx else sw / screen.longPx
        canvas.save()
        canvas.translate(c.dpf(PAD_X.toFloat()) + (areaW - sw) / 2f, c.dpf(PAD_T.toFloat()))
        val radius = c.dpf(18f)

        // 屏幕本体 + 两层阴影
        paint.style = Paint.Style.FILL
        paint.color = Ui.EDGE
        paint.setShadowLayer(c.dpf(14f), 0f, c.dpf(7f), 0x302B3A78)
        rect.set(0f, 0f, sw, sh)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.setShadowLayer(c.dpf(3f), 0f, c.dpf(1.5f), 0x262B3042)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.clearShadowLayer()

        clip.reset()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(0f, 0f, sw, sh, paint)

        // 视频画面 + 遮罩厚度（a = 左 / 上，b = 右 / 下）
        val offset = currentOffset() * screen.density * scale
        val a: Float
        val b: Float
        if (isPortrait) {
            // 按真实屏幕换算位置（“状态栏下”要用真实的状态栏高度），再等比画到演示屏上
            val pos = ScreenMetrics.portraitPos(c, c.prefs.getFloat(Prefs.POS_P, Prefs.POS_CENTER),
                screen.longPx, screen.shortPx, shownRatio)
            val vh = sw / shownRatio
            val free = max(0f, sh - vh)
            // 竖屏微调是移动视频（正数 = 往上移）
            val top = (free * pos - offset).coerceIn(0f, free)
            a = top
            b = free - top
            drawScene(canvas, 0f, top, sw, vh)
        } else {
            val vw = min(sw, sh * shownRatio)
            val left = (sw - vw) / 2f
            a = (left + offset).coerceIn(0f, sw / 2f)
            b = a
            drawScene(canvas, left, 0f, vw, sh)
        }

        // 遮罩：黑边 → 白边
        paint.color = Ui.blend(Ui.EDGE, Ui.WHITE, amount)
        val edge = c.dpf(10f)
        val dark = ((0x2E * amount).roundToInt() shl 24) or 0x1F2638
        val none = 0x001F2638
        val shade = amount > 0.01f
        if (isPortrait) {
            if (a > 0f) canvas.drawRect(0f, 0f, sw, a, paint)
            if (b > 0f) canvas.drawRect(0f, sh - b, sw, sh, paint)
            if (shade && a > 0f) {
                paint.shader = gradient(0f, a, 0f, a + edge, dark, none)
                canvas.drawRect(0f, a, sw, a + edge, paint)
            }
            if (shade && b > 0f) {
                paint.shader = gradient(0f, sh - b, 0f, sh - b - edge, dark, none)
                canvas.drawRect(0f, sh - b - edge, sw, sh - b, paint)
            }
        } else {
            canvas.drawRect(0f, 0f, a, sh, paint)
            canvas.drawRect(sw - b, 0f, sw, sh, paint)
            if (shade && a > 0f) {
                paint.shader = gradient(a, 0f, a + edge, 0f, dark, none)
                canvas.drawRect(a, 0f, a + edge, sh, paint)
                paint.shader = gradient(sw - b, 0f, sw - b - edge, 0f, dark, none)
                canvas.drawRect(sw - b - edge, 0f, sw - b, sh, paint)
            }
        }
        paint.shader = null

        if (isPortrait && pressAmount > 0.001f) drawPressFeedback(canvas, sw, sh)
        canvas.restore()

        // 屏幕外的细描边
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = c.dpf(1f)
        paint.color = Ui.OUTLINE
        val half = c.dpf(0.5f)
        rect.set(half, half, sw - half, sh - half)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.style = Paint.Style.FILL
        canvas.restore()
    }

    /** 被点的那一半泛起淡蓝，中间浮出带圆底的 ▲ / ▼。 */
    private fun drawPressFeedback(canvas: Canvas, sw: Float, sh: Float) {
        val up = tapDirection > 0
        val top = if (up) 0f else sh / 2f
        val bottom = if (up) sh / 2f else sh
        val rgb = Ui.PRI and 0x00FFFFFF
        paint.color = ((0x40 * pressAmount).roundToInt() shl 24) or rgb
        canvas.drawRect(0f, top, sw, bottom, paint)
        val g = sw * 0.12f * (0.8f + 0.2f * pressAmount)
        val x = sw / 2f
        val y = (top + bottom) / 2f
        paint.color = ((0xE6 * pressAmount).roundToInt() shl 24) or rgb
        canvas.drawCircle(x, y, g * 1.7f, paint)
        paint.color = ((0xFF * pressAmount).roundToInt() shl 24) or 0x00FFFFFF
        val sign = if (up) 1f else -1f
        triangle.reset()
        triangle.moveTo(x - g, y + sign * g * 0.55f)
        triangle.lineTo(x + g, y + sign * g * 0.55f)
        triangle.lineTo(x, y - sign * g * 0.7f)
        triangle.close()
        canvas.drawPath(triangle, paint)
    }

    companion object {
        // 为阴影留的空间(dp)：布局里要用同样大小的负边距抵消
        const val PAD_X = 12
        const val PAD_T = 8
        const val PAD_B = 22
        private const val SCENE_W = 160f
        private const val SCENE_H = 90f

        /** 用真实屏幕的比例，小窗 / 分屏时也和真正的遮罩一致。 */
        fun aspect(c: Context): Float {
            val s = ScreenMetrics.real(c)
            return (s.longPx / s.shortPx).coerceIn(16f / 9f, 2.4f)
        }
    }
}
