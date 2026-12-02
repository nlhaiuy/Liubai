package com.liubai.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** 留白的配色：浅蓝白底、白色卡片、一抹主题蓝。 */
object Palette {
    val BG = Color(0xFFF3F6FC)
    val BG_CLEAR = Color(0x00F3F6FC)
    val CARD = Color(0xFFFFFFFF)
    val WHITE = Color(0xFFFFFFFF)
    val INK = Color(0xFF1F2638)
    val TITLE = Color(0xFF2A3A72)
    val DIM = Color(0xFF5F6A83)
    val LINE = Color(0xFFE9EEF7)
    val CHIP = Color(0xFFEAF0FB)
    val TRACK = Color(0xFFDDE5F3)
    val PRI = Color(0xFF3566D6)
    val PRI2 = Color(0xFF5C84E4)
    val PRI_SOFT = Color(0xFFE8EFFD)
    val SWITCH_OFF = Color(0xFFC9D1E3)
    val EDGE = Color(0xFF2B3042)
    val OUTLINE = Color(0xFFC3D0EC)
    val NOTE_BG = Color(0xFFE8EFFD)
    val NOTE_LINE = Color(0x243566D6)
    val ALERT = Color(0xFFD97706)

    val SHADOW_AMBIENT = Color(0x293566D6)
    val SHADOW_SPOT = Color(0x543566D6)
    val SOFT_AMBIENT = Color(0x263566D6)
    val SOFT_SPOT = Color(0x403566D6)
}

/** 文字。粗体、颜色、字号一次给全，不用 Material。 */
@Composable
fun Txt(
    text: String,
    size: Float,
    color: Color,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    spacing: Float = 0f,
) {
    BasicText(
        text, modifier,
        style = TextStyle(
            color = color, fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else null,
            letterSpacing = spacing.em,
        ),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Txt(text: AnnotatedString, size: Float, color: Color, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style = TextStyle(color = color, fontSize = size.sp))
}

/** 按下时轻轻缩一下、松手弹回，不带波纹。 */
fun Modifier.tap(enabled: Boolean = true, scale: Float = 0.95f, onClick: () -> Unit): Modifier =
    composed {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val s by animateFloatAsState(if (pressed) scale else 1f, tween(110), label = "tap")
        graphicsLayer { scaleX = s; scaleY = s }
            .clickable(interactionSource = source, indication = null, enabled = enabled,
                onClick = onClick)
    }

/** 淡蓝色的柔和阴影。 */
fun Modifier.softShadow(elevation: Dp, radius: Dp, strong: Boolean = false): Modifier = shadow(
    elevation, RoundedCornerShape(radius), false,
    if (strong) Palette.SHADOW_AMBIENT else Palette.SOFT_AMBIENT,
    if (strong) Palette.SHADOW_SPOT else Palette.SOFT_SPOT,
)

/** 白色圆角卡片。 */
@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.softShadow(6.dp, radius, strong = true)
            .background(Palette.CARD, RoundedCornerShape(radius)),
        content = content,
    )
}

/** 细分隔线。 */
@Composable
fun Hairline(color: Color = Palette.LINE) {
    Box(Modifier.fillMaxWidth().height(0.7.dp).background(color))
}
