package com.directorx.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.directorx.editor.ui.DirectorXTestTags
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = DirectorXApp::class, sdk = [35])
class SettingsAboutSabnamTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test(timeout = 120_000L)
    fun about_section_identifies_sabnam_as_the_ai_editing_tool() {
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        compose.waitUntil(10_000L) {
            compose.onAllNodesWithTag(DirectorXTestTags.SETTINGS_SCREEN)
                .fetchSemanticsNodes().isNotEmpty()
        }

        val aiEditingTool = compose.onNodeWithText("AI Editing Tool")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("SABNAM")
            .performScrollTo()
            .assertIsDisplayed()

        assertTrue("About section must expose the AI editing tool label", aiEditingTool.fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text))
    }
}
