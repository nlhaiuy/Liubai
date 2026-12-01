package com.liubai.app.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.widget.TextView
import kotlin.math.roundToInt

/** 底部大开关：关着时是蓝色渐变的“开启…”，开着时翻成白底蓝边的“关闭…”。 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class PowerButton(c: Context, private val offText: String, private val onText: String) : TextView(c) {
    private var t = 0f          // 0 = 关，1 = 开
    private var anim: ValueAnimator? = null
    private val bg = GradientDrawable().apply {
        orientation = GradientDrawable.Orientation.TL_BR
        cornerRadius = c.dpf(31f)
    }

    init {
        gravity = Gravity.CENTER
        textSize = 17f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.04f
        background = bg
        Ui.lift(this, 8f, 0x404F7CFF, 0x884F7CFF.toInt())
        isClickable = true
        apply()
    }

    fun setOn(on: Boolean, animate: Boolean) {
        val to = if (on) 1f else 0f
        anim?.cancel()
        text = if (on) onText else offText
        if (!animate || !isLaidOut) {
            t = to
            apply()
            return
        }
        anim = ValueAnimator.ofFloat(t, to).apply {
            duration = 300
            addUpdateListener { t = it.animatedValue as Float; apply() }
            start()
        }
    }

    private fun apply() {
        bg.colors = intArrayOf(Ui.blend(Ui.PRI2, Ui.WHITE, t), Ui.blend(Ui.PRI, Ui.WHITE, t))
        bg.setStroke(context.dpf(1.5f).roundToInt(), Ui.blend(0x004F7CFF, Ui.PRI, t))
        setTextColor(Ui.blend(Ui.WHITE, Ui.PRI, t))
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN ->
                animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }
        return super.onTouchEvent(e)
    }
}
