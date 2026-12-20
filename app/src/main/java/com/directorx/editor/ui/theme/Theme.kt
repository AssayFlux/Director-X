package com.directorx.editor.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.directorx.editor.engine.AppearanceMode
import com.directorx.editor.engine.UiCustomization
import com.directorx.editor.engine.UiFontFamily
import com.directorx.editor.engine.UiFontWeight
import com.directorx.editor.engine.UiMotion
import com.directorx.editor.engine.UiShadow

// Director X vintage darkroom palette. Names are kept stable to avoid breaking
// existing editor modules; values now follow the warm-cream brand system.
object Mocha {
    val Midnight = Color(0xFFF5F0E6)       // Canvas: aged paper
    val Crust = Color(0xFFEAE3D2)          // Surface: warm beige
    val Mantle = Color(0xFFF0E9DB)
    val Base = Color(0xFFF5F0E6)
    val Panel = Color(0xFFEAE3D2)
    val PanelRaised = Color(0xFFE2D8C5)
    val PanelHighest = Color(0xFFD9CDB7)
    val CardStroke = Color(0xFFD3C8B7)
    val CardStrokeStrong = Color(0xFFC9BEAC)
    val Glow = Color(0x33C29B38)
    val GlowSoft = Color(0x225A6B57)
    val GlowWarm = Color(0x22C29B38)
    val Surface0 = Color(0xFFEAE3D2)
    val Surface1 = Color(0xFFE2D8C5)
    val Surface2 = Color(0xFFD9CDB7)
    val Overlay0 = Color(0xFFB9AF9F)
    val Overlay1 = Color(0xFF8C8275)
    val Overlay2 = Color(0xFF71675B)
    val Subtext0 = Color(0xFF655B50)
    val Subtext1 = Color(0xFF5B5147)
    val Text = Color(0xFF2C2621)
    // Muted editorial accents. Brand CTA and success are exact requested values.
    val Lavender = Color(0xFF9A8A9C)
    val Blue = Color(0xFF7B9295)
    val Sapphire = Color(0xFF66868A)
    val Sky = Color(0xFFC29B38)             // Vintage amber
    val Teal = Color(0xFF5A6B57)             // Dark sage
    val Green = Color(0xFF5A6B57)
    val Yellow = Color(0xFFC29B38)
    val Peach = Color(0xFFA98432)
    val Maroon = Color(0xFF8A5B4D)
    val Red = Color(0xFFA7473A)
    val Mauve = Color(0xFF96775C)
    val Pink = Color(0xFFA77C75)
    val Flamingo = Color(0xFFA77C75)
    val Rosewater = Color(0xFFD8C9B5)
}

/**
 * Stable media/category accents. Feature surfaces may use these to preserve
 * identity, but structural chrome and readable content must use
 * [LocalDirectorXColors] so the high-contrast cream scheme can strengthen them.
 */
/**
 * Theme-reactive accent roles for feature surfaces.
 *
 * These are composable on purpose: a feature's icon, badge, graph, and panel
 * accent must follow the selected appearance instead of retaining the default
 * Mocha swatches after the rest of the UI changes theme.
 */
object DirectorXAccents {
    val Neutral: Color
        @Composable get() = LocalDirectorXColors.current.subtext
    val Lavender: Color
        @Composable get() = blendAccent(LocalDirectorXColors.current.accentTertiary, LocalDirectorXColors.current.accentSecondary, 0.22f)
    val Blue: Color
        @Composable get() = LocalDirectorXColors.current.accentSecondary
    val Sapphire: Color
        @Composable get() = blendAccent(LocalDirectorXColors.current.accentSecondary, LocalDirectorXColors.current.accent, 0.18f)
    val Sky: Color
        @Composable get() = LocalDirectorXColors.current.accent
    val Teal: Color
        @Composable get() = blendAccent(LocalDirectorXColors.current.accentSecondary, LocalDirectorXColors.current.accentTertiary, 0.38f)
    val Green: Color
        @Composable get() = LocalDirectorXColors.current.success
    val Yellow: Color
        @Composable get() = LocalDirectorXColors.current.warning
    val Peach: Color
        @Composable get() = blendAccent(LocalDirectorXColors.current.accent, LocalDirectorXColors.current.accentTertiary, 0.32f)
    val Maroon: Color
        @Composable get() = blendAccent(LocalDirectorXColors.current.accentTertiary, LocalDirectorXColors.current.accent, 0.24f)
    val Red: Color
        @Composable get() = LocalDirectorXColors.current.danger
    val Mauve: Color
        @Composable get() = LocalDirectorXColors.current.accentTertiary
    val Pink: Color
        @Composable get() = blendAccent(LocalDirectorXColors.current.accentTertiary, LocalDirectorXColors.current.accentSecondary, 0.28f)
    val Flamingo: Color
        @Composable get() = blendAccent(LocalDirectorXColors.current.accentTertiary, LocalDirectorXColors.current.accent, 0.36f)
    val Rosewater: Color
        @Composable get() = LocalDirectorXColors.current.accentTertiary
}

