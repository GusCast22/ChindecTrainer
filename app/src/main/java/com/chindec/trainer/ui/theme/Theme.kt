package com.chindec.trainer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.dp
import com.chindec.trainer.domain.Hand

/** App-specific semantic colors (hands, zones, phases), tuned per light/dark. */
@Immutable
data class ChindecColors(
    val brand: Color,
    val left: Color,
    val right: Color,
    val good: Color,
    val warn: Color,
    val bad: Color,
    val idle: Color,
    val rest: Color,
) {
    fun hand(h: Hand): Color = if (h == Hand.LEFT) left else right
}

val DarkChindecColors = ChindecColors(
    brand = Color(0xFFFF5A1F),
    left = Color(0xFF38BDF8),
    right = Color(0xFFC084FC),
    good = Color(0xFF34D399),
    warn = Color(0xFFFBBF24),
    bad = Color(0xFFF87171),
    idle = Color(0xFF94A3B8),
    rest = Color(0xFF60A5FA),
)

val LightChindecColors = ChindecColors(
    brand = Color(0xFFE5480F),
    left = Color(0xFF0284C7),
    right = Color(0xFF9333EA),
    good = Color(0xFF059669),
    warn = Color(0xFFD97706),
    bad = Color(0xFFDC2626),
    idle = Color(0xFF64748B),
    rest = Color(0xFF2563EB),
)

val LocalChindecColors = staticCompositionLocalOf { DarkChindecColors }

object AppTheme {
    val colors: ChindecColors
        @Composable @ReadOnlyComposable
        get() = LocalChindecColors.current
}

/** Condensed bold numerals for big force readouts (falls back to the default family). */
val NumeralFamily: FontFamily by lazy {
    try {
        FontFamily(Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)))
    } catch (e: Throwable) {
        FontFamily.Default
    }
}

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFF5A1F),
    onPrimary = Color(0xFF1A0700),
    primaryContainer = Color(0xFF4A1A08),
    onPrimaryContainer = Color(0xFFFFDBCC),
    secondary = Color(0xFFA5B4C8),
    onSecondary = Color(0xFF0B1220),
    secondaryContainer = Color(0xFF263345),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF00281A),
    background = Color(0xFF0A0D12),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF0A0D12),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF1C2430),
    onSurfaceVariant = Color(0xFF9AA6B5),
    surfaceContainerLowest = Color(0xFF06080B),
    surfaceContainerLow = Color(0xFF0F141A),
    surfaceContainer = Color(0xFF131921),
    surfaceContainerHigh = Color(0xFF19202A),
    surfaceContainerHighest = Color(0xFF222B37),
    outline = Color(0xFF3A4656),
    outlineVariant = Color(0xFF242E3B),
    error = Color(0xFFF87171),
    onError = Color(0xFF2A0A0A),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFFE5480F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCC),
    onPrimaryContainer = Color(0xFF3A1000),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = Color(0xFFF4F6F9),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF4F6F9),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE3E8EF),
    onSurfaceVariant = Color(0xFF516072),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEEF2F6),
    surfaceContainerHighest = Color(0xFFE5EAF0),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFDCE2EA),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

private val AppTypography: Typography = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ChindecTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChindecColors provides if (darkTheme) DarkChindecColors else LightChindecColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
