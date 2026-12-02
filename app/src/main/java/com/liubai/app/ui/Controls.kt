package com.liubai.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 分段选择器：浅蓝底槽里一块白色滑块，选中项的文字和图标是主题色。
 * glyphs 不为空时，每段文字前面画一个对应宽高比的小画幅图标（16:9 / 4:3）。
 */
@Composable
fun Segmented(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    glyphs: List<Float>? = null,
) {
    val pos by animateFloatAsState(selected.toFloat(), tween(260, easing = FastOutSlowInEasing),
        label = "segment")
    BoxWithConstraints(
        modifier.fillMaxWidth().height(54.dp)
            .semantics { contentDescription = "已选 ${labels.getOrNull(selected).orEmpty()}" }
            .pointerInput(labels.size, selected) {
                detectTapGestures { o ->
                    val pad = 4.dp.toPx()
                    val segW = (size.width - 2 * pad) / labels.size
                    val i = ((o.x - pad) / segW).toInt().coerceIn(0, labels.size - 1)
                    if (i != selected) onSelect(i)
                }
            },
    ) {
        Box(Modifier.fillMaxSize().padding(vertical = 4.dp)
            .background(Palette.CHIP, RoundedCornerShape(14.dp)))
        val segW = (maxWidth - 8.dp) / labels.size
        Box(
            Modifier.offset(x = 4.dp + segW * pos, y = 8.dp).size(segW, 38.dp)
                .softShadow(3.dp, 11.dp, strong = true)
                .background(Palette.WHITE, RoundedCornerShape(11.dp)),
        )
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, label ->
                val near = 1f - min(1f, abs(i - pos))
                val color = lerp(Palette.DIM, Palette.PRI, near)   // 选中项：主题色
                Row(Modifier.weight(1f), Arrangement.Center, Alignment.CenterVertically) {
                    val g = glyphs?.getOrNull(i) ?: 0f
                    if (g > 0f) {
                        val h = if (g < 1f) 17.dp else 12.dp
                        Box(Modifier.height(h).width(h * g)
                            .border(2.dp, color, RoundedCornerShape(3.dp)))
                        Spacer(Modifier.width(8.dp))
                    }
                    Txt(label, 15f, color, bold = near > 0.5f, maxLines = 1)
                }
            }
        }
    }
}

/**
 * 宽度微调滑条，每 1dp 一档。蓝色渐变从 0 刻度填到滑块，当前数值写在白色滑块里；
 * 滑块是单独的圆形控件，用系统的真阴影，不再用画布叠出来的假阴影。
 */
@Composable
fun OffsetSlider(
    value: Int,
    minValue: Int,
    maxValue: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    val minState by rememberUpdatedState(minValue)
    val maxState by rememberUpdatedState(maxValue)
    val valueState by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val grow by animateFloatAsState(if (dragging) 1.08f else 1f, tween(100), label = "thumb")

    BoxWithConstraints(
        modifier.fillMaxWidth().height(56.dp)
            .semantics { contentDescription = "宽度微调" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    dragging = true
                    var last = valueState
                    fun emit(x: Float) {
                        val inset = 26.dp.toPx()
                        val t = ((x - inset) / maxOf(1f, size.width - 2 * inset))
                        val v = (minState + t * (maxState - minState)).roundToInt()
                            .coerceIn(minState, maxState)
                        if (v != last) {
                            last = v
                            change(v)
                        }
                    }
                    emit(down.position.x)
                    down.consume()
                    while (true) {
                        val ch = awaitPointerEvent().changes.first()
                        if (!ch.pressed) break
                        emit(ch.position.x)
                        ch.consume()
                    }
                    dragging = false
                }
            },
    ) {
        val inset = 26.dp
        val trackWidth = maxWidth - inset * 2
        fun xDp(v: Int): Dp = inset + trackWidth * ((v - minValue) / (maxValue - minValue).toFloat())

        Canvas(Modifier.fillMaxSize()) {
            val insetPx = inset.toPx()
            val cy = size.height / 2f
            val half = 2.dp.toPx()
            fun xFor(v: Int) = insetPx + (v - minValue) / (maxValue - minValue).toFloat() *
                (size.width - 2 * insetPx)
            val x = xFor(value)
            val zero = xFor(0)
            val left = insetPx
            val right = size.width - insetPx

            drawRoundRect(Palette.TRACK, Offset(left, cy - half), Size(right - left, 2 * half),
                CornerRadius(half))
            val from = min(zero, x)
            val to = maxOf(zero, x)
            if (to - from > 0.5f) {
                drawRoundRect(
                    Brush.horizontalGradient(listOf(Palette.PRI2, Palette.PRI), left, right),
                    Offset(from, cy - half), Size(to - from, 2 * half), CornerRadius(half))
            }
            drawRoundRect(Color(0xFFC9D5EE), Offset(zero - 1.dp.toPx(), cy - 7.dp.toPx()),
                Size(2.dp.toPx(), 14.dp.toPx()), CornerRadius(1.dp.toPx()))
        }

        val radius = 16.dp
        Box(
            Modifier.offset(x = xDp(value) - radius, y = 28.dp - radius).size(radius * 2)
                .graphicsLayer { scaleX = grow; scaleY = grow }
                .shadow(if (dragging) 8.dp else 6.dp, CircleShape, false,
                    Color(0x553566D6), Color(0x883566D6))
                .background(Palette.WHITE, CircleShape)
                .border(2.dp, Palette.PRI, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val label = (if (value > 0) "+" else "") + value
            Txt(label, if (abs(value) >= 100) 10f else 11f, Palette.INK, bold = true, maxLines = 1)
        }
    }
}

/** 底部大开关：关着时是蓝色渐变的“开启…”，开着时翻成白底蓝边的“关闭…”。 */
@Composable
fun PowerButton(
    on: Boolean,
    offText: String,
    onText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "power")
    val shape = RoundedCornerShape(31.dp)
    Box(
        modifier.tap(scale = 0.97f, onClick = onClick)
            .shadow(8.dp, shape, false, Color(0x403566D6), Color(0x883566D6))
            .clip(shape)
            .background(Brush.linearGradient(
                listOf(lerp(Palette.PRI2, Palette.WHITE, t), lerp(Palette.PRI, Palette.WHITE, t))))
            .border(1.5.dp, lerp(Color(0x003566D6), Palette.PRI, t), shape),
        contentAlignment = Alignment.Center,
    ) {
        Txt(if (on) onText else offText, 17f, lerp(Palette.WHITE, Palette.PRI, t),
            bold = true, spacing = 0.04f)
    }
}