enum class DirectorXAccentRole {
    NEUTRAL, LAVENDER, BLUE, SAPPHIRE, SKY, TEAL, GREEN, YELLOW,
    PEACH, MAROON, RED, MAUVE, PINK, FLAMINGO, ROSEWATER
}

@Composable
fun DirectorXAccentRole.resolveColor(): Color = when (this) {
    DirectorXAccentRole.NEUTRAL -> DirectorXAccents.Neutral
    DirectorXAccentRole.LAVENDER -> DirectorXAccents.Lavender
    DirectorXAccentRole.BLUE -> DirectorXAccents.Blue
    DirectorXAccentRole.SAPPHIRE -> DirectorXAccents.Sapphire
    DirectorXAccentRole.SKY -> DirectorXAccents.Sky
    DirectorXAccentRole.TEAL -> DirectorXAccents.Teal
    DirectorXAccentRole.GREEN -> DirectorXAccents.Green
    DirectorXAccentRole.YELLOW -> DirectorXAccents.Yellow
    DirectorXAccentRole.PEACH -> DirectorXAccents.Peach
    DirectorXAccentRole.MAROON -> DirectorXAccents.Maroon
    DirectorXAccentRole.RED -> DirectorXAccents.Red
    DirectorXAccentRole.MAUVE -> DirectorXAccents.Mauve
    DirectorXAccentRole.PINK -> DirectorXAccents.Pink
    DirectorXAccentRole.FLAMINGO -> DirectorXAccents.Flamingo
    DirectorXAccentRole.ROSEWATER -> DirectorXAccents.Rosewater
}

private fun blendAccent(first: Color, second: Color, fraction: Float): Color {
    val amount = fraction.coerceIn(0f, 1f)
    return Color(
        red = first.red + (second.red - first.red) * amount,
        green = first.green + (second.green - first.green) * amount,
        blue = first.blue + (second.blue - first.blue) * amount,
        alpha = first.alpha + (second.alpha - first.alpha) * amount,
    )
}


private val DirectorXDarkColorScheme = lightColorScheme(
    primary = Mocha.Sky,
    onPrimary = Mocha.Text,
    primaryContainer = Color(0xFFE7D6A4),
    onPrimaryContainer = Mocha.Text,
    secondary = Mocha.Teal,
    onSecondary = Color(0xFFF5F0E6),
    secondaryContainer = Color(0xFFD5DDCD),
    onSecondaryContainer = Mocha.Text,
    tertiary = Color(0xFF9B8E7B),
    onTertiary = Mocha.Text,
    tertiaryContainer = Color(0xFFE5D8C6),
    onTertiaryContainer = Mocha.Text,
    error = Mocha.Red,
    onError = Color(0xFFFFF9F2),
    errorContainer = Color(0xFFF1D6CF),
    onErrorContainer = Color(0xFF64271F),
    background = Mocha.Midnight,
    onBackground = Mocha.Text,
    surface = Mocha.Base,
    onSurface = Mocha.Text,
    surfaceVariant = Mocha.Panel,
    onSurfaceVariant = Mocha.Subtext1,
    outline = Mocha.Overlay1,
    outlineVariant = Mocha.CardStroke,
    inverseSurface = Mocha.Text,
    inverseOnSurface = Mocha.Midnight,
    inversePrimary = Color(0xFFE7C76B),
    surfaceDim = Color(0xFFE4DCCB),
    surfaceBright = Color(0xFFFFFCF5),
    surfaceContainerLowest = Color(0xFFFFFCF5),
    surfaceContainerLow = Mocha.Mantle,
    surfaceContainer = Mocha.Panel,
    surfaceContainerHigh = Mocha.PanelRaised,
    surfaceContainerHighest = Mocha.PanelHighest
)

