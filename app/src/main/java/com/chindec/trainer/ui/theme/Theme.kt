package com.chindec.trainer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chindec.trainer.domain.Hand
import com.chindec.trainer.domain.Look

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

/**
 * The neutral surfaces of one look: everything but the colors that mean something (hands, zones),
 * which stay the same in every look.
 */
@Immutable
data class Surfaces(
    val bg: Color,
    val lowest: Color,
    val low: Color,
    val container: Color,
    val high: Color,
    val highest: Color,
    val variant: Color,
    val onVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    /** Text and actions: chalk on the dark surfaces, ink on the light ones. */
    val ink: Color,
    val primaryContainer: Color,
    val bright: Color,
    val dim: Color,
)

private class LookPalette(val dark: Surfaces, val light: Surfaces)

private fun dark(
    bg: Long, lowest: Long, low: Long, container: Long, high: Long, highest: Long,
    variant: Long, onVariant: Long, outline: Long, ink: Long, primaryContainer: Long,
) = Surfaces(
    bg = Color(bg), lowest = Color(lowest), low = Color(low), container = Color(container),
    high = Color(high), highest = Color(highest), variant = Color(variant), onVariant = Color(onVariant),
    outline = Color(outline), outlineVariant = Color(highest), ink = Color(ink),
    primaryContainer = Color(primaryContainer), bright = Color(highest), dim = Color(bg),
)

private fun light(
    bg: Long, lowest: Long, low: Long, container: Long, high: Long, highest: Long,
    variant: Long, onVariant: Long, outline: Long, outlineVariant: Long, ink: Long,
) = Surfaces(
    bg = Color(bg), lowest = Color(lowest), low = Color(low), container = Color(container),
    high = Color(high), highest = Color(highest), variant = Color(variant), onVariant = Color(onVariant),
    outline = Color(outline), outlineVariant = Color(outlineVariant), ink = Color(ink),
    primaryContainer = Color(highest), bright = Color(lowest), dim = Color(outlineVariant),
)

// Each look is a climbing rock: slate is the original blue-grey; the others are earned (see Look).
private val SlatePalette = LookPalette(
    dark(0xFF111417, 0xFF0B0D0F, 0xFF161A1E, 0xFF1B2025, 0xFF232930, 0xFF2C333A, 0xFF252B31, 0xFFA2A9B1, 0xFF4A535C, 0xFFEEEDE8, 0xFF2B3238),
    light(0xFFF1F3F4, 0xFFFFFFFF, 0xFFF7F8F9, 0xFFFFFFFF, 0xFFEBEEF0, 0xFFE1E5E8, 0xFFE6E9EC, 0xFF59616A, 0xFF959EA6, 0xFFDCE0E4, 0xFF14181C),
)
private val GranitePalette = LookPalette(
    dark(0xFF141312, 0xFF0D0C0C, 0xFF1A1817, 0xFF201E1C, 0xFF292624, 0xFF33302D, 0xFF2B2826, 0xFFADA6A1, 0xFF57504B, 0xFFEFEBE7, 0xFF322E2B),
    light(0xFFF3F1EF, 0xFFFFFFFF, 0xFFF8F7F6, 0xFFFFFFFF, 0xFFECE8E5, 0xFFE3DEDA, 0xFFE8E4E1, 0xFF645C57, 0xFFA0968F, 0xFFE0DAD5, 0xFF1A1715),
)
private val SandstonePalette = LookPalette(
    dark(0xFF17110D, 0xFF0F0B08, 0xFF1D1611, 0xFF241B15, 0xFF2D221B, 0xFF382B22, 0xFF2F241D, 0xFFBBA796, 0xFF5F4D3F, 0xFFF3E9DD, 0xFF3A2D24),
    light(0xFFF6EEE4, 0xFFFFFCF8, 0xFFFAF4EC, 0xFFFFFAF3, 0xFFF0E5D7, 0xFFE7D8C6, 0xFFEDE2D4, 0xFF6C5946, 0xFFAA937B, 0xFFE5D6C3, 0xFF1F160F),
)
private val LimestonePalette = LookPalette(
    dark(0xFF111514, 0xFF0A0D0C, 0xFF161B19, 0xFF1B211F, 0xFF232A27, 0xFF2C3430, 0xFF252C29, 0xFFA1ADA7, 0xFF4A5650, 0xFFECF0ED, 0xFF2A3330),
    light(0xFFEEF2EF, 0xFFFFFFFF, 0xFFF5F8F6, 0xFFFFFFFF, 0xFFE6ECE8, 0xFFDCE3DE, 0xFFE3E9E5, 0xFF56625B, 0xFF919E96, 0xFFD7DFDA, 0xFF131916),
)
private val ConglomeratePalette = LookPalette(
    dark(0xFF13110E, 0xFF0C0B09, 0xFF191613, 0xFF1F1B17, 0xFF28231E, 0xFF322C26, 0xFF2A251F, 0xFFACA295, 0xFF564C40, 0xFFEDE7DF, 0xFF342E27),
    light(0xFFEFEBE5, 0xFFFCFAF7, 0xFFF5F2EE, 0xFFFBF9F6, 0xFFE7E1D9, 0xFFDDD5CA, 0xFFE3DDD4, 0xFF5F554A, 0xFF9C9184, 0xFFDAD2C7, 0xFF1A1511),
)
private val BasaltPalette = LookPalette(
    dark(0xFF0B0E12, 0xFF06080B, 0xFF10141A, 0xFF151A21, 0xFF1C222B, 0xFF252C36, 0xFF1E252E, 0xFF9BA6B4, 0xFF434E5C, 0xFFE8EDF3, 0xFF232B35),
    light(0xFFECEFF3, 0xFFFFFFFF, 0xFFF4F6F9, 0xFFFFFFFF, 0xFFE3E8EE, 0xFFD8DFE7, 0xFFE0E5EB, 0xFF505C6A, 0xFF8B97A5, 0xFFD4DBE4, 0xFF0F141A),
)
private val QuartzitePalette = LookPalette(
    dark(0xFF151113, 0xFF0E0B0D, 0xFF1B1619, 0xFF221C1F, 0xFF2B2428, 0xFF352D32, 0xFF2D262A, 0xFFB3A5AD, 0xFF5B4E56, 0xFFF3ECF0, 0xFF382F35),
    light(0xFFF6F0F2, 0xFFFFFFFF, 0xFFFAF6F7, 0xFFFFFFFF, 0xFFEFE7EA, 0xFFE6DCE0, 0xFFECE4E7, 0xFF695A62, 0xFFA4939C, 0xFFE3D8DD, 0xFF1C1418),
)

