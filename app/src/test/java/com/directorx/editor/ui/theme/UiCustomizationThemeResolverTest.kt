package com.directorx.editor.ui.theme

import androidx.compose.ui.graphics.Color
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
    fun shadowPolicyHasOrderedLevels() {
        assertEquals(0, resolveCustomizationShadowElevation(UiShadow.OFF).value.toInt())
        assertEquals(1, resolveCustomizationShadowElevation(UiShadow.SUBTLE).value.toInt())
        assertEquals(2, resolveCustomizationShadowElevation(UiShadow.STANDARD).value.toInt())
        assertEquals(4, resolveCustomizationShadowElevation(UiShadow.STRONG).value.toInt())
    }
}