private val DirectorXHighContrastColorScheme = lightColorScheme(
    primary = Color(0xFFA77C14),
    onPrimary = Color(0xFF1D1915),
    primaryContainer = Color(0xFFE7D6A4),
    onPrimaryContainer = Color(0xFF1D1915),
    secondary = Color(0xFF5A6B57),
    onSecondary = Color(0xFFFFFCF5),
    secondaryContainer = Color(0xFFD5DDCD),
    onSecondaryContainer = Color(0xFF1D1915),
    tertiary = Color(0xFF8C5A3C),
    onTertiary = Color(0xFFFFFCF5),
    tertiaryContainer = Color(0xFFE5D8C6),
    onTertiaryContainer = Color(0xFF1D1915),
    error = Color(0xFF8F2E24),
    onError = Color(0xFFFFFCF5),
    errorContainer = Color(0xFFF1D6CF),
    onErrorContainer = Color(0xFF64271F),
    background = Color(0xFFF5F0E6),
    onBackground = Color(0xFF1D1915),
    surface = Color(0xFFF5F0E6),
    onSurface = Color(0xFF1D1915),
    surfaceVariant = Color(0xFFEAE3D2),
    onSurfaceVariant = Color(0xFF302922),
    outline = Color(0xFF554D45),
    outlineVariant = Color(0xFF665D52),
    inverseSurface = Color(0xFF1D1915),
    inverseOnSurface = Color(0xFFF5F0E6),
    inversePrimary = Color(0xFFE7C76B),
    surfaceDim = Color(0xFFE4DCCB),
    surfaceBright = Color(0xFFFFFCF5),
    surfaceContainerLowest = Color(0xFFFFFCF5),
    surfaceContainerLow = Color(0xFFF5F0E6),
    surfaceContainer = Color(0xFFEAE3D2),
    surfaceContainerHigh = Color(0xFFE2D8C5),
    surfaceContainerHighest = Color(0xFFD9CDB7)
)

data class DirectorXSemanticColors(
    val mode: AppearanceMode,
    val highContrast: Boolean,
    val background: Color,
    val backgroundMid: Color,
    val panel: Color,
    val panelRaised: Color,
    val panelHighest: Color,
    val cardStroke: Color,
    val cardStrokeStrong: Color,
    val text: Color,
    val subtext: Color,
    val subtextStrong: Color,
    val disabledText: Color,
    val accent: Color,
    val accentSecondary: Color,
    val accentTertiary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val focusRing: Color,
    val canvas: Color,
    val selectedSurface: Color,
    val disabledSurface: Color,
    val surfaceBase: Color,
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val overlay: Color,
    val overlayStrong: Color,
    val onAccent: Color,
)

data class DirectorXAccentControlColors(
    val container: Color,
    val content: Color,
    val accent: Color,
)

val LocalDirectorXColors = staticCompositionLocalOf {
    DirectorXThemeDefaults.colorsFor(AppearanceMode.DARK)
}


/**
 * Ten base palettes plus light/dark high-contrast appearances. Semantic roles are centralized
 * so every Compose screen using LocalDirectorXColors / MaterialTheme follows the selection.
 */
private data class DirectorXPalette(
    val canvas: Color, val panel: Color, val raised: Color, val highest: Color,
    val text: Color, val subtext: Color, val accent: Color, val secondary: Color,
    val tertiary: Color, val dark: Boolean = false
)

object DirectorXThemeDefaults {
    val availableThemes: List<AppearanceMode> = listOf(
        AppearanceMode.PRIMARY_BRAND, AppearanceMode.MIDNIGHT_CINEMA,
        AppearanceMode.FOREST_ATELIER, AppearanceMode.BURGUNDY_EDITORIAL,
        AppearanceMode.OCEAN_STUDIO, AppearanceMode.GRAPHITE_LUXE,
        AppearanceMode.SANDSTONE, AppearanceMode.LAVENDER_FILM,
        AppearanceMode.COPPER_STUDIO, AppearanceMode.ARCTIC_MINIMAL,
        AppearanceMode.HIGH_CONTRAST, AppearanceMode.HIGH_CONTRAST_DARK,
    )

