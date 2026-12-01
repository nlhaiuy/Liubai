package com.liubai.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 固定浅色：白底、浅蓝灰分区、一个柔和的蓝。 */
private val Light = lightColorScheme(
    primary = Color(0xFF3566D6), onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EFFD), onPrimaryContainer = Color(0xFF2450B0),
    secondaryContainer = Color(0xFFE8EFFD), onSecondaryContainer = Color(0xFF2450B0),
    background = Color(0xFFF4F6FA), onBackground = Color(0xFF1D2433),
    surface = Color.White, onSurface = Color(0xFF1D2433),
    surfaceVariant = Color(0xFFF1F4F9), onSurfaceVariant = Color(0xFF5D697C),
    outline = Color(0xFFB4BDCC), outlineVariant = Color(0xFFEBEEF4),
)

/** 演示屏沿用旧版的高对比配色：深色黑边 + 深蓝画面，白色遮罩一眼能看清。 */
object Stage {
    val edge = Color(0xFF2B3042)
    val outline = Color(0xFFC3D0EC)
    val text = Color(0xFF1D2433)
    val chip = Color(0xFFEDF1FA)
}

/** 授权提示卡。 */
object Notice {
    val back = Color(0xFFFFF8E6)
    val title = Color(0xFF5C4410)
    val note = Color(0xFF7A6535)
    val line = Color(0x1A7A5A12)
}

@Composable
fun LiubaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Light, content = content)
}
