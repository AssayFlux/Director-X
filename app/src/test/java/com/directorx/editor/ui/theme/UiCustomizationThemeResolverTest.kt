package com.directorx.editor.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.directorx.editor.engine.UiCustomization
import com.directorx.editor.engine.UiMotion
import com.directorx.editor.engine.UiShadow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UiCustomizationThemeResolverTest {
    @Test
    fun parsesOnlySupportedHexColorFormats() {
        assertEquals(Color(0xFF123456), customizationColor("#123456"))
        assertEquals(Color(0x80123456), customizationColor("#80123456"))
        assertNull(customizationColor(null))
        assertNull(customizationColor("red"))
        assertNull(customizationColor("#12345"))
    }

    @Test
    fun customForegroundColorsAlwaysMeetWcagAaAgainstOverriddenSurfaces() {
        val backgrounds = listOf(
            Color(0xFF000000),
            Color(0xFFFFFFFF),
            Color(0xFF1A2740),
            Color(0xFFB8A27A),
            Color(0xFF777777),
            Color(0xFFCC3344),
            Color(0xFF16A085),
        )
        val preferredForegrounds = listOf(
            Color(0xFF111111),
            Color(0xFFFFFFFF),
            Color(0xFF777777),
            Color(0xFFB8A27A),
        )

        backgrounds.forEach { background ->
            preferredForegrounds.forEach { preferred ->
                val resolved = resolveReadableCustomizationText(background, preferred)
                assertEquals(
                    "Resolved foreground must be opaque.",
                    1f,
                    resolved.alpha,
                    0.001f,
                )
                org.junit.Assert.assertTrue(
                    "Foreground $resolved fails WCAG AA on $background",
                    DirectorXThemeDefaults.contrastRatio(resolved, background) >= 4.5,
                )
            }
        }
    }

    @Test
    fun translucentColorOverridesAreCompositedBeforeContrastIsEvaluated() {
        val base = Color(0xFF202020)
        val translucentBackground = Color(0x80FFFFFF)
        val resolved = resolveReadableCustomizationText(
            background = translucentBackground,
            preferred = Color(0xFF777777),
            backgroundBase = base,
        )
        val opaqueBackground = translucentBackground.compositeOver(base)

        org.junit.Assert.assertTrue(
            DirectorXThemeDefaults.contrastRatio(resolved, opaqueBackground) >= 4.5,
        )
    }

    @Test
    fun readableCustomizationTextKeepsPreferredColorWhenItAlreadyPasses() {
        val preferred = Color(0xFF111111)
        assertEquals(
            preferred,
            resolveReadableCustomizationText(Color.White, preferred),
        )
    }

    @Test
    fun motionPolicyHonorsStandardReducedAndDisabledModes() {
        assertEquals(120, resolveCustomizationMotionDuration(120, UiCustomization()))
        assertEquals(60, resolveCustomizationMotionDuration(
            280,
            UiCustomization(motion = UiMotion.REDUCED, transitionDurationScalePercent = 100, motionIntensityPercent = 60)
        ))
        assertEquals(0, resolveCustomizationMotionDuration(120, UiCustomization(motion = UiMotion.NONE)))
        assertEquals(0, resolveCustomizationMotionDuration(120, UiCustomization(motionIntensityPercent = 0)))
    }

    @Test
    fun typographyResolverAppliesFontFamilyWeightAndIndependentScaleFamilies() {
        val baseline = customizedTypography(UiCustomization())
        val customized = customizedTypography(
            UiCustomization(
                fontFamily = com.directorx.editor.engine.UiFontFamily.SERIF,
                fontWeight = com.directorx.editor.engine.UiFontWeight.BOLD,
                overallScalePercent = 110,
                textScalePercent = 100,
                headingScalePercent = 120,
                bodyScalePercent = 90,
                labelScalePercent = 80,
                lineHeightScalePercent = 125,
                letterSpacingScalePercent = 150,
            )
        )

        assertEquals(FontFamily.Serif, customized.headlineLarge.fontFamily)
        assertEquals(FontWeight.Bold, customized.bodyMedium.fontWeight)
        assertEquals(baseline.headlineLarge.fontSize.value * 1.32f, customized.headlineLarge.fontSize.value, 0.01f)
        assertEquals(baseline.bodyLarge.fontSize.value * 0.99f, customized.bodyLarge.fontSize.value, 0.01f)
        assertEquals(baseline.labelLarge.fontSize.value * 0.88f, customized.labelLarge.fontSize.value, 0.01f)
        assertEquals(baseline.bodyLarge.lineHeight.value * 1.25f, customized.bodyLarge.lineHeight.value, 0.01f)
        assertEquals(baseline.bodyLarge.letterSpacing.value * 1.5f, customized.bodyLarge.letterSpacing.value, 0.01f)
    }

    @Test
    fun shapeResolverAppliesIndependentMaterialShapeFamilies() {
        val shapes = customizationShapes(
            UiCustomization(
                chipRadiusDp = 2,
                fieldRadiusDp = 4,
                buttonRadiusDp = 6,
                cardRadiusDp = 8,
                bottomSheetRadiusDp = 10,
            )
        )

        assertEquals(RoundedCornerShape(2.dp), shapes.extraSmall)
        assertEquals(RoundedCornerShape(4.dp), shapes.small)
        assertEquals(RoundedCornerShape(6.dp), shapes.medium)
        assertEquals(RoundedCornerShape(8.dp), shapes.large)
        assertEquals(RoundedCornerShape(10.dp), shapes.extraLarge)
    }

    @Test
    fun shadowPolicyHasOrderedLevels() {
        assertEquals(0, resolveCustomizationShadowElevation(UiShadow.OFF).value.toInt())
        assertEquals(1, resolveCustomizationShadowElevation(UiShadow.SUBTLE).value.toInt())
        assertEquals(2, resolveCustomizationShadowElevation(UiShadow.STANDARD).value.toInt())
        assertEquals(4, resolveCustomizationShadowElevation(UiShadow.STRONG).value.toInt())
    }
    @Test
    fun allSupportedFontFamiliesResolveToDistinctComposeFamilies() {
        val sans = customizedTypography(UiCustomization(fontFamily = com.directorx.editor.engine.UiFontFamily.SYSTEM_SANS))
        val serif = customizedTypography(UiCustomization(fontFamily = com.directorx.editor.engine.UiFontFamily.SERIF))
        val mono = customizedTypography(UiCustomization(fontFamily = com.directorx.editor.engine.UiFontFamily.MONOSPACE))
        val cursive = customizedTypography(UiCustomization(fontFamily = com.directorx.editor.engine.UiFontFamily.CURSIVE))
        val rounded = customizedTypography(UiCustomization(fontFamily = com.directorx.editor.engine.UiFontFamily.ROUNDED))

        assertEquals(FontFamily.SansSerif, sans.bodyMedium.fontFamily)
        assertEquals(FontFamily.Serif, serif.bodyMedium.fontFamily)
        assertEquals(FontFamily.Monospace, mono.bodyMedium.fontFamily)
        assertEquals(FontFamily.Cursive, cursive.bodyMedium.fontFamily)
        org.junit.Assert.assertNotEquals(FontFamily.SansSerif, rounded.bodyMedium.fontFamily)
    }

}
