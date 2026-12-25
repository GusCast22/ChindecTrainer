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
import androidx.compose.ui.unit.sp
import com.chindec.trainer.domain.Hand

/*
 * Chalk on slate. The chrome is monochrome on purpose, so that color only ever
 * means something: blue and violet are the two hands, green / amber / red are
 * the force zone (in range / short / over). Actions are chalk (dark theme) or
 * ink (light theme).
 */

/** App-specific semantic colors (hands, zones, phases), tuned per light/dark. */
@Immutable
data class ChindecColors(
    /** Neutral accent for actions and plain data (chalk in dark, ink in light). */
    val brand: Color,
    val left: Color,
    val right: Color,
    val good: Color,
    val warn: Color,
    val bad: Color,
    val idle: Color,
    /** Rest phases: deliberately neutral so the screen calms down between pulls. */
    val rest: Color,
) {
    fun hand(h: Hand): Color = if (h == Hand.LEFT) left else right
}

val DarkChindecColors = ChindecColors(
    brand = Color(0xFFEEEDE8),
    left = Color(0xFF4DB8FF),
    right = Color(0xFFC792FF),
    good = Color(0xFF3DD68C),
    warn = Color(0xFFFFC24B),
    bad = Color(0xFFFF6B6B),
    idle = Color(0xFF8B949C),
    rest = Color(0xFFA2A9B1),
)

val LightChindecColors = ChindecColors(
    brand = Color(0xFF14181C),
    left = Color(0xFF0B7CC1),
    right = Color(0xFF8640D6),
    good = Color(0xFF0B8048),
    warn = Color(0xFFA86200),
    bad = Color(0xFFC93535),
    idle = Color(0xFF6B747C),
    rest = Color(0xFF59616A),
)

val LocalChindecColors = staticCompositionLocalOf { DarkChindecColors }

object AppTheme {
    val colors: ChindecColors
        @Composable @ReadOnlyComposable
        get() = LocalChindecColors.current
}

/** Condensed bold face for numbers and headings (falls back to the default family). */
val NumeralFamily: FontFamily by lazy {
    try {
        FontFamily(Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)))
    } catch (e: Throwable) {
        FontFamily.Default
    }
}

private val Chalk = Color(0xFFEEEDE8)
private val Slate = Color(0xFF111417)
private val Ink = Color(0xFF14181C)

private val DarkScheme = darkColorScheme(
    primary = Chalk,
    onPrimary = Slate,
    primaryContainer = Color(0xFF2B3238),
    onPrimaryContainer = Chalk,
    inversePrimary = Ink,
    secondary = Color(0xFFA2A9B1),
    onSecondary = Slate,
    secondaryContainer = Color(0xFF2B3238),
    onSecondaryContainer = Chalk,
    tertiary = Color(0xFF3DD68C),
    onTertiary = Color(0xFF002814),
    tertiaryContainer = Color(0xFF123824),
    onTertiaryContainer = Color(0xFFB7F5D3),
    background = Slate,
    onBackground = Chalk,
    surface = Slate,
    onSurface = Chalk,
    surfaceVariant = Color(0xFF252B31),
    onSurfaceVariant = Color(0xFFA2A9B1),
    surfaceTint = Chalk,
    inverseSurface = Chalk,
    inverseOnSurface = Slate,
    surfaceContainerLowest = Color(0xFF0B0D0F),
    surfaceContainerLow = Color(0xFF161A1E),
    surfaceContainer = Color(0xFF1B2025),
    surfaceContainerHigh = Color(0xFF232930),
    surfaceContainerHighest = Color(0xFF2C333A),
    surfaceBright = Color(0xFF2C333A),
    surfaceDim = Slate,
    outline = Color(0xFF4A535C),
    outlineVariant = Color(0xFF2C333A),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0A0A),
    errorContainer = Color(0xFF4A1616),
    onErrorContainer = Color(0xFFFFDADA),
    scrim = Color.Black,
)

private val LightScheme = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E5E8),
    onPrimaryContainer = Ink,
    inversePrimary = Chalk,
    secondary = Color(0xFF59616A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1E5E8),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF0B8048),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCDEFDC),
    onTertiaryContainer = Color(0xFF00210F),
    background = Color(0xFFF1F3F4),
    onBackground = Ink,
    surface = Color(0xFFF1F3F4),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE6E9EC),
    onSurfaceVariant = Color(0xFF59616A),
    surfaceTint = Ink,
    inverseSurface = Ink,
    inverseOnSurface = Chalk,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F8F9),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEBEEF0),
    surfaceContainerHighest = Color(0xFFE1E5E8),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDCE0E4),
    outline = Color(0xFF959EA6),
    outlineVariant = Color(0xFFDCE0E4),
    error = Color(0xFFC93535),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADA),
    onErrorContainer = Color(0xFF410002),
    scrim = Color.Black,
)

// Roboto for reading, Roboto Condensed Bold for numbers and headings.
private val AppTypography: Typography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = NumeralFamily, fontWeight = FontWeight.Bold),
        displayMedium = t.displayMedium.copy(fontFamily = NumeralFamily, fontWeight = FontWeight.Bold),
        displaySmall = t.displaySmall.copy(fontFamily = NumeralFamily, fontWeight = FontWeight.Bold),
        headlineLarge = t.headlineLarge.copy(fontFamily = NumeralFamily, fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.copy(fontFamily = NumeralFamily, fontWeight = FontWeight.Bold),
        headlineSmall = t.headlineSmall.copy(fontFamily = NumeralFamily, fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontFamily = NumeralFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
        bodySmall = t.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.sp),
        labelMedium = t.labelMedium.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    )
}

// Small things are slightly round, big surfaces rounder, sheets roundest.
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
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