    private fun palette(mode: AppearanceMode): DirectorXPalette = when (mode) {
        AppearanceMode.MIDNIGHT_CINEMA -> DirectorXPalette(Color(0xFF11151D),Color(0xFF1C2330),Color(0xFF283344),Color(0xFF344257),Color(0xFFF1F3F7),Color(0xFFB5C0D0),Color(0xFFD5A84B),Color(0xFF79A7B8),Color(0xFFB18BC4),true)
        AppearanceMode.FOREST_ATELIER -> DirectorXPalette(Color(0xFFF0F3EA),Color(0xFFE1E9D9),Color(0xFFD0DDC8),Color(0xFFBECEB4),Color(0xFF243126),Color(0xFF526653),Color(0xFF52734F),Color(0xFF9A7847),Color(0xFF668B83))
        AppearanceMode.BURGUNDY_EDITORIAL -> DirectorXPalette(Color(0xFFF7EFED),Color(0xFFEEDFDA),Color(0xFFE2CBC6),Color(0xFFD6B7B1),Color(0xFF352321),Color(0xFF70534E),Color(0xFF873F4C),Color(0xFFB18A62),Color(0xFF6D596C))
        AppearanceMode.OCEAN_STUDIO -> DirectorXPalette(Color(0xFFEDF4F5),Color(0xFFDCEAEC),Color(0xFFC8DDE1),Color(0xFFB4D0D6),Color(0xFF1D3036),Color(0xFF4D6870),Color(0xFF286D7A),Color(0xFF4F8E91),Color(0xFFB28A55))
        AppearanceMode.GRAPHITE_LUXE -> DirectorXPalette(Color(0xFF17191C),Color(0xFF22262B),Color(0xFF2D333A),Color(0xFF3A424B),Color(0xFFF2F2EF),Color(0xFFBEC3C7),Color(0xFFC6A15B),Color(0xFF8C9BA7),Color(0xFF9A8C7C),true)
        AppearanceMode.SANDSTONE -> DirectorXPalette(Color(0xFFF4EBDD),Color(0xFFE9DCC8),Color(0xFFDDCBB1),Color(0xFFD0B995),Color(0xFF332B22),Color(0xFF6D5D4B),Color(0xFF9A6B35),Color(0xFF6E7660),Color(0xFF9B7665))
        AppearanceMode.LAVENDER_FILM -> DirectorXPalette(Color(0xFFF2EFF7),Color(0xFFE5DFEF),Color(0xFFD8CFE6),Color(0xFFCABFDB),Color(0xFF30283B),Color(0xFF665A76),Color(0xFF75618F),Color(0xFF9B7185),Color(0xFF647D91))
        AppearanceMode.COPPER_STUDIO -> DirectorXPalette(Color(0xFFF5EEE8),Color(0xFFE9DCD0),Color(0xFFDDC9B8),Color(0xFFD0B6A0),Color(0xFF332720),Color(0xFF70594B),Color(0xFF9A5838),Color(0xFFB17A48),Color(0xFF65766B))
        AppearanceMode.ARCTIC_MINIMAL -> DirectorXPalette(Color(0xFFF1F5F8),Color(0xFFE2EAF0),Color(0xFFD2DEE7),Color(0xFFC1D1DE),Color(0xFF202D38),Color(0xFF536675),Color(0xFF426F91),Color(0xFF5E8F9B),Color(0xFF8A789D))
        else -> DirectorXPalette(Color(0xFFF5F0E6),Color(0xFFEAE3D2),Color(0xFFE2D8C5),Color(0xFFD9CDB7),Color(0xFF2C2621),Color(0xFF655B50),Color(0xFFC29B38),Color(0xFF5A6B57),Color(0xFF805C40))
    }

    /** Legacy DARK resolves to the primary brand; high-contrast variants retain light/dark palettes. */
    fun resolveMode(mode: AppearanceMode): AppearanceMode = when (mode) {
        AppearanceMode.DARK, AppearanceMode.HIGH_CONTRAST -> AppearanceMode.PRIMARY_BRAND
        AppearanceMode.HIGH_CONTRAST_DARK -> AppearanceMode.MIDNIGHT_CINEMA
        else -> mode
    }

