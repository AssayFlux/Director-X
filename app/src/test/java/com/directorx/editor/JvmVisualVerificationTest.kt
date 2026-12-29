package com.directorx.editor

import android.net.Uri
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.unit.dp
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import com.github.takahirom.roborazzi.captureRoboImage
import com.directorx.editor.engine.AutoSaveState
import com.directorx.editor.engine.AppearanceMode
import com.directorx.editor.engine.ProjectAutoSave
import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.model.Clip
import com.directorx.editor.model.TextOverlay
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import com.directorx.editor.ui.DirectorXTestTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = DirectorXApp::class,
    sdk = [35],
    qualifiers = "w360dp-h800dp-xxhdpi",
)
class JvmVisualVerificationTest {
    private val goldenDirectory = File(System.getProperty("user.dir"), "src/test/screenshots")

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>().apply {
        enableAccessibilityChecks(
            AccessibilityValidator().setThrowExceptionFor(
                AccessibilityCheckResult.AccessibilityCheckResultType.WARNING
            )
        )
    }

    @Test(timeout = 300_000L)
    fun primary_workflow_and_supporting_surfaces_render_in_both_cream_modes() {
        capture("project-dashboard-empty-cream.png")

        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_CREATE_PROJECT).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.TEMPLATE_SHEET)
        capture("project-template-sheet-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.TEMPLATE_BLANK)
            .performScrollTo()
            .performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.EDITOR_SCREEN)
        dismissTutorialIfPresent()
        compose.onNodeWithTag(DirectorXTestTags.EDITOR_PREVIEW_PANEL)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(220.dp)
        compose.onNodeWithTag(DirectorXTestTags.EDITOR_EMPTY_ADD_MEDIA).assertIsDisplayed()
        capture("editor-empty-cream.png")

        compose.onNodeWithTag(DirectorXTestTags.EDITOR_EMPTY_ADD_MEDIA).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.MEDIA_PICKER_SHEET)
        capture("media-picker-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.MEDIA_PICKER_CLOSE).performClick()

        compose.onNodeWithTag(DirectorXTestTags.EDITOR_BACK).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.PROJECTS_SCREEN)
        waitUntilNoExists(DirectorXTestTags.EDITOR_SCREEN)
        val visualProjectId = seedVisualProject()
        waitUntilTextExists(VISUAL_PROJECT_NAME)
        capture("project-dashboard-cream.png")

        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        capture("settings-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_PRIVACY)
            .performScrollTo()
            .performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_PRIVACY_PAGE)
        capture("privacy-dashboard-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_THIRD_PARTY)
            .performScrollTo()
            .performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_LICENSES_PAGE)
        compose.onNodeWithText(
            "These notices cover third-party software dependencies only.",
            substring = true,
        ).assertIsDisplayed()
        capture("third-party-notices-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.PROJECTS_SCREEN)

        compose.onNodeWithTag("${DirectorXTestTags.PROJECT_CARD_PREFIX}$visualProjectId").performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.EDITOR_SCREEN)
        // The editor root is composed before the asynchronous project document
        // restore completes. Wait until the requested project is rendered by the
        // editor, rather than tapping a toolbar in the transient loading state.
        waitUntilNoExists("${DirectorXTestTags.PROJECT_CARD_PREFIX}$visualProjectId")
        waitUntilTextExists(VISUAL_PROJECT_NAME)
        // Project metadata can render before the recovered timeline document is
        // applied. The seeded primary clip is the readiness signal for a fully
        // restored editing session; only then should the test exercise toolbar
        // actions that mutate editor panel state.
        waitUntilAtLeastOneExists(DirectorXTestTags.TIMELINE_CLIP_PREFIX + "visual-primary-clip")
        compose.onNodeWithTag(DirectorXTestTags.TIMELINE_CLIP_PREFIX + "visual-primary-clip")
            .assertIsDisplayed()
        dismissFixtureMediaWarningIfPresent()
        assertNoBlockingProjectRestoreDialog()
        capture("editor-cream.png")

        updateAppearance(AppearanceMode.HIGH_CONTRAST_DARK)
        capture("editor-high-contrast-cream.png")

        val exportButton = compose.onNodeWithTag(DirectorXTestTags.EDITOR_EXPORT)
        exportButton.assertIsDisplayed().assertIsEnabled()
        // Exercise the real touch path used by an editor, not only the semantic
        // click shortcut. This verifies the visible toolbar control dispatches.
        exportButton.performTouchInput { click(center) }
        // Verify the ViewModel accepted the toolbar action before waiting for
        // the animated panel content. This distinguishes a missed click/state
        // transition from a panel-host composition or visibility regression.
        waitUntilPanelOpen("EXPORT_SHEET")
        compose.waitForIdle()
        waitUntilAtLeastOneExists(DirectorXTestTags.EXPORT_SHEET)
        capture("export-sheet-high-contrast-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.EXPORT_CLOSE).performClick()

        updateAppearance(AppearanceMode.DARK)
        exportButton.assertIsDisplayed().assertIsEnabled()
        exportButton.performTouchInput { click(center) }
        waitUntilPanelOpen("EXPORT_SHEET")
        compose.waitForIdle()
        waitUntilAtLeastOneExists(DirectorXTestTags.EXPORT_SHEET)
        capture("export-sheet-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.EXPORT_CLOSE).performClick()

        updateAppearance(AppearanceMode.HIGH_CONTRAST_DARK)
        compose.onNodeWithTag(DirectorXTestTags.EDITOR_BACK).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.PROJECTS_SCREEN)
        capture("project-dashboard-high-contrast-cream.png")

        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        capture("settings-high-contrast-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_PRIVACY)
            .performScrollTo()
            .performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_PRIVACY_PAGE)
        capture("privacy-dashboard-high-contrast-cream.png")

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.PROJECTS_SCREEN)

        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_CREATE_PROJECT).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.TEMPLATE_SHEET)
        capture("project-template-sheet-high-contrast-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.TEMPLATE_BLANK)
            .performScrollTo()
            .performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.EDITOR_SCREEN)
        dismissTutorialIfPresent()
        capture("editor-empty-high-contrast-cream.png")

        compose.onNodeWithTag(DirectorXTestTags.EDITOR_EMPTY_ADD_MEDIA).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.MEDIA_PICKER_SHEET)
        capture("media-picker-high-contrast-cream.png")
        compose.onNodeWithTag(DirectorXTestTags.MEDIA_PICKER_CLOSE).performClick()

        compose.onNodeWithTag(DirectorXTestTags.EDITOR_BACK).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.PROJECTS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithText("App & Preferences").performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_REPLAY_TUTORIAL)
            .performScrollTo()
            .performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.TUTORIAL_SCREEN)
        capture("tutorial-high-contrast-cream.png")
        updateAppearance(AppearanceMode.DARK)
        capture("tutorial-cream.png")
    }

    @Test(timeout = 120_000L)
    fun settings_overview_exposes_six_categories_and_navigation_round_trips() {
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_EXPORT).assertIsDisplayed().performClick()
        compose.onNodeWithText("Export Defaults").assertIsDisplayed()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_EXPORT).assertIsDisplayed()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_EDITING).assertIsDisplayed().performClick()
        compose.onNodeWithText("Timeline").assertIsDisplayed()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_AI_STORAGE).assertIsDisplayed().performClick()
        compose.onNodeWithText("AI Models").assertIsDisplayed()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_APPEARANCE_CUSTOMIZATION).assertIsDisplayed()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_PREFIX + "themes")
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_APPEARANCE_THEMES).assertIsDisplayed()
        assertTrue(
            "At least one Appearance theme option must be exposed inside the Themes subsetting",
            compose.onAllNodesWithTag(
                DirectorXTestTags.SETTINGS_APPEARANCE_THEME_PREFIX + "primary_brand"
            ).fetchSemanticsNodes().isNotEmpty()
        )
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_BACK).performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APP).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Default Mode").assertIsDisplayed()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.PROJECTS_SCREEN)
    }

    @Test(timeout = 120_000L)
    fun appearance_customization_categories_open_independent_pages_and_reset_requires_confirmation() {
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE).performScrollTo().performClick()

        val destinations = listOf(
            "themes" to "Themes",
            "quick_presets" to "Quick presets",
            "scale_density" to "Scale & density",
            "component_shapes" to "Component shapes",
            "typography" to "Typography",
            "motion_effects" to "Motion & effects",
            "color_overrides" to "Color overrides",
        )
        destinations.forEach { (key, title) ->
            compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_PREFIX + key)
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            compose.onNodeWithText(title).assertIsDisplayed()
            compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_BACK)
                .assertIsDisplayed()
                .performClick()
            compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_PREFIX + key)
                .performScrollTo()
                .assertIsDisplayed()
        }

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET_CONFIRM)
            .assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET).assertIsDisplayed()

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE).assertIsDisplayed()
    }

    @Test(timeout = 120_000L)
    fun appearance_page_uses_shared_viewport_and_last_control_is_reachable() {
        compose.onNodeWithTag(DirectorXTestTags.PROJECTS_SETTINGS).performClick()
        waitUntilAtLeastOneExists(DirectorXTestTags.SETTINGS_SCREEN)

        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APPEARANCE)
            .assertIsDisplayed()
            .performClick()

        val header = compose.onNodeWithTag(DirectorXTestTags.SETTINGS_FIXED_HEADER)
            .assertIsDisplayed()
        val viewport = compose.onNodeWithTag(DirectorXTestTags.SETTINGS_SCROLL_VIEWPORT)
            .assertIsDisplayed()
        val headerBoundsBefore = header.fetchSemanticsNode().boundsInRoot
        val viewportBoundsBefore = viewport.fetchSemanticsNode().boundsInRoot
        val preview = compose.onNodeWithTag("settings.appearance.live_preview").assertIsDisplayed()
        val previewBoundsBefore = preview.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("settings.appearance.apply_bar").assertIsDisplayed()
        assertTrue(
            "Settings content viewport must begin below the fixed Settings header",
            viewportBoundsBefore.top >= headerBoundsBefore.bottom - 1f
        )
        assertTrue(
            "Theme choices must not be expanded on the Appearance overview",
            compose.onAllNodesWithTag(DirectorXTestTags.SETTINGS_APPEARANCE_THEMES)
                .fetchSemanticsNodes().isEmpty()
        )

        // Exercise scrolling from both the viewport and the customization
        // surface itself. The latter catches regressions where nested controls
        // appear but vertical gestures started over them do not reach the page.
        viewport.performTouchInput { repeat(2) { swipeUp() } }
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_APPEARANCE_CUSTOMIZATION)
            .performScrollTo()
            .performTouchInput { repeat(3) { swipeUp() } }
        compose.waitForIdle()
        val headerBoundsAfter = header.fetchSemanticsNode().boundsInRoot
        val previewBoundsAfter = preview.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Pinned Appearance preview must remain stationary while controls scroll",
            kotlin.math.abs(previewBoundsAfter.top - previewBoundsBefore.top) < 1f &&
                kotlin.math.abs(previewBoundsAfter.bottom - previewBoundsBefore.bottom) < 1f
        )
        assertTrue(
            "Fixed Settings header must not move when Appearance content scrolls",
            kotlin.math.abs(headerBoundsAfter.top - headerBoundsBefore.top) < 1f &&
                kotlin.math.abs(headerBoundsAfter.bottom - headerBoundsBefore.bottom) < 1f
        )
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET)
            .performScrollTo()
            .assertIsDisplayed()

        // Navigating back to App & Preferences must use the same page viewport,
        // rather than leaving a second nested scroll surface behind.
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_BACK).performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_CATEGORY_APP)
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithTag(DirectorXTestTags.SETTINGS_SCROLL_VIEWPORT).assertIsDisplayed()
        assertTrue(
            "Appearance theme choices must be scoped to the Appearance category",
            compose.onAllNodesWithTag(DirectorXTestTags.SETTINGS_APPEARANCE_THEMES)
                .fetchSemanticsNodes().isEmpty()
        )
        compose.onNodeWithText("Default Mode").performScrollTo().assertIsDisplayed()
    }

    private fun capture(name: String) {
        if (System.getProperty("clearcut.visual.capture") != "true") return
        goldenDirectory.mkdirs()
        compose.mainClock.advanceTimeBy(VISUAL_SETTLE_TIME_MS)
        compose.waitForIdle()
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onRoot().captureRoboImage(File(goldenDirectory, name))
    }

    private fun updateAppearance(mode: AppearanceMode) {
        // The repository intentionally normalizes legacy persisted enum names:
        // DARK is retired; both high-contrast choices remain independently persisted.
        // Wait for the public settings value, not the legacy value written to disk.
        // Capture the injected repository before moving DataStore work to IO.
        val repository = compose.activity.settingsRepository
        val expectedMode = when (mode) {
            AppearanceMode.DARK -> AppearanceMode.PRIMARY_BRAND
            else -> mode
        }
        runBlocking(Dispatchers.IO) {
            repository.updateAppearanceMode(mode)
            repository.settings.first { it.appearanceMode == expectedMode }
        }
        compose.waitForIdle()
    }

    private fun seedVisualProject(): String = runBlocking {
        val project = requireNotNull(
            compose.activity.projectDao.getAllProjectsSnapshot().maxByOrNull { it.updatedAt }
        )
        val sourceFile = File(compose.activity.cacheDir, "visual-project.mp4")
        compose.activity.assets.open("qa-timeline-fixture.mp4").use { input ->
            sourceFile.outputStream().use(input::copyTo)
        }
        val sourceUri = Uri.fromFile(sourceFile)
        val updatedProject = project.copy(
            name = VISUAL_PROJECT_NAME,
            durationMs = VISUAL_PROJECT_DURATION_MS,
            thumbnailUri = sourceUri.toString(),
            updatedAt = System.currentTimeMillis(),
        )
        val primaryClip = Clip(
            id = "visual-primary-clip",
            sourceUri = sourceUri,
            sourceDurationMs = VISUAL_PROJECT_DURATION_MS,
            timelineStartMs = 0L,
            name = VISUAL_PROJECT_NAME,
        )
        val overlayClip = Clip(
            id = "visual-overlay-clip",
            sourceUri = sourceUri,
            sourceDurationMs = 18_000L,
            timelineStartMs = 12_000L,
            name = "Summit B-roll",
        )
        val audioClip = Clip(
            id = "visual-audio-clip",
            sourceUri = sourceUri,
            sourceDurationMs = VISUAL_PROJECT_DURATION_MS,
            timelineStartMs = 0L,
            name = "Adventure Theme",
        )
        val state = AutoSaveState(
            projectId = updatedProject.id,
            playheadMs = 18_000L,
            tracks = listOf(
                Track(id = "visual-title-track", type = TrackType.TEXT, index = 0),
                Track(
                    id = "visual-video-track",
                    type = TrackType.VIDEO,
                    index = 1,
                    clips = listOf(primaryClip),
                ),
                Track(
                    id = "visual-overlay-track",
                    type = TrackType.OVERLAY,
                    index = 2,
                    clips = listOf(overlayClip),
                ),
                Track(
                    id = "visual-audio-track",
                    type = TrackType.AUDIO,
                    index = 3,
                    clips = listOf(audioClip),
                ),
            ),
            textOverlays = listOf(
                TextOverlay(
                    id = "visual-title",
                    text = "INTO THE WILD",
                    startTimeMs = 0L,
                    endTimeMs = VISUAL_PROJECT_DURATION_MS,
                    bold = true,
                )
            ),
        )

        compose.activity.projectDao.updateProject(updatedProject)
        assertTrue(
            ProjectAutoSave(compose.activity.applicationContext).saveNow(
                ProjectDocumentApplicator.capture(updatedProject, state)
            )
        )
        updatedProject.id
    }

    private fun waitUntilPanelOpen(panelName: String, timeoutMillis: Long = 10_000L) {
        val panelTag = when (panelName) {
            "EXPORT_SHEET" -> DirectorXTestTags.EXPORT_SHEET
            else -> error("No rendered-surface test tag is registered for panel '$panelName'.")
        }

        // First observe the authoritative state published by EditorScreen. This
        // separates a missed toolbar callback/state transition from a panel-host
        // rendering problem; waiting only for the sheet tag conflates both cases.
        try {
            compose.waitUntil(timeoutMillis) {
                compose.onAllNodesWithTag(DirectorXTestTags.EDITOR_SCREEN)
                    .fetchSemanticsNodes()
                    .lastOrNull()
                    ?.config
                    ?.getOrNull(DirectorXTestTags.OPEN_PANEL_IDS)
                    ?.contains(panelName) == true
            }
        } catch (error: Throwable) {
            val root = compose.onAllNodesWithTag(DirectorXTestTags.EDITOR_SCREEN)
                .fetchSemanticsNodes().lastOrNull()
            val openPanels = root?.config?.getOrNull(DirectorXTestTags.OPEN_PANEL_IDS)
            val exportButtonCount = compose.onAllNodesWithTag(DirectorXTestTags.EDITOR_EXPORT)
                .fetchSemanticsNodes().size
            throw AssertionError(
                "Export toolbar action did not publish panel '$panelName'; " +
                    "editor root count=${compose.onAllNodesWithTag(DirectorXTestTags.EDITOR_SCREEN).fetchSemanticsNodes().size}; " +
                    "observed open panels=$openPanels; export toolbar node count=$exportButtonCount.",
                error
            )
        }

        // State is now confirmed. Allow the panel host's enter transition to
        // compose, then assert the actual user-visible ExportSheet surface.
        compose.mainClock.advanceTimeBy(500L)
        compose.waitForIdle()
        try {
            compose.waitUntil(timeoutMillis) {
                compose.onAllNodesWithTag(panelTag).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag(panelTag).assertIsDisplayed()
        } catch (error: Throwable) {
            val openPanels = compose.onAllNodesWithTag(DirectorXTestTags.EDITOR_SCREEN)
                .fetchSemanticsNodes().lastOrNull()
                ?.config
                ?.getOrNull(DirectorXTestTags.OPEN_PANEL_IDS)
            val sheetNodeCount = compose.onAllNodesWithTag(panelTag).fetchSemanticsNodes().size
            throw AssertionError(
                "Editor state opened panel '$panelName' but its rendered surface did not appear; " +
                    "observed open panels=$openPanels; export sheet node count=$sheetNodeCount.",
                error
            )
        }
    }

    private fun assertNoBlockingProjectRestoreDialog() {
        val blockingDialogTitles = listOf(
            compose.activity.getString(R.string.editor_project_not_found_title),
            compose.activity.getString(R.string.partial_restore_title),
        )
        blockingDialogTitles.forEach { title ->
            assertTrue(
                "Editor project must finish opening without a blocking recovery dialog: $title",
                compose.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty(),
            )
        }
    }

    private fun waitUntilAtLeastOneExists(tag: String, timeoutMillis: Long = 30_000L) {
        try {
            compose.waitUntil(timeoutMillis) {
                compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: Throwable) {
            throw AssertionError("Timed out waiting for Compose test tag '$tag' to appear.", error)
        }
    }

    private fun waitUntilNoExists(tag: String, timeoutMillis: Long = 10_000L) {
        try {
            compose.waitUntil(timeoutMillis) {
                compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
            }
        } catch (error: Exception) {
            throw AssertionError("Timed out waiting for Compose test tag '$tag' to disappear.", error)
        }
    }

    private fun waitUntilTextExists(text: String, timeoutMillis: Long = 10_000L) {
        try {
            compose.waitUntil(timeoutMillis) {
                compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: Exception) {
            throw AssertionError("Timed out waiting for Compose text '$text' to appear.", error)
        }
    }

    private fun dismissFixtureMediaWarningIfPresent() {
        val managerAppeared = runCatching {
            compose.waitUntil(2_500L) {
                compose.onAllNodesWithTag(DirectorXTestTags.MEDIA_MANAGER_PANEL)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            true
        }.getOrDefault(false)

        if (managerAppeared) {
            compose.onNodeWithTag(DirectorXTestTags.MEDIA_MANAGER_CLOSE).performClick()
            waitUntilNoExists(DirectorXTestTags.MEDIA_MANAGER_PANEL)
        }

        compose.waitUntil(6_000L) {
            compose.onAllNodesWithText("Preview couldn't decode", substring = true)
                .fetchSemanticsNodes()
                .isEmpty()
        }
    }

    private fun dismissTutorialIfPresent() {
        runCatching {
            compose.waitUntil(1_200L) {
                compose.onAllNodesWithTag(DirectorXTestTags.TUTORIAL_SKIP)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
        }
        if (compose.onAllNodesWithTag(DirectorXTestTags.TUTORIAL_SKIP)
                .fetchSemanticsNodes()
                .isNotEmpty()
        ) {
            compose.onNodeWithTag(DirectorXTestTags.TUTORIAL_SKIP).performClick()
        }
    }

    private companion object {
        const val VISUAL_PROJECT_NAME = "Mountain Story"
        const val VISUAL_PROJECT_DURATION_MS = 42_000L
        const val VISUAL_SETTLE_TIME_MS = 1_000L
    }
}
