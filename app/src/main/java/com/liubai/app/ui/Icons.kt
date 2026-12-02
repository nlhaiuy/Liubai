package com.liubai.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.cos
import kotlin.math.sin

enum class Mark { MINUS, PLUS, RESET }

/** 自己画的小图标：线条粗细按尺寸等比，圆头圆角，不依赖字体里的符号。 */
@Composable
fun MarkIcon(mark: Mark, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val w = s * 0.11f
        val c = center
        val r = s / 2f
        when (mark) {
            Mark.MINUS -> drawLine(color, Offset(c.x - r * 0.82f, c.y), Offset(c.x + r * 0.82f, c.y),
                w, StrokeCap.Round)
            Mark.PLUS -> {
                drawLine(color, Offset(c.x - r * 0.82f, c.y), Offset(c.x + r * 0.82f, c.y),
                    w, StrokeCap.Round)
                drawLine(color, Offset(c.x, c.y - r * 0.82f), Offset(c.x, c.y + r * 0.82f),
                    w, StrokeCap.Round)
            }
            // ↺：先画一个顺时针的带箭头圆弧，再左右翻转
            Mark.RESET -> scale(-1f, 1f, c) {
                val rr = r * 0.72f
                val start = -60f
                val sweep = 280f
                drawArc(color, start, sweep, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2),
                    style = Stroke(w, cap = StrokeCap.Round))
                val a = Math.toRadians((start + sweep).toDouble())
                val end = Offset(c.x + rr * cos(a).toFloat(), c.y + rr * sin(a).toFloat())
                val tangent = Offset(-sin(a).toFloat(), cos(a).toFloat())   // 顺时针前进的方向
                val radial = Offset(cos(a).toFloat(), sin(a).toFloat())
                val len = s * 0.22f
                val head = Path().apply {
                    val tip = end + tangent * (len * 1.1f)
                    val b1 = end + radial * (len * 0.8f)
                    val b2 = end - radial * (len * 0.8f)
                    moveTo(tip.x, tip.y)
                    lineTo(b1.x, b1.y)
                    lineTo(b2.x, b2.y)
                    close()
                }
                drawPath(head, color)
                drawPath(head, color, style = Stroke(w * 0.6f, join = StrokeJoin.Round))
            }
        }
    }
}