    private fun readableOnColor(background: Color, preferred: Color): Color {
        if (contrastRatio(preferred, background) >= 4.5) return preferred
        return if (contrastRatio(Color.Black, background) >= contrastRatio(Color.White, background)) {
            Color.Black
        } else {
            Color.White
        }
    }

    /**
     * Shared selected-state colors for compact chrome. The selected surface is
     * independent of the accent hue, while the accent remains available for borders
     * and other non-text identity cues. This keeps small labels readable in every
     * appearance, including high-contrast compatibility modes.
     */
    fun accentControlColors(
        colors: DirectorXSemanticColors,
        accent: Color,
    ): DirectorXAccentControlColors = DirectorXAccentControlColors(
        container = colors.selectedSurface,
        content = colors.text,
        accent = accent,
    )

    private fun accessibleAccent(
        preferred: Color,
        palette: DirectorXPalette,
        highContrast: Boolean,
    ): Color {
        val surfaces = listOf(palette.canvas, palette.panel, palette.raised, palette.highest)
        val target = if (palette.dark) Color.White else Color.Black
        val minimumContrast = if (highContrast) 7.0 else 4.5
        fun passes(candidate: Color): Boolean =
            surfaces.all { contrastRatio(candidate, it) >= minimumContrast }

        if (passes(preferred)) return preferred
        var low = 0f
        var high = 1f
        repeat(24) {
            val midpoint = (low + high) / 2f
            if (passes(blendAccent(preferred, target, midpoint))) high = midpoint else low = midpoint
        }
        return blendAccent(preferred, target, high)
    }

    private fun accessiblePalette(mode: AppearanceMode): DirectorXPalette {
        val base = palette(resolveMode(mode))
        val highContrast = mode == AppearanceMode.HIGH_CONTRAST ||
            mode == AppearanceMode.HIGH_CONTRAST_DARK
        return base.copy(
            accent = accessibleAccent(base.accent, base, highContrast),
            secondary = accessibleAccent(base.secondary, base, highContrast),
            tertiary = accessibleAccent(base.tertiary, base, highContrast),
        )
    }

    fun colorSchemeFor(resolvedMode: AppearanceMode): androidx.compose.material3.ColorScheme {
        val p = accessiblePalette(resolvedMode)
        val onPrimary = readableOnColor(p.accent, p.text)
        val onSecondary = readableOnColor(p.secondary, p.text)
        val onTertiary = readableOnColor(p.tertiary, p.text)
        val error = if (p.dark) Color(0xFFFF8A80) else Color(0xFFB3261E)
        val onError = readableOnColor(error, p.text)
        return if (p.dark) androidx.compose.material3.darkColorScheme(
            primary = p.accent, onPrimary = onPrimary,
            secondary = p.secondary, onSecondary = onSecondary,
            tertiary = p.tertiary, onTertiary = onTertiary,
            background = p.canvas, onBackground = p.text, surface = p.panel, onSurface = p.text,
            surfaceVariant = p.raised, onSurfaceVariant = p.subtext, outline = p.subtext, outlineVariant = p.highest,
            error = error, onError = onError,
            surfaceContainerLowest = p.canvas, surfaceContainerLow = p.panel, surfaceContainer = p.panel,
            surfaceContainerHigh = p.raised, surfaceContainerHighest = p.highest
        ) else lightColorScheme(
            primary = p.accent, onPrimary = onPrimary, primaryContainer = p.highest, onPrimaryContainer = p.text,
            secondary = p.secondary, onSecondary = onSecondary, secondaryContainer = p.raised, onSecondaryContainer = p.text,
            tertiary = p.tertiary, onTertiary = onTertiary, tertiaryContainer = p.highest, onTertiaryContainer = p.text,
            error = error, onError = onError, background = p.canvas, onBackground = p.text,
            surface = p.canvas, onSurface = p.text, surfaceVariant = p.panel, onSurfaceVariant = p.subtext,
            outline = p.subtext, outlineVariant = p.highest, inverseSurface = p.text, inverseOnSurface = p.canvas,
            surfaceContainerLowest = p.canvas, surfaceContainerLow = p.canvas, surfaceContainer = p.panel,
            surfaceContainerHigh = p.raised, surfaceContainerHighest = p.highest
        )
    }

