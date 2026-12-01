package com.liubai.app.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 分段开关：浅蓝底槽里一块白色滑块，选中项的文字和图标是主题色。
 * 如果传入 glyphs，每段文字前面会画一个对应宽高比的小画幅图标（16:9 / 4:3）。
 */
@SuppressLint("ViewConstructor")
class Segmented(
    c: Context,
    private val labels: List<String>,
    selected: Int,
    private val glyphs: FloatArray? = null,
    private val onSelect: (Int) -> Unit,
) : View(c) {
    private var selected = selected
    private var pos = selected.toFloat()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var anim: ValueAnimator? = null

    init {
        isClickable = true
        setLayerType(LAYER_TYPE_SOFTWARE, null)   // 让滑块的阴影在所有机型上都能画出来
        describe()
    }

    private fun describe() {
        contentDescription = labels.getOrNull(selected)?.let { "已选 $it" }
    }

    private fun select(i: Int) {
        selected = i
        describe()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(pos, i.toFloat()).apply {
            duration = 260
            interpolator = DecelerateInterpolator()
            addUpdateListener { pos = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), context.dp(54))
    }

    override fun onDraw(canvas: Canvas) {
        val c = context
        val w = width.toFloat()
        val h = height.toFloat()
        val pad = c.dpf(4f)
        val vy = c.dpf(4f)                       // 上下留空，滑块的阴影不被切

        // 底槽
        paint.style = Paint.Style.FILL
        paint.color = Ui.CHIP
        rect.set(0f, vy, w, h - vy)
        canvas.drawRoundRect(rect, c.dpf(14f), c.dpf(14f), paint)

        // 白色滑块
        val segW = (w - 2 * pad) / labels.size
        paint.color = Ui.WHITE
        paint.setShadowLayer(c.dpf(4f), 0f, c.dpf(1.5f), 0x3D4F7CFF)
        rect.set(pad + pos * segW, vy + pad, pad + (pos + 1) * segW, h - vy - pad)
        canvas.drawRoundRect(rect, c.dpf(11f), c.dpf(11f), paint)
        paint.clearShadowLayer()

        // 文字（和可选的画幅图标）
        paint.textSize = c.sp(15f)
        paint.textAlign = Paint.Align.LEFT
        val ty = h / 2 - (paint.ascent() + paint.descent()) / 2
        val gap = c.dpf(8f)
        for (i in labels.indices) {
            val glyph = glyphs?.getOrNull(i) ?: 0f
            val gh = c.dpf(if (glyph > 0f && glyph < 1f) 17f else 12f)
            val near = 1f - min(1f, abs(i - pos))
            paint.color = Ui.blend(Ui.DIM, Ui.PRI, near)
            paint.isFakeBoldText = near > 0.5f

            val tw = paint.measureText(labels[i])
            val gw = gh * glyph
            val total = tw + if (glyph > 0f) gw + gap else 0f
            var x = pad + (i + 0.5f) * segW - total / 2f
            if (glyph > 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = c.dpf(2f)
                rect.set(x + c.dpf(1f), h / 2 - gh / 2 + c.dpf(1f),
                    x + gw - c.dpf(1f), h / 2 + gh / 2 - c.dpf(1f))
                canvas.drawRoundRect(rect, c.dpf(3f), c.dpf(3f), paint)
                paint.style = Paint.Style.FILL
                x += gw + gap
            }
            canvas.drawText(labels[i], x, ty, paint)
        }
        paint.isFakeBoldText = false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) return true
        if (e.action == MotionEvent.ACTION_UP) {
            val pad = context.dpf(4f)
            val segW = (width - 2 * pad) / labels.size
            val index = ((e.x - pad) / segW).toInt().coerceIn(0, labels.size - 1)
            if (index != selected) {
                select(index)
                onSelect(index)
            }
            performClick()
            return true
        }
        return super.onTouchEvent(e)
    }
}
