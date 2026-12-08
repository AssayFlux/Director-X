package com.directorx.editor.ui.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasLongClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TranscriptWordAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun transcriptWordHasAccessibleTargetAndLongPressSeeks() {
        var tapCount = 0
        var longPressCount = 0

        compose.setContent {
            MaterialTheme {
                TranscriptWord(
                    text = "hello",
                    isSelected = false,
                    onTap = { tapCount++ },
                    onLongPress = { longPressCount++ },
                    modifier = Modifier.testTag("transcript-word"),
                )
            }
        }

        compose.onNodeWithTag("transcript-word")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertHasClickAction()
            .assertHasLongClickAction()
            .performTouchInput { longClick() }

        assertEquals(1, longPressCount)
        assertEquals(0, tapCount)
    }
}
