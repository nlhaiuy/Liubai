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
    background = Color.White, onBackground = Color(0xFF1D2433),
    surface = Color.White, onSurface = Color(0xFF1D2433),
    surfaceVariant = Color(0xFFF1F4F9), onSurfaceVariant = Color(0xFF5D697C),
    outline = Color(0xFFB4BDCC), outlineVariant = Color(0xFFEBEEF4),
)

/** 演示屏的颜色：浅色系，但要让白色遮罩看得清。 */
object Stage {
    val screen = Color(0xFF93A3BF)
    val frame = Color(0xFFCBD4E4)
}

@Composable
fun LiubaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Light, content = content)
}