    fun colorsFor(resolvedMode: AppearanceMode): DirectorXSemanticColors {
        val mode=resolveMode(resolvedMode); val p=accessiblePalette(resolvedMode)
        val hc=resolvedMode==AppearanceMode.HIGH_CONTRAST || resolvedMode==AppearanceMode.HIGH_CONTRAST_DARK
        val text = when {
            hc && p.dark -> Color(0xFFFFFFFF)
            hc -> Color(0xFF17130F)
            else -> p.text
        }
        val sub = when {
            hc && p.dark -> Color(0xFFE0E5EB)
            hc -> Color(0xFF302922)
            else -> p.subtext
        }
        val stroke = when {
            hc && p.dark -> Color(0xFFB8C2CE)
            hc -> Color(0xFF554D45)
            else -> p.highest
        }
        return DirectorXSemanticColors(
            mode=mode,highContrast=hc,background=p.canvas,backgroundMid=p.panel,panel=p.panel,
            panelRaised=p.raised,panelHighest=p.highest,cardStroke=stroke,cardStrokeStrong=if(hc) text else p.subtext,
            text=text,subtext=sub,subtextStrong=p.subtext,disabledText=if(hc && p.dark) Color(0xFFCAD3DE) else if(hc) Color(0xFF4B4238) else p.subtext,
            accent=p.accent,accentSecondary=p.secondary,accentTertiary=p.tertiary,
            success=accessibleAccent(blendAccent(Color(0xFF47734B), p.secondary, 0.24f), p, hc),
            warning=accessibleAccent(blendAccent(Color(0xFF946B12), p.accent, 0.22f), p, hc),
            danger=accessibleAccent(blendAccent(Color(0xFFB3261E), p.tertiary, 0.22f), p, hc),
            focusRing=if(hc) text else p.accent,canvas=p.canvas,
            selectedSurface=p.raised,disabledSurface=p.panel,surfaceBase=p.canvas,surfaceLow=p.panel,
            surface=p.panel,surfaceHigh=p.raised,overlay=stroke,overlayStrong=text,onAccent=readableOnColor(p.accent,text)
        )
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val fg=relativeLuminance(foreground); val bg=relativeLuminance(background)
        return (maxOf(fg,bg)+0.05)/(minOf(fg,bg)+0.05)
    }
    private fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double { val c=v.toDouble(); return if(c<=0.04045)c/12.92 else Math.pow((c+0.055)/1.055,2.4) }
        return 0.2126*channel(color.red)+0.7152*channel(color.green)+0.0722*channel(color.blue)
    }
}

private val DirectorXFontFamily = FontFamily.SansSerif
private val DirectorXDisplayFontFamily = FontFamily.Serif

private val DirectorXTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DirectorXDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    displayMedium = TextStyle(
        fontFamily = DirectorXDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = DirectorXDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DirectorXDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 24.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DirectorXDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 22.sp
    ),
    titleMedium = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = DirectorXFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.2.sp
    )
)

private val DirectorXShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.xs),
    small = RoundedCornerShape(Radius.sm),
    medium = RoundedCornerShape(Radius.md),
    large = RoundedCornerShape(Radius.xl),
    extraLarge = RoundedCornerShape(Radius.xxl),
)

val LocalUiCustomization = staticCompositionLocalOf { UiCustomization() }

/** Shared motion policy for app chrome. This never changes media/export timing. */
internal fun resolveCustomizationMotionDuration(baseMillis: Int, value: UiCustomization): Int {
    if (value.motion == UiMotion.NONE || value.motionIntensityPercent == 0) return 0
    val reducedBase = if (value.motion == UiMotion.REDUCED) minOf(baseMillis, 100) else baseMillis
    return (reducedBase * value.transitionDurationScalePercent / 100f *
        value.motionIntensityPercent / 100f).toInt().coerceAtLeast(1)
}

@Composable
fun customizationMotionDuration(baseMillis: Int): Int =
    resolveCustomizationMotionDuration(baseMillis, LocalUiCustomization.current)

internal fun resolveCustomizationShadowElevation(shadow: UiShadow): androidx.compose.ui.unit.Dp = when (shadow) {
    UiShadow.OFF -> 0.dp
    UiShadow.SUBTLE -> 1.dp
    UiShadow.STANDARD -> 2.dp
    UiShadow.STRONG -> 4.dp
}

