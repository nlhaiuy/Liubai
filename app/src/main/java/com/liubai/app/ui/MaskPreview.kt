package com.liubai.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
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
 * 横屏和竖屏是同一块屏幕：切换时外框连续变形，画面淡出再淡入；容器高度固定，页面不跳。
 * 竖屏时可以直接操作演示屏：上下滑动移动视频；点上半部分上移 1dp，点下半部分下移 1dp，按住连续调。
 */
@Composable
fun MaskPreview(spec: PreviewSpec, height: Dp, onShift: (Int) -> Unit) {
    val context = LocalContext.current
    val screen = remember { ScreenMetrics.real(context) }
    val ratio by animateFloatAsState(spec.ratio, tween(260), label = "ratio")
    val amount by animateFloatAsState(if (spec.active) 1f else 0f, tween(380), label = "mask")
    var pressed by remember { mutableIntStateOf(0) }    // +1 上半部分，-1 下半部分，0 没按
    val current by rememberUpdatedState(spec)
    val shift by rememberUpdatedState(onShift)

    // 0 = 横屏，1 = 竖屏
    val turn by animateFloatAsState(
        if (spec.portrait) 1f else 0f, tween(360, easing = FastOutSlowInEasing), label = "turn")
    val drawPortrait = turn > 0.5f
    val content = abs(turn - 0.5f) * 2f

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

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center
    ) {
        val aspect = (screen.longPx / screen.shortPx).coerceIn(16f / 9f, 2.4f)
        val landscapeWidth = minOf(maxWidth, height * aspect)
        val frameWidth = lerp(landscapeWidth, height * (screen.shortPx / screen.longPx), turn)
        val frameHeight = lerp(landscapeWidth / aspect, height, turn)
        Canvas(
            Modifier.size(frameWidth, frameHeight).then(gestures).semantics {
                contentDescription = if (spec.portrait) "竖屏演示，上下滑动移动视频" else "横屏演示"
            }
        ) {
            val radius = CornerRadius(14.dp.toPx())
            val outline =
                Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, radius)) }
            clipPath(outline) {
                drawRect(Stage.screen)
                val maskColor = Color.White.copy(alpha = amount * content)
                val scale =
                    if (drawPortrait) size.width / screen.shortPx else size.width / screen.longPx
                val offsetPx = spec.offsetDp * screen.density * scale
                if (drawPortrait) {
                    val pos = ScreenMetrics.portraitPos(
                        context, spec.storedPos, screen.longPx, screen.shortPx, ratio)
                    val videoH = size.width / ratio
                    val free = max(0f, size.height - videoH)
                    val top = (free * pos - offsetPx).coerceIn(0f, free)
                    video(Offset(0f, top), Size(size.width, videoH), content)
                    drawRect(maskColor, Offset.Zero, Size(size.width, top))
                    drawRect(maskColor, Offset(0f, top + videoH), Size(size.width, free - top))
                } else {
                    val videoW = min(size.width, size.height * ratio)
                    val left = (size.width - videoW) / 2f
                    video(Offset(left, 0f), Size(videoW, size.height), content)
                    val bar = (left + offsetPx).coerceIn(0f, size.width / 2f)
                    drawRect(maskColor, Offset.Zero, Size(bar, size.height))
                    drawRect(maskColor, Offset(size.width - bar, 0f), Size(bar, size.height))
                }
                if (pressed != 0) {
                    val half = size.height / 2f
                    drawRect(
                        Color(0x403566D6),
                        Offset(0f, if (pressed > 0) 0f else half), Size(size.width, half))
                }
            }
            drawRoundRect(Stage.frame, cornerRadius = radius, style = Stroke(1.5.dp.toPx()))
        }
    }
}

/** 假装在放的视频：一幅浅色远山。 */
private fun DrawScope.video(at: Offset, area: Size, alpha: Float) {
    val x = at.x
    val y = at.y
    val w = area.width
    val h = area.height
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFFA9C4F0), Color(0xFFF3DCCD)), y, y + h),
        at, area, alpha = alpha)
    drawCircle(Color(0xFFFFF4DF), min(w, h) * 0.11f, Offset(x + w * 0.66f, y + h * 0.48f),
        alpha = alpha)
    drawPath(Path().apply {
        moveTo(x, y + h * 0.72f)
        lineTo(x + w * 0.28f, y + h * 0.5f)
        lineTo(x + w * 0.52f, y + h * 0.74f)
        lineTo(x + w * 0.78f, y + h * 0.6f)
        lineTo(x + w, y + h * 0.76f)
        lineTo(x + w, y + h)
        lineTo(x, y + h)
        close()
    }, Color(0xFF8DA3C9), alpha = alpha)
    drawPath(Path().apply {
        moveTo(x, y + h * 0.86f)
        lineTo(x + w * 0.4f, y + h * 0.72f)
        lineTo(x + w, y + h * 0.9f)
        lineTo(x + w, y + h)
        lineTo(x, y + h)
        close()
    }, Color(0xFF6F85AD), alpha = alpha)
}
