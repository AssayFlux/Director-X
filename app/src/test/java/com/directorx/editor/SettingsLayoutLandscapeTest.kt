package com.directorx.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.directorx.editor.ui.DirectorXTestTags
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = DirectorXApp::class,
    sdk = [35],
    qualifiers = "w800dp-h360dp-land-xxhdpi",
)
class SettingsLayoutLandscapeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test(timeout = 120_000L)
    fun appearance_keeps_fixed_header_and_scrolls_in_short_landscape() {
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        compose.waitUntil(10_000L) {
            compose.onAllNodesWithTag(DirectorXTestTags.SETTINGS_SCREEN)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        val header = compose.onNodeWithTag(DirectorXTestTags.SETTINGS_FIXED_HEADER)
            .assertIsDisplayed()
        val viewport = compose.onNodeWithTag(DirectorXTestTags.SETTINGS_SCROLL_VIEWPORT)
            .assertIsDisplayed()
        val headerBefore = header.fetchSemanticsNode().boundsInRoot
        val viewportBefore = viewport.fetchSemanticsNode().boundsInRoot

        assertTrue("Landscape scroll viewport must have usable height", viewportBefore.height > 80f)
        assertTrue(
            "Landscape content must begin below the fixed Settings header",
            viewportBefore.top >= headerBefore.bottom - 1f
        )

        viewport.performTouchInput { repeat(5) { swipeUp() } }
        compose.waitForIdle()
        val headerAfter = header.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Settings header must remain fixed during landscape scrolling",
            abs(headerAfter.top - headerBefore.top) < 1f &&
                abs(headerAfter.bottom - headerBefore.bottom) < 1f
        )
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
