package com.liubai.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 黑白为主，朱红只用于“需要你注意”和“正在生效”。 */
private val Light = lightColorScheme(
    primary = Color(0xFFC93422), onPrimary = Color.White,
    primaryContainer = Color(0xFFFBE8E5), onPrimaryContainer = Color(0xFF7A1D12),
    background = Color(0xFFF4F4F2), onBackground = Color(0xFF161616),
    surface = Color.White, onSurface = Color(0xFF161616),
    surfaceVariant = Color(0xFFECECE9), onSurfaceVariant = Color(0xFF62625E),
    outline = Color(0xFFBDBDB8), outlineVariant = Color(0xFFE7E7E3),
    inverseSurface = Color(0xFF222224), inverseOnSurface = Color(0xFFF2F2EF),
    inversePrimary = Color(0xFFFF8A75),
    secondaryContainer = Color(0xFFECECE9), onSecondaryContainer = Color(0xFF161616),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF7560), onPrimary = Color(0xFF2B0702),
    primaryContainer = Color(0xFF45201A), onPrimaryContainer = Color(0xFFFFD9D2),
    background = Color(0xFF0D0D0E), onBackground = Color(0xFFF0F0ED),
    surface = Color(0xFF19191B), onSurface = Color(0xFFF0F0ED),
    surfaceVariant = Color(0xFF27272A), onSurfaceVariant = Color(0xFFA3A39F),
    outline = Color(0xFF55555A), outlineVariant = Color(0xFF2C2C30),
    inverseSurface = Color(0xFFEDEDEA), inverseOnSurface = Color(0xFF1B1B1D),
    inversePrimary = Color(0xFFC93422),
    secondaryContainer = Color(0xFF27272A), onSecondaryContainer = Color(0xFFF0F0ED),
)

/** 放映台：深浅色模式下都保持深色，白色遮罩在上面才看得清。 */
object Stage {
    val back = Color(0xFF141416)
    val screen = Color(0xFF000000)
    val frame = Color(0xFF3A3A3F)
    val text = Color(0xFFF2F2EF)
    val dim = Color(0xFF9A9AA0)
    val chip = Color(0xFF28282C)
}

@Composable
fun LiubaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