@Composable
fun customizationShadowElevation(): androidx.compose.ui.unit.Dp = resolveCustomizationShadowElevation(LocalUiCustomization.current.shadow)

/** Resolve optional user colors without changing the selected named palette. */
internal fun resolveReadableCustomizationText(
    background: Color,
    preferred: Color,
    backgroundBase: Color = Color.White,
    minimumContrast: Double = 4.5,
): Color {
    val opaqueBackground = background.compositeOver(backgroundBase)
    val opaquePreferred = preferred.compositeOver(opaqueBackground)
    if (DirectorXThemeDefaults.contrastRatio(opaquePreferred, opaqueBackground) >= minimumContrast) {
        return opaquePreferred
    }
    val blackContrast = DirectorXThemeDefaults.contrastRatio(Color.Black, opaqueBackground)
    val whiteContrast = DirectorXThemeDefaults.contrastRatio(Color.White, opaqueBackground)
    return if (blackContrast >= whiteContrast) Color.Black else Color.White
}

internal fun customizationColor(value: String?): Color? {
    val hex = value ?: return null
    val digits = hex.removePrefix("#")
    return runCatching {
        when (digits.length) {
            6 -> Color(0xFF000000.toInt() or digits.toLong(16).toInt())
            8 -> Color(digits.toLong(16).toInt())
            else -> null
        }
    }.getOrNull()
}

internal fun roundedUiFontFamily(): FontFamily {
    val typeface = runCatching {
        android.graphics.Typeface.create(
            "sans-serif-rounded",
            android.graphics.Typeface.NORMAL,
        )
    }.getOrNull()
    // Android devices provide this system family. Robolectric's framework stub
    // can return null, so keep a distinct Compose fallback for JVM verification.
    return typeface?.let { FontFamily(it) } ?: FontFamily.Cursive
}

internal fun customizedTypography(value: UiCustomization): Typography {
    val family = when (value.fontFamily) {
        UiFontFamily.SYSTEM_SANS, UiFontFamily.SANS_SERIF -> FontFamily.SansSerif
        UiFontFamily.SERIF -> FontFamily.Serif
        UiFontFamily.MONOSPACE -> FontFamily.Monospace
        UiFontFamily.ROUNDED -> roundedUiFontFamily()
        UiFontFamily.CURSIVE -> FontFamily.Cursive
    }
    val weight = when (value.fontWeight) {
        UiFontWeight.NORMAL -> FontWeight.Normal
        UiFontWeight.MEDIUM -> FontWeight.Medium
        UiFontWeight.SEMIBOLD -> FontWeight.SemiBold
        UiFontWeight.BOLD -> FontWeight.Bold
    }
    val overall = value.overallScalePercent / 100f
    val text = value.textScalePercent / 100f
    val heading = value.headingScalePercent / 100f
    val body = value.bodyScalePercent / 100f
    val label = value.labelScalePercent / 100f
    val line = value.lineHeightScalePercent / 100f
    val tracking = value.letterSpacingScalePercent / 100f
    fun androidx.compose.ui.text.TextStyle.scaled(scale: Float) = copy(
        fontFamily = family,
        fontWeight = weight,
        fontSize = if (fontSize == TextUnit.Unspecified) fontSize else fontSize * (overall * text * scale),
        lineHeight = if (lineHeight == TextUnit.Unspecified) lineHeight else lineHeight * line,
        letterSpacing = if (letterSpacing == TextUnit.Unspecified) letterSpacing else letterSpacing * tracking,
    )
    return DirectorXTypography.copy(
        displayLarge = DirectorXTypography.displayLarge.scaled(heading),
        displayMedium = DirectorXTypography.displayMedium.scaled(heading),
        headlineLarge = DirectorXTypography.headlineLarge.scaled(heading),
        headlineMedium = DirectorXTypography.headlineMedium.scaled(heading),
        titleLarge = DirectorXTypography.titleLarge.scaled(heading),
        titleMedium = DirectorXTypography.titleMedium.scaled(heading),
        titleSmall = DirectorXTypography.titleSmall.scaled(heading),
        bodyLarge = DirectorXTypography.bodyLarge.scaled(body),
        bodyMedium = DirectorXTypography.bodyMedium.scaled(body),
        bodySmall = DirectorXTypography.bodySmall.scaled(body),
        labelLarge = DirectorXTypography.labelLarge.scaled(label),
        labelMedium = DirectorXTypography.labelMedium.scaled(label),
        labelSmall = DirectorXTypography.labelSmall.scaled(label),
    )
}

