package com.directorx.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.directorx.editor.engine.CustomizationPreset
import com.directorx.editor.ui.DirectorXTestTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class AppearanceCustomizationEndToEndTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForInitialComposeHierarchy() {
        compose.waitForComposeHierarchy()
    }

    @Test
    fun presetSelectionPersistsAcrossActivityRecreationAndResetRestoresDefaults() {
        val initialRepository = compose.activity.settingsRepository
        val initialAppearanceMode = runBlocking(Dispatchers.IO) {
            withTimeout(20_000L) { initialRepository.settings.first().appearanceMode }
        }
        runBlocking(Dispatchers.IO) {
            withTimeout(20_000L) {
                initialRepository.resetUiCustomization()
                initialRepository.settings.first {
                    it.uiCustomization == com.directorx.editor.engine.UiCustomization()
                }
            }
        }

        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS)
            .assertIsDisplayed()
            .performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE)
            .performScrollTo()
            .performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_APPEARANCE_CUSTOMIZATION)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_APPEARANCE_CUSTOMIZATION)
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag(
            DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_PREFIX + "quick_presets"
        ).performScrollTo().performClick()
        compose.onNodeWithTag(
            DirectorXTestTags.SETTINGS_CUSTOMIZATION_PRESET_PREFIX + "compact_studio"
        ).performScrollTo().performClick()

        // Editing remains a draft until the user explicitly applies it.
        runBlocking(Dispatchers.IO) {
            withTimeout(20_000L) {
                val saved = compose.activity.settingsRepository.settings.first()
                assertEquals(com.directorx.editor.engine.UiCustomization(), saved.uiCustomization)
            }
        }
        compose.onNodeWithTag("settings.appearance.apply").performClick()
        runBlocking(Dispatchers.IO) {
            withTimeout(20_000L) {
                compose.activity.settingsRepository.settings.first {
                    it.uiCustomization.preset == CustomizationPreset.COMPACT_STUDIO
                }
            }
        }

        InstrumentationRegistry.getInstrumentation().runOnMainSync { compose.activity.recreate() }
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_SCREEN).assertIsDisplayed()
        runBlocking(Dispatchers.IO) {
            withTimeout(20_000L) {
                compose.activity.settingsRepository.settings.first {
                    it.uiCustomization.preset == CustomizationPreset.COMPACT_STUDIO
                }
            }
        }

        runBlocking(Dispatchers.IO) {
            withTimeout(20_000L) {
                compose.activity.settingsRepository.resetUiCustomization()
                compose.activity.settingsRepository.settings.first {
                    it.uiCustomization == com.directorx.editor.engine.UiCustomization()
                }
            }
        }
        runBlocking(Dispatchers.IO) {
            withTimeout(20_000L) {
                val restored = compose.activity.settingsRepository.settings.first()
                assertEquals(
                    com.directorx.editor.engine.UiCustomization(),
                    restored.uiCustomization,
                )
                assertEquals(
                    "Resetting customization must not change the selected theme.",
                    initialAppearanceMode,
                    restored.appearanceMode,
                )
            }
        }
    }

    @Test
    fun everyAppearanceSubsettingCanScrollToItsFinalControl() {
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE)
            .performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_APPEARANCE_CUSTOMIZATION)

        val finalControlsBySection = listOf(
            "themes" to (DirectorXTestTags.SETTINGS_APPEARANCE_THEME_PREFIX + "high_contrast_dark"),
            "quick_presets" to (DirectorXTestTags.SETTINGS_CUSTOMIZATION_PRESET_PREFIX + "soft_studio"),
            "scale_density" to "settings.appearance.slider.toolbar",
            "component_shapes" to "settings.appearance.slider.editor_panels",
            "typography" to "settings.appearance.slider.labels",
            "motion_effects" to "settings.appearance.enum.shadow.strong",
            "color_overrides" to (DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + "selected.reset"),
        )

        finalControlsBySection.forEach { (section, finalControlTag) ->
            compose.onNodeWithTag(
                DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_PREFIX + section
            ).performScrollTo().performClick()
            compose.onNodeWithTag(finalControlTag)
                .performScrollTo()
                .assertIsDisplayed()
            compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_BACK)
                .performScrollTo().performClick()
        }
        val header = compose.onNodeWithTag(DirectorXTestTags.SETTINGS_FIXED_HEADER)
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val preview = compose.onNodeWithTag("settings.appearance.live_preview")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val viewport = compose.onNodeWithTag(DirectorXTestTags.SETTINGS_SCROLL_VIEWPORT)
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val footer = compose.onNodeWithTag("settings.appearance.apply_bar")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val discard = compose.onNodeWithTag("settings.appearance.discard")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val apply = compose.onNodeWithTag("settings.appearance.apply")
            .assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("The pinned preview must remain below the fixed Settings top bar.", header.bottom <= preview.top)
        assertTrue("The scroll viewport must end above the fixed Apply/Discard footer.", viewport.bottom <= footer.top)
        assertTrue("The fixed footer must remain inside the Settings root.", footer.bottom <= compose.onNodeWithTag(DirectorXTestTags.SETTINGS_SCREEN).getUnclippedBoundsInRoot().bottom)
        (0..6).forEach { index ->
            compose.onNodeWithTag("settings.appearance.preview.color.$index").assertIsDisplayed()
        }
        listOf(
            "settings.appearance.preview.typography.heading",
            "settings.appearance.preview.typography.body",
            "settings.appearance.preview.typography.label",
            "settings.appearance.preview.motion",
            "settings.appearance.preview.feedback",
            "settings.appearance.preview.shadow",
            "settings.appearance.preview.motion_timing",
            "settings.appearance.preview.press_feedback_sample",
        ).forEach { tag -> compose.onNodeWithTag(tag).assertIsDisplayed() }
        (0..4).forEach { index ->
            compose.onNodeWithTag("settings.appearance.preview.shape.$index").assertIsDisplayed()
        }
        compose.onNodeWithTag("settings.appearance.preview.press_feedback_sample")
            .assertIsDisplayed()
            .assertHasClickAction()
        assertTrue(
            "Apply and Discard must have equal widths.",
            abs((discard.right - discard.left).value - (apply.right - apply.left).value) < 0.5f,
        )
        assertEquals("Apply and Discard must have equal heights.", discard.bottom - discard.top, apply.bottom - apply.top)
    }

    @Test
    fun appearanceScreenExposesAllTwelveThemesAndScrollableCustomization() {
        val initialAppearanceMode = runBlocking(Dispatchers.IO) {
            withTimeout(60_000L) {
                compose.activity.settingsRepository.settings.first().appearanceMode
            }
        }
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS)
            .assertIsDisplayed()
            .performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE)
            .performScrollTo()
            .performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_APPEARANCE_SCROLL)
        compose.onNodeWithTag(
            DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_PREFIX + "themes"
        ).performScrollTo().performClick()

        val themeNames = listOf(
            "primary_brand", "midnight_cinema", "forest_atelier", "burgundy_editorial",
            "ocean_studio", "graphite_luxe", "sandstone", "lavender_film",
            "copper_studio", "arctic_minimal", "high_contrast", "high_contrast_dark",
        )
        themeNames.forEach { theme ->
            compose.onNodeWithTag(
                DirectorXTestTags.SETTINGS_APPEARANCE_THEME_PREFIX + theme
            ).performScrollTo().assertIsDisplayed()
        }

        compose.onNodeWithTag(
            DirectorXTestTags.SETTINGS_APPEARANCE_THEME_PREFIX + "high_contrast_dark"
        ).performClick()
        // Theme selection is staged and reflected by the pinned preview, not the app.
        compose.onNodeWithTag("settings.appearance.live_preview").assertIsDisplayed()
        runBlocking(Dispatchers.IO) {
            withTimeout(60_000L) {
                assertEquals(initialAppearanceMode, compose.activity.settingsRepository.settings.first().appearanceMode)
            }
        }
        compose.onNodeWithTag("settings.appearance.apply").performClick()
        runBlocking(Dispatchers.IO) {
            withTimeout(60_000L) {
                compose.activity.settingsRepository.settings.first {
                    it.appearanceMode == com.directorx.editor.engine.AppearanceMode.HIGH_CONTRAST_DARK
                }
            }
        }

        // Recreate the activity to verify the selected theme is restored from DataStore.
        InstrumentationRegistry.getInstrumentation().runOnMainSync { compose.activity.recreate() }
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_SCREEN).assertIsDisplayed()
        runBlocking(Dispatchers.IO) {
            withTimeout(60_000L) {
                compose.activity.settingsRepository.settings.first {
                    it.appearanceMode == com.directorx.editor.engine.AppearanceMode.HIGH_CONTRAST_DARK
                }
            }
        }

        // The Settings destination is restored with the activity. Return to Projects
        // explicitly before reopening Appearance so this test verifies the real back stack.
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.PROJECTS_SCREEN)
        // Re-open Appearance after recreation and verify the shared settings scroll
        // reaches the final customization controls without a nested fixed-height viewport.
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS)
            .assertIsDisplayed()
            .performClick()
        compose.waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE)
            .performScrollTo()
            .performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
