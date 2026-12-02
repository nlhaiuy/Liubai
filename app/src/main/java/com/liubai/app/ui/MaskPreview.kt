package com.liubai.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liubai.app.Prefs
import com.liubai.app.R
import com.liubai.app.ScreenMetrics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull

private const val SCENE_W = 160f
private const val SCENE_H = 90f

/** 用真实屏幕的比例，小窗 / 分屏时也和真正的遮罩一致。 */
fun previewAspect(c: android.content.Context): Float {
    val s = ScreenMetrics.real(c)
    return (s.longPx / s.shortPx).coerceIn(16f / 9f, 2.4f)
}

/**
 * 演示屏：中间放一张示意画面；开启后，两边（横屏）或上下（竖屏）的黑边变成白色。
 * 比例、微调与真实遮罩算法一致。
 *
 * 竖屏下直接在演示屏上操作：上下滑动 = 移动视频；点上 / 下半部分 = 移 1dp，按住先慢后快地连续调。
 */
@Composable
fun MaskPreview(
    on: Boolean,
    portrait: Boolean,
    ratio: Float,
    pos: Float,
    offset: Int,
    minValue: Int,
    maxValue: Int,
    screenW: Dp,
    screenH: Dp,
    onShift: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val real = remember { ScreenMetrics.real(context) }
    val amount by animateFloatAsState(if (on) 1f else 0f, tween(380), label = "mask")
    val shown by animateFloatAsState(ratio, tween(260, easing = FastOutSlowInEasing),
        label = "ratio")
    val scene = painterResource(R.drawable.demo_scene)
    val slop = LocalViewConfiguration.current.touchSlop

    var pressDir by remember { mutableIntStateOf(0) }       // 0 = 没按；+1 = 上半部分；-1 = 下半部分
    var lastDir by remember { mutableIntStateOf(1) }
    val press by animateFloatAsState(if (pressDir != 0) 1f else 0f,
        tween(if (pressDir != 0) 70 else 260), label = "press")

    val offsetNow by rememberUpdatedState(offset)
    val minNow by rememberUpdatedState(minValue)
    val maxNow by rememberUpdatedState(maxValue)
    val shiftNow by rememberUpdatedState(onShift)
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier.size(screenW, screenH)
            .shadow(14.dp, shape, false, Color(0x302B3A78), Color(0x302B3A78))
            .clip(shape)
            .background(Palette.EDGE)
            .border(1.dp, Palette.OUTLINE, shape)
            .then(if (!portrait) Modifier else Modifier.pointerInput(real) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val dir = if (down.position.y < size.height / 2f) 1 else -1
                    lastDir = dir
                    pressDir = dir
                    fun step(d: Int) {
                        val v = (offsetNow + d).coerceIn(minNow, maxNow)
                        if (v != offsetNow) shiftNow(v)
                    }
                    val startY = down.position.y
                    val startValue = offsetNow
                    // 0 = 没定；1 = 滑动；2 = 松手（点按）
                    val first = withTimeoutOrNull(380L) {
                        var out = 0
                        while (out == 0) {
                            val ch = awaitPointerEvent().changes.first()
                            if (!ch.pressed) out = 2
                            else if (abs(ch.position.y - startY) > slop) out = 1
                        }
                        out
                    }
                    when (first) {
                        2 -> step(dir)                        // 单点：只动 1dp
                        1 -> {                                // 滑动：手指往上 → 视频往上
                            pressDir = 0
                            val scale = size.width / real.shortPx
                            while (true) {
                                val ch = awaitPointerEvent().changes.first()
                                if (!ch.pressed) break
                                val moved = -(ch.position.y - startY) / (scale * real.density)
                                val v = (startValue + moved).roundToInt().coerceIn(minNow, maxNow)
                                if (v != offsetNow) shiftNow(v)
                                ch.consume()
                            }
                        }
                        else -> {                             // 按住：先慢后快地连续调
                            var n = 0
                            step(dir)
                            while (true) {
                                val wait = if (n < 6) 130L else if (n < 16) 75L else 40L
                                val released = withTimeoutOrNull(wait) {
                                    while (awaitPointerEvent().changes.any { it.pressed }) { }
                                    true
                                }
                                if (released != null) break
                                step(dir)
                                n++
                            }
                        }
                    }
                    pressDir = 0
                }
            }),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = size.width
            val sh = size.height
            val scale = if (portrait) sw / real.shortPx else sw / real.longPx
            val off = offset * real.density * scale
            val a: Float
            val b: Float
            if (portrait) {
                val p = ScreenMetrics.portraitPos(context, pos, real.longPx, real.shortPx, shown)
                val vh = sw / shown
                val free = max(0f, sh - vh)
                // 竖屏微调是移动视频（正数 = 往上移）
                val top = (free * p - off).coerceIn(0f, free)
                a = top
                b = free - top
                drawScene(scene, 0f, top, sw, vh)
            } else {
                val vw = min(sw, sh * shown)
                val left = (sw - vw) / 2f
                a = (left + off).coerceIn(0f, sw / 2f)
                b = a
                drawScene(scene, left, 0f, vw, sh)
            }

            // 遮罩：黑边 → 白边
            val edgeColor = lerp(Palette.EDGE, Color.White, amount)
            val edge = 10.dp.toPx()
            val dark = Color(0xFF1F2638).copy(alpha = 0x2E / 255f * amount)
            val none = Color(0xFF1F2638).copy(alpha = 0f)
            val shade = amount > 0.01f
            if (portrait) {
                if (a > 0f) drawRect(edgeColor, Offset.Zero, Size(sw, a))
                if (b > 0f) drawRect(edgeColor, Offset(0f, sh - b), Size(sw, b))
                // 白边靠视频一侧的一点点阴影，让白边和画面分得开
                if (shade && a > 0f) drawRect(
                    Brush.verticalGradient(listOf(dark, none), a, a + edge),
                    Offset(0f, a), Size(sw, edge))
                if (shade && b > 0f) drawRect(
                    Brush.verticalGradient(listOf(none, dark), sh - b - edge, sh - b),
                    Offset(0f, sh - b - edge), Size(sw, edge))
            } else {
                drawRect(edgeColor, Offset.Zero, Size(a, sh))
                drawRect(edgeColor, Offset(sw - b, 0f), Size(b, sh))
                if (shade && a > 0f) drawRect(
                    Brush.horizontalGradient(listOf(dark, none), a, a + edge),
                    Offset(a, 0f), Size(edge, sh))
                if (shade && b > 0f) drawRect(
                    Brush.horizontalGradient(listOf(none, dark), sw - b - edge, sw - b),
                    Offset(sw - b - edge, 0f), Size(edge, sh))
            }

            if (portrait && press > 0.001f) drawPressFeedback(sw, sh, lastDir, press)
        }
    }
}