private fun palette(look: Look): LookPalette = when (look) {
    Look.SLATE -> SlatePalette
    Look.GRANITE -> GranitePalette
    Look.SANDSTONE -> SandstonePalette
    Look.LIMESTONE -> LimestonePalette
    Look.CONGLOMERATE -> ConglomeratePalette
    Look.BASALT -> BasaltPalette
    Look.QUARTZITE -> QuartzitePalette
}

/** The surfaces of [look] (for swatches). */
fun surfacesOf(look: Look, dark: Boolean): Surfaces = palette(look).let { if (dark) it.dark else it.light }

private fun colorScheme(s: Surfaces, other: Surfaces, dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = s.ink,
        onPrimary = s.bg,
        primaryContainer = s.primaryContainer,
        onPrimaryContainer = s.ink,
        inversePrimary = other.ink,
        secondary = s.onVariant,
        onSecondary = s.bg,
        secondaryContainer = s.primaryContainer,
        onSecondaryContainer = s.ink,
        tertiary = Color(0xFF3DD68C),
        onTertiary = Color(0xFF002814),
        tertiaryContainer = Color(0xFF123824),
        onTertiaryContainer = Color(0xFFB7F5D3),
        background = s.bg,
        onBackground = s.ink,
        surface = s.bg,
        onSurface = s.ink,
        surfaceVariant = s.variant,
        onSurfaceVariant = s.onVariant,
        surfaceTint = s.ink,
        inverseSurface = s.ink,
        inverseOnSurface = s.bg,
        surfaceContainerLowest = s.lowest,
        surfaceContainerLow = s.low,
        surfaceContainer = s.container,
        surfaceContainerHigh = s.high,
        surfaceContainerHighest = s.highest,
        surfaceBright = s.bright,
        surfaceDim = s.dim,
        outline = s.outline,
        outlineVariant = s.outlineVariant,
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF2A0A0A),
        errorContainer = Color(0xFF4A1616),
        onErrorContainer = Color(0xFFFFDADA),
        scrim = Color.Black,
    )
} else {
    lightColorScheme(
        primary = s.ink,
        onPrimary = Color.White,
        primaryContainer = s.primaryContainer,
        onPrimaryContainer = s.ink,
        inversePrimary = other.ink,
        secondary = s.onVariant,
        onSecondary = Color.White,
        secondaryContainer = s.primaryContainer,
        onSecondaryContainer = s.ink,
        tertiary = Color(0xFF0B8048),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFCDEFDC),
        onTertiaryContainer = Color(0xFF00210F),
        background = s.bg,
        onBackground = s.ink,
        surface = s.bg,
        onSurface = s.ink,
        surfaceVariant = s.variant,
        onSurfaceVariant = s.onVariant,
        surfaceTint = s.ink,
        inverseSurface = s.ink,
        inverseOnSurface = other.ink,
        surfaceContainerLowest = s.lowest,
        surfaceContainerLow = s.low,
        surfaceContainer = s.container,
        surfaceContainerHigh = s.high,
        surfaceContainerHighest = s.highest,
        surfaceBright = s.bright,
        surfaceDim = s.dim,
        outline = s.outline,
        outlineVariant = s.outlineVariant,
        error = Color(0xFFC93535),
        onError = Color.White,
        errorContainer = Color(0xFFFFDADA),
        onErrorContainer = Color(0xFF410002),
        scrim = Color.Black,
    )
}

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
fun ChindecTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    look: Look = Look.SLATE,
    content: @Composable () -> Unit,
) {
    val p = palette(look)
    val surfaces = if (darkTheme) p.dark else p.light
    val other = if (darkTheme) p.light else p.dark
    val colors = remember(look, darkTheme) {
        (if (darkTheme) DarkChindecColors else LightChindecColors).copy(brand = surfaces.ink, rest = surfaces.onVariant)
    }
    val scheme = remember(look, darkTheme) { colorScheme(surfaces, other, darkTheme) }
    CompositionLocalProvider(LocalChindecColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
