package com.liubai.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liubai.app.ScreenMetrics
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 演示屏的参数。画法和 MaskService 的遮罩算法一致。 */
data class PreviewSpec(
    val portrait: Boolean,
    val ratio: Float,
    val offsetDp: Int,
    val storedPos: Float,
    val active: Boolean,
    val range: IntRange,
)

/**
 * 竖屏时可以直接操作演示屏：上下滑动移动视频；点上半部分上移 1dp，点下半部分下移 1dp，按住连续调。
 */
@Composable
fun MaskPreview(spec: PreviewSpec, height: Dp, onShift: (Int) -> Unit) {
    val context = LocalContext.current
    val screen = remember { ScreenMetrics.real(context) }
    // 改画幅时平滑过渡；切换横竖屏时直接换
    val ratio = key(spec.portrait) {
        animateFloatAsState(spec.ratio, tween(260), label = "ratio").value
    }
    val amount by animateFloatAsState(if (spec.active) 1f else 0f, tween(380), label = "mask")
    var pressed by remember { mutableIntStateOf(0) }    // +1 上半部分，-1 下半部分，0 没按
    val current by rememberUpdatedState(spec)
    val shift by rememberUpdatedState(onShift)

    val sizing = if (spec.portrait) {
        Modifier.height(height).width(height * (screen.shortPx / screen.longPx))
    } else {
        Modifier.fillMaxWidth().height(height)
    }

    val gestures = if (!spec.portrait) Modifier else Modifier.pointerInput(Unit) {
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val direction = if (down.position.y < size.height / 2f) 1 else -1
                val start = current.offsetDp
                var value = start
                var dragging = false
                var repeating = false
                fun move(to: Int) {
                    val v = to.coerceIn(current.range.first, current.range.last)
                    if (v != value) {
                        value = v
                        shift(v)
                    }
                }
                pressed = direction
                val hold = launch {
                    delay(380)
                    repeating = true
                    var n = 0
                    while (true) {
                        move(value + direction)
                        n++
                        delay(repeatDelay(n))
                    }
                }
                var released = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        released = !change.isConsumed
                        change.consume()
                        break
                    }
                    val dy = change.position.y - down.position.y
                    if (!repeating && !dragging && abs(dy) > viewConfiguration.touchSlop) {
                        dragging = true
                        pressed = 0
                        hold.cancel()
                    }
                    if (dragging) {
                        // 演示屏上 1 个真实像素对应多少，再换回真实 dp；手指往上 = 视频往上
                        val scale = size.width / screen.shortPx
                        move((start - dy / (scale * screen.density)).roundToInt())
                    }
                    if (change.positionChange() != Offset.Zero) change.consume()
                }
                hold.cancel()
                pressed = 0
                if (released && !dragging && !repeating) move(value + direction)
            }
        }
    }

    Canvas(
        sizing.shadow(8.dp, RoundedCornerShape(16.dp)).then(gestures).semantics {
            contentDescription = if (spec.portrait) "竖屏演示，上下滑动移动视频" else "横屏演示"
        }
    ) {
        val radius = CornerRadius(16.dp.toPx())
        val outline =
            Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, radius)) }
        clipPath(outline) {
            drawRect(Stage.edge)
            val maskColor = lerp(Stage.edge, Color.White, amount)
            val scale =
                if (spec.portrait) size.width / screen.shortPx else size.width / screen.longPx
            val offsetPx = spec.offsetDp * screen.density * scale
            val edge = 10.dp.toPx()
            val shade = Color(0xFF1F2638).copy(alpha = 0.22f * amount)
            val clear = Color(0x001F2638)
            if (spec.portrait) {
                val pos = ScreenMetrics.portraitPos(
                    context, spec.storedPos, screen.longPx, screen.shortPx, ratio)
                val videoH = size.width / ratio
                val free = max(0f, size.height - videoH)
                val top = (free * pos - offsetPx).coerceIn(0f, free)
                val bottom = free - top
                video(Offset(0f, top), Size(size.width, videoH))
                drawRect(maskColor, Offset.Zero, Size(size.width, top))
                drawRect(maskColor, Offset(0f, size.height - bottom), Size(size.width, bottom))
                // 白边靠画面一侧的一点阴影，让边界更清楚
                if (top > 0f) drawRect(
                    Brush.verticalGradient(listOf(shade, clear), top, top + edge),
                    Offset(0f, top), Size(size.width, edge))
                if (bottom > 0f) drawRect(
                    Brush.verticalGradient(
                        listOf(clear, shade), size.height - bottom - edge, size.height - bottom),
                    Offset(0f, size.height - bottom - edge), Size(size.width, edge))
            } else {
                val videoW = min(size.width, size.height * ratio)
                val left = (size.width - videoW) / 2f
                video(Offset(left, 0f), Size(videoW, size.height))
                val bar = (left + offsetPx).coerceIn(0f, size.width / 2f)
                drawRect(maskColor, Offset.Zero, Size(bar, size.height))
                drawRect(maskColor, Offset(size.width - bar, 0f), Size(bar, size.height))
                if (bar > 0f) {
                    drawRect(Brush.horizontalGradient(listOf(shade, clear), bar, bar + edge),
                        Offset(bar, 0f), Size(edge, size.height))
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(clear, shade), size.width - bar - edge, size.width - bar),
                        Offset(size.width - bar - edge, 0f), Size(edge, size.height))
                }
            }
            if (pressed != 0) feedback(pressed > 0)
        }
        drawRoundRect(Stage.outline, cornerRadius = radius, style = Stroke(1.dp.toPx()))
    }
}

/** 点按反馈：被点的一半泛起淡蓝，中间浮出带圆底的箭头。 */
private fun DrawScope.feedback(up: Boolean) {
    val blue = Color(0xFF4F7CFF)
    val half = size.height / 2f
    val top = if (up) 0f else half
    drawRect(blue.copy(alpha = 0.25f), Offset(0f, top), Size(size.width, half))
    val g = size.width * 0.12f
    val x = size.width / 2f
    val y = top + half / 2f
    val d = if (up) 1f else -1f
    drawCircle(blue, g * 1.7f, Offset(x, y))
    drawPath(Path().apply {
        moveTo(x - g, y + g * 0.55f * d)
        lineTo(x + g, y + g * 0.55f * d)
        lineTo(x, y - g * 0.7f * d)
        close()
    }, Color.White)
}

/** 假装在放的视频：深蓝画面加播放键。 */
private fun DrawScope.video(at: Offset, area: Size) {
    drawRect(
        Brush.linearGradient(
            listOf(Color(0xFF7F93D8), Color(0xFF4A5BA8), Color(0xFF323F7A)),
            at, Offset(at.x + area.width, at.y + area.height)),
        at, area)
    val x = at.x + area.width / 2f
    val y = at.y + area.height / 2f
    val t = min(area.width, area.height) * 0.14f
    drawPath(Path().apply {
        moveTo(x - t * 0.6f, y - t)
        lineTo(x - t * 0.6f, y + t)
        lineTo(x + t, y)
        close()
    }, Color(0xE0FFFFFF))
}
