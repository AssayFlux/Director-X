package com.directorx.editor.ui.theme

import com.directorx.editor.engine.AppearanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectorXAppearancePolicyTest {

    @Test
    fun appearanceMenuOffersTwelveDistinctThemes() {
        assertEquals(12, DirectorXThemeDefaults.availableThemes.size)
        assertEquals(12, DirectorXThemeDefaults.availableThemes.distinct().size)
        assertEquals(AppearanceMode.PRIMARY_BRAND, DirectorXThemeDefaults.availableThemes.first())
        val schemes = DirectorXThemeDefaults.availableThemes.map { mode ->
            DirectorXThemeDefaults.colorSchemeFor(mode).background to
                DirectorXThemeDefaults.colorSchemeFor(mode).primary
        }
        assertEquals(12, schemes.distinct().size)
    }

    @Test
    fun legacyAppearanceValuesResolveWithoutBreakingSavedPreferences() {
        assertEquals(AppearanceMode.PRIMARY_BRAND, DirectorXThemeDefaults.resolveMode(AppearanceMode.DARK))
        assertEquals(AppearanceMode.MIDNIGHT_CINEMA, DirectorXThemeDefaults.resolveMode(AppearanceMode.HIGH_CONTRAST_DARK))
        assertEquals(AppearanceMode.PRIMARY_BRAND, DirectorXThemeDefaults.resolveMode(AppearanceMode.HIGH_CONTRAST))
    }

    @Test
    fun highContrastSemanticTextMeetsWcagAa() {
        val colors = DirectorXThemeDefaults.colorsFor(AppearanceMode.HIGH_CONTRAST_DARK)

        listOf(
            colors.background,
            colors.backgroundMid,
            colors.panel,
            colors.panelRaised,
            colors.panelHighest,
            colors.surfaceBase,
            colors.surfaceLow,
            colors.surface,
            colors.surfaceHigh,
        ).forEach { surface ->
            assertTrue(DirectorXThemeDefaults.contrastRatio(colors.text, surface) >= 4.5)
            assertTrue(DirectorXThemeDefaults.contrastRatio(colors.subtext, surface) >= 4.5)
        }
        assertTrue(DirectorXThemeDefaults.contrastRatio(colors.disabledText, colors.disabledSurface) >= 4.5)
    }

    @Test
    fun semanticAccentRolesMeetWcagAcrossEveryAppearance() {
        val modes = DirectorXThemeDefaults.availableThemes +
            listOf(AppearanceMode.HIGH_CONTRAST, AppearanceMode.HIGH_CONTRAST_DARK)
        modes.forEach { mode ->
            val colors = DirectorXThemeDefaults.colorsFor(mode)
            val surfaces = listOf(
                colors.background,
                colors.backgroundMid,
                colors.panel,
                colors.panelRaised,
                colors.panelHighest,
            )
            val minimum = if (
                mode == AppearanceMode.HIGH_CONTRAST ||
                mode == AppearanceMode.HIGH_CONTRAST_DARK
            ) 7.0 else 4.5
            listOf(
                colors.accent,
                colors.accentSecondary,
                colors.accentTertiary,
                colors.success,
                colors.warning,
                colors.danger,
            ).forEach { accent ->
                surfaces.forEach { surface ->
                    assertTrue(
                        "$mode accent $accent does not meet $minimum:1 on $surface",
                        DirectorXThemeDefaults.contrastRatio(accent, surface) >= minimum,
                    )
                }
            }
        }
    }

    @Test
    fun highContrastSemanticStrokesMeetNonTextFloor() {
        val colors = DirectorXThemeDefaults.colorsFor(AppearanceMode.HIGH_CONTRAST_DARK)

        assertTrue(DirectorXThemeDefaults.contrastRatio(colors.cardStroke, colors.panel) >= 3.0)
        assertTrue(DirectorXThemeDefaults.contrastRatio(colors.cardStrokeStrong, colors.panel) >= 3.0)
        assertTrue(DirectorXThemeDefaults.contrastRatio(colors.cardStrokeStrong, colors.panelHighest) >= 3.0)
    }

    @Test
    fun lowEmphasisMochaTokensStayBelowSemanticIndicatorFloor() {
        val overlayOnPanel = DirectorXThemeDefaults.contrastRatio(Mocha.Overlay0, Mocha.PanelHighest)
        val strokeOnPanel = DirectorXThemeDefaults.contrastRatio(Mocha.CardStrokeStrong, Mocha.Panel)
        val highContrast = DirectorXThemeDefaults.colorsFor(AppearanceMode.HIGH_CONTRAST_DARK)

        assertTrue(overlayOnPanel < 3.0)
        assertTrue(strokeOnPanel < 3.0)
        assertTrue(DirectorXThemeDefaults.contrastRatio(highContrast.cardStrokeStrong, highContrast.panel) >= 3.0)
    }

    @Test
    fun highContrastBrandActionsHaveReadableLabels() {
        val scheme = DirectorXThemeDefaults.colorSchemeFor(AppearanceMode.HIGH_CONTRAST_DARK)
        listOf(
            scheme.onPrimary to scheme.primary,
            scheme.onSecondary to scheme.secondary,
            scheme.onTertiary to scheme.tertiary,
            scheme.onError to scheme.error,
        ).forEach { (foreground, background) ->
            assertTrue(
                "Brand action label contrast failed for $background",
                DirectorXThemeDefaults.contrastRatio(foreground, background) >= 4.5,
            )
        }
    }

    @Test
    fun highContrastIndicatorsMeetNonTextFloor() {
        val colors = DirectorXThemeDefaults.colorsFor(AppearanceMode.HIGH_CONTRAST_DARK)

        listOf(colors.overlay, colors.overlayStrong, colors.focusRing).forEach { indicator ->
            assertTrue(DirectorXThemeDefaults.contrastRatio(indicator, colors.panel) >= 3.0)
            assertTrue(DirectorXThemeDefaults.contrastRatio(indicator, colors.panelHighest) >= 3.0)
        }
    }

    @Test
    fun vintageCreamKeepsPrimaryTextReadable() {
        val colors = DirectorXThemeDefaults.colorsFor(AppearanceMode.DARK)

        assertTrue(DirectorXThemeDefaults.contrastRatio(colors.text, colors.panel) >= 4.5)
        assertTrue(DirectorXThemeDefaults.contrastRatio(colors.subtext, colors.panel) >= 4.5)
    }

    @Test
    fun everyAppearanceProvidesDistinctSemanticAccentsAndReadableActionLabels() {
        val statusPalettes = DirectorXThemeDefaults.availableThemes.map { mode ->
            val colors = DirectorXThemeDefaults.colorsFor(mode)
            listOf(colors.success, colors.warning, colors.danger)
        }
        assertEquals("Status accents must be derived from each selected appearance.", 12, statusPalettes.distinct().size)

        DirectorXThemeDefaults.availableThemes.forEach { mode ->
            val colors = DirectorXThemeDefaults.colorsFor(mode)
            assertTrue("$mode must expose a distinct secondary accent", colors.accent != colors.accentSecondary)
            assertTrue("$mode must expose a distinct tertiary accent", colors.accentTertiary != colors.accent)
            assertTrue(
                "$mode primary action label is not readable",
                DirectorXThemeDefaults.contrastRatio(colors.onAccent, colors.accent) >= 4.5,
            )

            val scheme = DirectorXThemeDefaults.colorSchemeFor(mode)
            listOf(
                scheme.onPrimary to scheme.primary,
                scheme.onSecondary to scheme.secondary,
                scheme.onTertiary to scheme.tertiary,
                scheme.onError to scheme.error,
            ).forEach { (foreground, background) ->
                assertTrue(
                    "$mode has an unreadable Material action label on $background",
                    DirectorXThemeDefaults.contrastRatio(foreground, background) >= 4.5,
                )
            }
        }
    }

    @Test
    fun compactStatusMetricAndFilterChromeMeetWcagAcrossEveryAppearance() {
        DirectorXThemeDefaults.availableThemes.forEach { mode ->
            val colors = DirectorXThemeDefaults.colorsFor(mode)
            val status = DirectorXThemeDefaults.accentControlColors(colors, colors.success)
            val metric = DirectorXThemeDefaults.accentControlColors(colors, colors.warning)
            val filter = DirectorXThemeDefaults.accentControlColors(colors, colors.accent)

            listOf("status" to status, "metric" to metric, "filter" to filter).forEach { (name, pair) ->
                assertTrue(
                    "$mode $name foreground does not meet WCAG AA on its selected surface",
                    DirectorXThemeDefaults.contrastRatio(pair.content, pair.container) >= 4.5,
                )
                assertEquals(colors.selectedSurface, pair.container)
                assertEquals(colors.text, pair.content)
            }
        }

        val legacyHighContrast = DirectorXThemeDefaults.colorsFor(AppearanceMode.HIGH_CONTRAST_DARK)
        val highContrastPair = DirectorXThemeDefaults.accentControlColors(legacyHighContrast, legacyHighContrast.accent)
        assertTrue(
            "Legacy high-contrast compact chrome must remain readable",
            DirectorXThemeDefaults.contrastRatio(highContrastPair.content, highContrastPair.container) >= 4.5,
        )
    }

    @Test
    fun radiusTokensStayWithinProfessionalGeometryCap() {
        listOf(Radius.xs, Radius.sm, Radius.md, Radius.lg, Radius.xl, Radius.xxl).forEach { radius ->
            assertTrue("Radius token exceeded 12dp: $radius", radius.value <= 12f)
        }
    }
}