internal fun customizationShapes(value: UiCustomization): Shapes = Shapes(
    extraSmall = RoundedCornerShape(value.chipRadiusDp.dp),
    small = RoundedCornerShape(value.fieldRadiusDp.dp),
    medium = RoundedCornerShape(value.buttonRadiusDp.dp),
    large = RoundedCornerShape(value.cardRadiusDp.dp),
    extraLarge = RoundedCornerShape(value.bottomSheetRadiusDp.dp),
)

@Composable
fun DirectorXTheme(
    appearanceMode: AppearanceMode = AppearanceMode.DARK,
    uiCustomization: UiCustomization = UiCustomization(),
    content: @Composable () -> Unit
) {
    val customization = uiCustomization.normalized()
    val resolvedMode = DirectorXThemeDefaults.resolveMode(appearanceMode)
    val baseColors = DirectorXThemeDefaults.colorsFor(appearanceMode)
    val accent = customizationColor(customization.accentColorHex) ?: baseColors.accent
    val secondary = customizationColor(customization.secondaryAccentColorHex) ?: baseColors.accentSecondary
    val background = customizationColor(customization.backgroundColorHex) ?: baseColors.background
    val surface = customizationColor(customization.surfaceColorHex) ?: baseColors.surface
    val card = customizationColor(customization.cardColorHex) ?: baseColors.panel
    val border = customizationColor(customization.borderColorHex) ?: baseColors.cardStroke
    val selected = customizationColor(customization.selectedColorHex) ?: baseColors.selectedSurface
    val readableText = resolveReadableCustomizationText(background, baseColors.text, baseColors.background)
    val readableSubtext = resolveReadableCustomizationText(background, baseColors.subtext, baseColors.background)
    val resolvedColors = baseColors.copy(
        background = background,
        canvas = background,
        backgroundMid = surface,
        panel = surface,
        surfaceBase = background,
        surfaceLow = surface,
        surface = surface,
        panelRaised = card,
        panelHighest = card,
        cardStroke = border,
        selectedSurface = selected,
        accent = accent,
        accentSecondary = secondary,
        text = readableText,
        subtext = readableSubtext,
        subtextStrong = readableSubtext,
        onAccent = resolveReadableCustomizationText(accent, baseColors.text, baseColors.accent),
    )
    val baseScheme = DirectorXThemeDefaults.colorSchemeFor(
        if (appearanceMode == AppearanceMode.HIGH_CONTRAST || appearanceMode == AppearanceMode.HIGH_CONTRAST_DARK) appearanceMode else resolvedMode
    )
    val resolvedScheme = baseScheme.copy(
        primary = accent,
        onPrimary = resolveReadableCustomizationText(accent, baseColors.text, baseColors.accent),
        secondary = secondary,
        onSecondary = resolveReadableCustomizationText(secondary, baseColors.text, baseColors.accentSecondary),
        background = background,
        onBackground = readableText,
        surface = surface,
        onSurface = resolveReadableCustomizationText(surface, baseColors.text, baseColors.surface),
        onSurfaceVariant = resolveReadableCustomizationText(card, baseScheme.onSurfaceVariant, baseColors.panel),
        onTertiary = resolveReadableCustomizationText(baseScheme.tertiary, baseScheme.onTertiary),
        surfaceVariant = card,
        outline = border,
        outlineVariant = border,
        primaryContainer = selected,
        onPrimaryContainer = resolveReadableCustomizationText(selected, baseColors.text, baseColors.selectedSurface),
        secondaryContainer = selected,
        onSecondaryContainer = resolveReadableCustomizationText(selected, baseColors.text, baseColors.selectedSurface),
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = card,
        surfaceContainerHighest = card,
    )
    val shapes = customizationShapes(customization)
    CompositionLocalProvider(
        LocalDirectorXColors provides resolvedColors,
        LocalUiCustomization provides customization,
    ) {
        MaterialTheme(
            colorScheme = resolvedScheme,
            typography = customizedTypography(customization),
            shapes = shapes,
            content = content
        )
    }
}
