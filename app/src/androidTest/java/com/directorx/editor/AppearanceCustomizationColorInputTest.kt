package com.directorx.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createComposeRule
import com.directorx.editor.engine.UiCustomization
import com.directorx.editor.ui.DirectorXTestTags
import com.directorx.editor.ui.settings.AppearanceCustomizationPanel
import com.directorx.editor.ui.settings.AppearanceCustomizationSection
import com.directorx.editor.ui.theme.DirectorXTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppearanceCustomizationColorInputTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun invalidHexShowsInlineErrorAndDoesNotPersistUntilValid() {
        val customization = mutableStateOf(UiCustomization())
        compose.setContent {
            DirectorXTheme(uiCustomization = customization.value) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AppearanceCustomizationPanel(
                        value = customization.value,
                        onChange = { customization.value = it },
                        onPreset = {},
                        onReset = {},
                    selectedSection = AppearanceCustomizationSection.COLOR_OVERRIDES,
                    onSectionSelected = {},
                    )
                }
            }
        }

        val accent = compose.onNodeWithTag(
            DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + "accent"
        ).performScrollTo()
        accent.performTextClearance()
        accent.performTextInput("not-a-color")

        compose.onNodeWithText("Use #RRGGBB or #AARRGGBB.")
            .performScrollTo()
            .assertIsDisplayed()
        assertEquals(null, customization.value.accentColorHex)

        accent.performTextClearance()
        accent.performTextInput("#123456")
        assertEquals("#123456", customization.value.accentColorHex)

        accent.performTextClearance()
        assertEquals(null, customization.value.accentColorHex)
    }
    @Test
    fun colorPickerAppliesSelectedColorAndIndividualResetRestoresThemeDefault() {
        val customization = mutableStateOf(UiCustomization(accentColorHex = "#123456"))
        compose.setContent {
            DirectorXTheme(uiCustomization = customization.value) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AppearanceCustomizationPanel(
                        value = customization.value,
                        onChange = { customization.value = it },
                        onPreset = {},
                        onReset = {},
                    selectedSection = AppearanceCustomizationSection.COLOR_OVERRIDES,
                    onSectionSelected = {},
                    )
                }
            }
        }

        compose.onNodeWithTag(
            DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + "accent.picker"
        ).performScrollTo().performClick()
        compose.onNodeWithText("Apply").assertIsDisplayed().performClick()
        val expectedHsv = FloatArray(3).also {
            android.graphics.Color.colorToHSV(android.graphics.Color.parseColor("#123456"), it)
        }
        assertEquals(
            "#%06X".format(android.graphics.Color.HSVToColor(expectedHsv) and 0x00FFFFFF),
            customization.value.accentColorHex,
        )

        compose.onNodeWithTag(
            DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + "accent.reset"
        ).performScrollTo().performClick()
        assertEquals(null, customization.value.accentColorHex)
    }

    @Test
    fun everyColorOverrideHasAnIndependentResetControl() {
        val customization = mutableStateOf(
            UiCustomization(
                accentColorHex = "#112233",
                secondaryAccentColorHex = "#223344",
                backgroundColorHex = "#334455",
                surfaceColorHex = "#445566",
                cardColorHex = "#556677",
                borderColorHex = "#667788",
                selectedColorHex = "#778899",
            )
        )
        compose.setContent {
            DirectorXTheme(uiCustomization = customization.value) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AppearanceCustomizationPanel(
                        value = customization.value,
                        onChange = { customization.value = it },
                        onPreset = {},
                        onReset = {},
                    selectedSection = AppearanceCustomizationSection.COLOR_OVERRIDES,
                    onSectionSelected = {},
                    )
                }
            }
        }

        listOf("accent", "secondary-accent", "background", "surface", "card", "border", "selected").forEach { key ->
            compose.onNodeWithTag(
                DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + key + ".reset"
            ).performScrollTo().performClick()
        }

        assertEquals(null, customization.value.accentColorHex)
        assertEquals(null, customization.value.secondaryAccentColorHex)
        assertEquals(null, customization.value.backgroundColorHex)
        assertEquals(null, customization.value.surfaceColorHex)
        assertEquals(null, customization.value.cardColorHex)
        assertEquals(null, customization.value.borderColorHex)
        assertEquals(null, customization.value.selectedColorHex)
    }

    @Test
    fun fontSelectionUpdatesCustomizationAndLivePreview() {
        val customization = mutableStateOf(UiCustomization())
        compose.setContent {
            DirectorXTheme(uiCustomization = customization.value) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AppearanceCustomizationPanel(
                        value = customization.value,
                        onChange = { customization.value = it },
                        onPreset = {},
                        onReset = {},
                    selectedSection = AppearanceCustomizationSection.TYPOGRAPHY,
                    onSectionSelected = {},
                    )
                }
            }
        }

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_FONT_PREVIEW)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_FONT_PREFIX + "rounded")
            .performScrollTo().performClick()
        assertEquals(com.directorx.editor.engine.UiFontFamily.ROUNDED, customization.value.fontFamily)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_FONT_PREVIEW)
            .assertIsDisplayed()
    }

}
