package com.liubai.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import com.liubai.app.Prefs
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 宽度微调滑条，每 1dp 一档。蓝色渐变从 0 刻度填到滑块，当前数值直接写在白色滑块里。
 * 竖屏时界面上不放滑条，这个对象只用来保存当前的范围和值。
 */
class Slider(c: Context) : View(c) {
    var min = -Prefs.MAX_OFFSET
        private set
    var max = Prefs.MAX_OFFSET
        private set
    var value = 0
        set(v) {
            field = v.coerceIn(min, max)
            invalidate()
        }
    var onUserChange: ((Int) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var dragging = false

    init {
        isClickable = true
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        paint.textAlign = Paint.Align.CENTER
    }

    fun setRange(range: IntRange) {
        min = minOf(-10, range.first)
        max = maxOf(10, range.last)
        value = value
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), context.dp(THICK_DP))
    }

    private fun thumbRadius() = context.dpf(16f)

    /** 两头留出滑块和阴影的位置。 */
    private fun inset() = thumbRadius() + context.dpf(10f)

    private fun xFor(v: Int): Float {
        val r = inset()
        return r + (v - min) / (max - min).toFloat() * (width - 2 * r)
    }

    private fun valueAt(x: Float): Int {
        val r = inset()
        val t = (x - r) / maxOf(1f, width - 2 * r)
        return (min + t * (max - min)).roundToInt().coerceIn(min, max)
    }

    override fun onDraw(canvas: Canvas) {
        val c = context
        val cy = height / 2f
        val half = c.dpf(2f)
        val x = xFor(value)
        val left = inset()
        val right = width - inset()

        paint.style = Paint.Style.FILL
        paint.color = Ui.TRACK
        rect.set(left, cy - half, right, cy + half)
        canvas.drawRoundRect(rect, half, half, paint)

        val zero = xFor(0)
        paint.shader = LinearGradient(left, 0f, right, 0f, Ui.PRI2, Ui.PRI, Shader.TileMode.CLAMP)
        rect.set(minOf(zero, x), cy - half, maxOf(zero, x), cy + half)
        if (rect.width() > 0.5f) canvas.drawRoundRect(rect, half, half, paint)
        paint.shader = null

        paint.color = 0xFFC9D5EE.toInt()
        rect.set(zero - c.dpf(1f), cy - c.dpf(7f), zero + c.dpf(1f), cy + c.dpf(7f))
        canvas.drawRoundRect(rect, c.dpf(1f), c.dpf(1f), paint)

        val r = thumbRadius() * if (dragging) 1.08f else 1f
        paint.color = Ui.WHITE
        paint.setShadowLayer(c.dpf(if (dragging) 8f else 6f), 0f,
            c.dpf(if (dragging) 3f else 2f), 0x554F7CFF)
        canvas.drawCircle(x, cy, r, paint)
        paint.clearShadowLayer()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = c.dpf(2f)
        paint.color = Ui.PRI
        canvas.drawCircle(x, cy, r - c.dpf(1f), paint)

        paint.style = Paint.Style.FILL
        paint.isFakeBoldText = true
        paint.textSize = c.sp(if (abs(value) >= 100) 10f else 11f)
        paint.letterSpacing = -0.02f
        val label = (if (value > 0) "+" else "") + value
        canvas.drawText(label, x, cy - (paint.ascent() + paint.descent()) / 2f, paint)
        paint.isFakeBoldText = false
        paint.letterSpacing = 0f
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                dragging = true
                apply(e.x)
            }
            MotionEvent.ACTION_MOVE -> apply(e.x)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                invalidate()
            }
            else -> return super.onTouchEvent(e)
        }
        return true
    }

    private fun apply(x: Float) {
        val v = valueAt(x)
        if (v != value) {
            value = v
            onUserChange?.invoke(v)
        }
        invalidate()
    }

    companion object {
        /** 控件高度(dp)。 */
        const val THICK_DP = 56
    }
}