/** 示意画面按“铺满并居中裁切”画进视频区域。 */
private fun DrawScope.drawScene(scene: Painter, left: Float, top: Float, w: Float, h: Float) {
    if (w < 1f || h < 1f) return
    val s = max(w / SCENE_W, h / SCENE_H)
    val dw = SCENE_W * s
    val dh = SCENE_H * s
    clipRect(left, top, left + w, top + h) {
        translate(left + (w - dw) / 2f, top + (h - dh) / 2f) {
            with(scene) { draw(Size(dw, dh)) }
        }
    }
}

/** 被点的那一半泛起淡蓝，中间浮出带圆底的 ▲ / ▼。 */
private fun DrawScope.drawPressFeedback(sw: Float, sh: Float, dir: Int, press: Float) {
    val up = dir > 0
    val top = if (up) 0f else sh / 2f
    val bottom = if (up) sh / 2f else sh
    drawRect(Palette.PRI.copy(alpha = 0x40 / 255f * press), Offset(0f, top), Size(sw, bottom - top))
    val g = sw * 0.12f * (0.8f + 0.2f * press)
    val x = sw / 2f
    val y = (top + bottom) / 2f
    drawCircle(Palette.PRI.copy(alpha = 0xE6 / 255f * press), g * 1.7f, Offset(x, y))
    val sign = if (up) 1f else -1f
    val tri = Path().apply {
        moveTo(x - g, y + sign * g * 0.55f)
        lineTo(x + g, y + sign * g * 0.55f)
        lineTo(x, y - sign * g * 0.7f)
        close()
    }
    drawPath(tri, Color.White.copy(alpha = press))
}
