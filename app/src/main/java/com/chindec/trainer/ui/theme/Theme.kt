package com.chindec.trainer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ScaleOrange = Color(0xFFFF5A1F)

private val DarkColors = darkColorScheme(
    primary = ScaleOrange,
    onPrimary = Color.Black,
    secondary = Color(0xFF4FC3F7),
    onSecondary = Color.Black,
    background = Color(0xFF0E0F12),
    onBackground = Color(0xFFF4F4F4),
    surface = Color(0xFF15171B),
    onSurface = Color(0xFFF4F4F4),
    surfaceVariant = Color(0xFF24272E),
    onSurfaceVariant = Color(0xFFC9CCD3),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFD84315),
    onPrimary = Color.White,
    secondary = Color(0xFF0277BD),
    onSecondary = Color.White,
)

object ForceColors {
    val good = Color(0xFF43A047)
    val warn = Color(0xFFFFA000)
    val bad = Color(0xFFE53935)
    val idle = Color(0xFF9E9E9E)
    val left = Color(0xFF4FC3F7)
    val right = Color(0xFFFF8A65)
    val zone = Color(0xFF43A047)
}

@Composable
fun ChindecTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
