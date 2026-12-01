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

/** 演示台：浅蓝灰底；屏幕颜色压深一点，白色遮罩才看得清。 */
object Stage {
    val back = Color(0xFFE6ECF8)
    val screen = Color(0xFF93A3BF)
    val frame = Color(0xFFC3CEE2)
    val text = Color(0xFF1D2433)
    val chip = Color.White
    val track = Color(0xFFD7DFF0)
}

@Composable
fun LiubaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Light, content = content)
}
