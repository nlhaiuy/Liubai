package com.liubai.app

import android.content.Context
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.view.Display
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 真实屏幕尺寸（不受小窗 / 分屏影响）。 */
data class Screen(val longPx: Float, val shortPx: Float, val density: Float)

object ScreenMetrics {
    @Suppress("DEPRECATION")
    fun raw(c: Context): DisplayMetrics {
        val m = DisplayMetrics()
        val dm = c.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        dm.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
        return m
    }

    fun real(c: Context): Screen {
        val m = try { raw(c) } catch (e: Exception) { c.resources.displayMetrics }
        return Screen(
            max(m.widthPixels, m.heightPixels).toFloat(),
            min(m.widthPixels, m.heightPixels).toFloat(),
            m.density,
        )
    }

    private fun statusBarPx(c: Context): Int {
        val id = c.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) c.resources.getDimensionPixelSize(id)
        else (24 * c.resources.displayMetrics.density).roundToInt()
    }

    /** 竖屏视频的上下位置，占“屏幕高 − 视频高”的比例。stored < 0 表示紧贴状态栏下面。 */
    fun portraitPos(c: Context, stored: Float, screenH: Float, screenW: Float, ratio: Float): Float {
        if (stored >= 0f) return min(1f, stored)
        val free = max(1f, screenH - screenW / ratio)
        return min(1f, statusBarPx(c) / free)
    }

    /** 微调范围(dp)。横屏下限 = 一侧黑边宽度；竖屏是最多能移到贴顶 / 贴底。 */
    fun offsetRange(c: Context, portrait: Boolean, ratio: Float, storedPos: Float): IntRange {
        val s = real(c)
        if (!portrait) {
            val bar = max(0, floor((s.longPx - s.shortPx * ratio) / 2f / s.density).toInt())
            return -bar..Prefs.MAX_OFFSET
        }
        val free = max(0f, s.longPx - s.shortPx / Prefs.DEFAULT_RATIO)
        val pos = portraitPos(c, storedPos, s.longPx, s.shortPx, Prefs.DEFAULT_RATIO)
        return -floor(free * (1f - pos) / s.density).toInt()..floor(free * pos / s.density).toInt()
    }
}
