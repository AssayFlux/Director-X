package com.directorx.editor.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorPreviewLayoutContractTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun previewFrameUsesLargestCentredProjectAspectRatioFit() {
        val landscape = fitPreviewFrame(400.dp, 300.dp, 16f / 9f)
        assertEquals(400.dp, landscape.width)
        assertEquals(225.dp, landscape.height)

        val portrait = fitPreviewFrame(400.dp, 300.dp, 9f / 16f)
        assertEquals(168.75.dp, portrait.width)
        assertEquals(300.dp, portrait.height)

        val square = fitPreviewFrame(400.dp, 300.dp, 1f)
        assertEquals(300.dp, square.width)
        assertEquals(300.dp, square.height)
    }

    @Test
    fun emptyAndPopulatedPreviewsKeepTheProjectCanvasAspectRatio() {
        assertEquals(
            9f / 16f,
            previewCanvasAspectRatio(canvasWidth = 1080, canvasHeight = 1920, fallbackAspectRatio = 16f / 9f),
            0.0001f,
        )
        assertEquals(
            16f / 9f,
            previewCanvasAspectRatio(canvasWidth = 1920, canvasHeight = 1080, fallbackAspectRatio = 1f),
            0.0001f,
        )
        assertEquals(
            1f,
            previewCanvasAspectRatio(canvasWidth = 1080, canvasHeight = 1080, fallbackAspectRatio = 16f / 9f),
            0.0001f,
        )
        assertEquals(
            4f / 3f,
            previewCanvasAspectRatio(canvasWidth = null, canvasHeight = null, fallbackAspectRatio = 4f / 3f),
            0.0001f,
        )
    }

    @Test
    fun previewFrameHandlesInvalidAspectRatioAndEmptyBoundsSafely() {
        val invalidRatio = fitPreviewFrame(320.dp, 180.dp, Float.NaN)
        assertEquals(320.dp, invalidRatio.width)
        assertEquals(180.dp, invalidRatio.height)

        val empty = fitPreviewFrame(0.dp, 180.dp, 16f / 9f)
        assertEquals(0.dp, empty.width)
        assertEquals(0.dp, empty.height)
    }

    @Test
    fun resizingTimelineCounterAdjustsScrollablePreviewHeight() {
        assertEquals(
            230.dp,
            resizedPreviewHeight(
                basePreviewHeight = 240.dp,
                baseTimelineHeight = 250.dp,
                selectedTimelineHeight = 260.dp,
                previewMinHeight = 200.dp,
            )
        )
        assertEquals(
            250.dp,
            resizedPreviewHeight(
                basePreviewHeight = 240.dp,
                baseTimelineHeight = 250.dp,
                selectedTimelineHeight = 240.dp,
                previewMinHeight = 200.dp,
            )
        )
        assertEquals(
            200.dp,
            resizedPreviewHeight(
                basePreviewHeight = 210.dp,
                baseTimelineHeight = 250.dp,
                selectedTimelineHeight = 280.dp,
                previewMinHeight = 200.dp,
            )
        )
    }

    @Test
    fun scrollableEmptyPreviewUsesStableHeightInsteadOfAnUnboundedWeight() {
        compose.setContent {
            Column(Modifier.size(360.dp, 800.dp)) {
                Box(
                    modifier = editorPreviewModifier(
                        immersivePreview = false,
                        previewMinHeight = 180.dp,
                        scrollable = true,
                    )
                        .background(Color.Black)
                        .testTag("empty-preview")
                )
            }
        }

        compose.onNodeWithTag("empty-preview").assertHeightIsEqualTo(240.dp)
    }

    @Test
    fun largeTextEmptyPreviewCanReserveItsMeasuredContentHeight() {
        compose.setContent {
            Column(Modifier.size(360.dp, 800.dp)) {
                Box(
                    modifier = editorPreviewModifier(
                        immersivePreview = false,
                        previewMinHeight = 180.dp,
                        scrollable = true,
                        scrollableHeight = 380.dp,
                    ).testTag("large-empty-preview")
                )
            }
        }

        compose.onNodeWithTag("large-empty-preview").assertHeightIsEqualTo(380.dp)
    }


    @Test
    fun scrollablePreviewUsesTheLargerOfItsRequestedHeightAndMinimum() {
        compose.setContent {
            Column(Modifier.size(360.dp, 800.dp).verticalScroll(rememberScrollState())) {
                Box(
                    modifier = editorPreviewModifier(
                        immersivePreview = false,
                        previewMinHeight = 420.dp,
                        scrollable = true,
                        scrollableHeight = 380.dp,
                    ).testTag("large-font-preview")
                ) {
                    Box(Modifier.fillMaxWidth().height(48.dp).testTag("preview-control-row"))
                }
            }
        }

        compose.onNodeWithTag("large-font-preview").assertHeightIsEqualTo(420.dp)
        compose.onNodeWithTag("preview-control-row").assertHeightIsEqualTo(48.dp)
    }

    @Test
    fun scrollableEditorHonorsTheUserSelectedTimelineViewportHeight() {
        compose.setContent {
            Column(Modifier.size(400.dp).verticalScroll(rememberScrollState())) {
                Box(
                    modifier = Modifier
                        .editorTimelineModifier(100.dp, 260.dp, scrollable = true, preferredHeight = 130.dp)
                        .height(400.dp)
                        .background(Color.DarkGray)
                        .testTag("scrollable-timeline")
                )
            }
        }

        // The resize grip controls the viewport; track rows remain independently scrollable.
        compose.onNodeWithTag("scrollable-timeline").assertHeightIsEqualTo(130.dp)
    }

    @Test
    fun previewOwnsFlexibleHeightWhileTimelineIsBounded() {
        compose.setContent {
            Column(Modifier.size(400.dp)) {
                Box(
                    modifier = editorPreviewModifier(
                        immersivePreview = false,
                        previewMinHeight = 120.dp,
                    )
                        .background(Color.Black)
                        .testTag("preview")
                )
                Box(
                    modifier = Modifier
                        .editorTimelineModifier(100.dp, 160.dp)
                        .height(400.dp)
                        .background(Color.DarkGray)
                        .testTag("timeline")
                )
                Box(Modifier.height(40.dp).fillMaxSize().testTag("tools"))
            }
        }

        compose.onNodeWithTag("preview").assertHeightIsAtLeast(120.dp)
        compose.onNodeWithTag("timeline").assertHeightIsEqualTo(160.dp)

        val previewHeight = compose.onNodeWithTag("preview").fetchSemanticsNode().boundsInRoot.height
        val timelineHeight = compose.onNodeWithTag("timeline").fetchSemanticsNode().boundsInRoot.height
        assertTrue("preview should receive the flexible remainder", previewHeight > timelineHeight)
    }
    @Test
    fun largeAccessibilityFontsAlwaysUseTheScrollableEditorSlot() {
        assertTrue(
            shouldScrollEditorContent(
                immersivePreview = false,
                availableEditorHeight = 900.dp,
                minimumEditorContentHeight = 700.dp,
                fontScale = 2f,
            )
        )
        assertTrue(
            shouldScrollEditorContent(
                immersivePreview = false,
                availableEditorHeight = 900.dp,
                minimumEditorContentHeight = 700.dp,
                fontScale = 3f,
            )
        )
        assertFalse(
            shouldScrollEditorContent(
                immersivePreview = true,
                availableEditorHeight = 300.dp,
                minimumEditorContentHeight = 700.dp,
                fontScale = 3f,
            )
        )
    }

    @Test
    fun compactPhoneWindowScrollsBeforeTimelineTouchTargetsCanBeClipped() {
        assertTrue(
            shouldScrollEditorContent(
                immersivePreview = false,
                availableEditorHeight = 920.dp,
                minimumEditorContentHeight = 760.dp,
                fontScale = 1f,
                isPhoneWindow = true,
            )
        )
        assertFalse(
            shouldScrollEditorContent(
                immersivePreview = false,
                availableEditorHeight = 1_020.dp,
                minimumEditorContentHeight = 760.dp,
                fontScale = 1f,
                isPhoneWindow = true,
            )
        )
        assertFalse(
            shouldScrollEditorContent(
                immersivePreview = false,
                availableEditorHeight = 920.dp,
                minimumEditorContentHeight = 760.dp,
                fontScale = 1f,
                isPhoneWindow = false,
            )
        )
    }

    @Test
    fun appWindowHeightTriggersScrollingEvenWhenDecorRootIncludesInsets() {
        assertTrue(
            shouldScrollEditorContent(
                immersivePreview = false,
                availableEditorHeight = 680.dp,
                minimumEditorContentHeight = 720.dp,
                fontScale = 1f,
            )
        )
        assertFalse(
            shouldScrollEditorContent(
                immersivePreview = false,
                availableEditorHeight = 800.dp,
                minimumEditorContentHeight = 720.dp,
                fontScale = 1f,
            )
        )
    }

}
