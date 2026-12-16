package com.directorx.editor

import android.content.Intent
import android.view.ViewConfiguration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.FileProvider
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.directorx.editor.engine.AutoSaveState
import com.directorx.editor.engine.ProjectAutoSave
import com.directorx.editor.engine.db.ProjectDatabase
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Project
import com.directorx.editor.model.TrackType
import com.directorx.editor.ui.DirectorXTestTags
import com.directorx.editor.ui.editor.PanelId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import java.io.File

/**
 * Opens a QA-only project holding the three-second fixture clip through the normal
 * share path, reads what the editor saved back from the autosave store, and reads the
 * undo stack through the editor's own Version history panel. Everything it writes is
 * scoped to the QA application id and to projects named after [fixtureName].
 */
internal class QaEditorHarness(
    private val compose: AndroidComposeTestRule<*, MainActivity>,
    private val fixtureName: String,
) {
    val targetContext
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var database: ProjectDatabase
    private lateinit var autoSave: ProjectAutoSave
    private var projectId: String? = null
    private var fixtureFile: File? = null

    val density: Float
        get() = targetContext.resources.displayMetrics.density

    val touchSlopPx: Float
        get() = ViewConfiguration.get(compose.activity).scaledTouchSlop.toFloat()

    fun setUp() {
        assertTrue("QA editor tests must run against the QA build type", BuildConfig.QA_TIMELINE_HARNESS_ENABLED)
        assertTrue(
            "QA editor tests must never target release storage",
            targetContext.packageName.endsWith(QA_APPLICATION_SUFFIX),
        )
        database = Room.databaseBuilder(targetContext, ProjectDatabase::class.java, PROJECT_DATABASE_NAME)
            .setDriver(AndroidSQLiteDriver())
            .addMigrations(*ProjectDatabase.ALL_MIGRATIONS)
            .build()
        autoSave = ProjectAutoSave(targetContext)
        cleanupNamedProjects()
    }

    fun tearDown() {
        runCatching { cleanupNamedProjects() }
        fixtureFile?.delete()
        if (::database.isInitialized) database.close()
    }

    /** Imports the fixture, waits for the editor, and returns its single video clip. */
    fun importFixture(): Clip {
        val destination = File(targetContext.filesDir, "archives/$fixtureName/$fixtureName.mp4")
        destination.parentFile?.mkdirs()
        targetContext.assets.open(QA_FIXTURE_ASSET).use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        }
        fixtureFile = destination
        val uri = FileProvider.getUriForFile(targetContext, "${targetContext.packageName}.fileprovider", destination)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setClass(targetContext, MainActivity::class.java)
        }
        val launchIntent = compose.activity.intent
        compose.activity.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, intent)
            // ActivityScenario follows the activity by the intent it launched with. The
            // app keeps the shared intent through setIntent, so hand the launch intent
            // back once the import has been taken in, or the scenario never sees it end.
            compose.activity.intent = launchIntent
        }
        compose.waitForIdle()
        waitForTag(DirectorXTestTags.EDITOR_SCREEN)
        dismissTutorialIfPresent()
        projectId = awaitProject().id
        val clip = videoClips(awaitState { videoClips(it).size == 1 }).single()
        waitForTag(DirectorXTestTags.TIMELINE_CLIP_PREFIX + clip.id)
        compose.waitForIdle()
        return clip
    }

    fun awaitState(predicate: (AutoSaveState) -> Boolean): AutoSaveState {
        val id = requireNotNull(projectId)
        var found: AutoSaveState? = null
        compose.waitUntil(timeoutMillis = 30_000L) {
            found = runBlocking { autoSave.loadRecoveryData(id) }?.takeIf(predicate)
            found != null
        }
        return requireNotNull(found)
    }

    fun awaitClip(clipId: String, predicate: (Clip) -> Boolean): Clip =
        videoClips(awaitState { state -> videoClips(state).any { it.id == clipId && predicate(it) } })
            .first { it.id == clipId }

    fun videoClips(state: AutoSaveState): List<Clip> = state.tracks
        .filter { it.type == TrackType.VIDEO }
        .flatMap { it.clips }

    fun waitForSelectedClip(clipId: String) {
        val tag = DirectorXTestTags.TIMELINE_CLIP_PREFIX + clipId
        compose.waitUntil(timeoutMillis = 5_000L) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().any { node ->
                node.config.getOrNull(SemanticsProperties.Selected) == true
            }
        }
    }

    fun clipNode(clip: Clip): SemanticsNode =
        compose.onNodeWithTag(DirectorXTestTags.TIMELINE_CLIP_PREFIX + clip.id).fetchSemanticsNode()

    /**
     * Pixels per millisecond the timeline is drawn at, read off the clip block: the
     * block is the clip's duration at that scale less its 1dp inset on each side.
     */
    fun pixelsPerMs(clip: Clip, node: SemanticsNode = clipNode(clip)): Float =
        (node.size.width + 2f * density) / clip.durationMs

    /** Runs touch input in root coordinates, so a gesture can start anywhere on the editor. */
    fun touchInRoot(block: TouchInjectionScope.(toLocal: (Offset) -> Offset) -> Unit) {
        val screen = compose.onNodeWithTag(DirectorXTestTags.EDITOR_SCREEN)
        val origin = screen.fetchSemanticsNode().positionInRoot
        screen.performTouchInput { block { point -> point - origin } }
        compose.waitForIdle()
    }

    /** One finger down at [from], a steady move to [to] in [steps] events, then up. */
    fun dragInRoot(from: Offset, to: Offset, steps: Int = 16) = touchInRoot { toLocal ->
        down(toLocal(from))
        for (step in 1..steps) {
            moveTo(toLocal(from + (to - from) * (step / steps.toFloat())))
            advanceEventTime(16L)
        }
        up()
    }

    /**
     * The undo stack, newest first, as the Version history panel lists it. The menu item
     * only exists once there is something to undo, so a missing item reads as empty.
     */
    fun undoHistory(): List<String> {
        compose.onNodeWithTag(DirectorXTestTags.EDITOR_OVERFLOW).performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(DirectorXTestTags.EDITOR_VERSION_HISTORY).fetchSemanticsNodes().isEmpty()) {
            // Dismiss the Compose DropdownMenu through its own anchor. Espresso.pressBack()
            // may select the popup's unfocused Android sub-window on API 35 emulators.
            compose.onNodeWithTag(DirectorXTestTags.EDITOR_OVERFLOW).performClick()
            compose.waitForIdle()
            return emptyList()
        }
        compose.onNodeWithTag(DirectorXTestTags.EDITOR_VERSION_HISTORY).performClick()
        compose.waitForIdle()
        // A freshly imported fixture may not create an undo entry. The panel can
        // still open successfully, so treat an empty entry list as an empty
        // history instead of waiting for a row that cannot exist.
        val descriptions = compose
            .onAllNodesWithTag(DirectorXTestTags.UNDO_HISTORY_ENTRY_DESCRIPTION, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
            }
        // Invoke the accessible close action rather than a raw coordinate tap;
        // compact layouts and animated panel offsets can otherwise miss the target.
        compose.onNodeWithTag(DirectorXTestTags.UNDO_HISTORY_CLOSE).performClick()
        compose.mainClock.advanceTimeBy(500L)
        compose.waitForIdle()
        // The close action is primary. On API 35/36 managed emulators the
        // bottom-sheet's close semantics can be delivered while the predictive
        // back owner still retains the panel during its exit transition. If the
        // panel remains open after that transition, use the editor's own back
        // dismissal path rather than allowing test cleanup to hang.
        fun undoHistoryPanelOpen(): Boolean {
            val editorRoots = compose.onAllNodesWithTag(DirectorXTestTags.EDITOR_SCREEN)
                .fetchSemanticsNodes()
            val activeRoot = editorRoots.lastOrNull() ?: return false
            val openPanels = activeRoot.config
                .getOrNull(DirectorXTestTags.OPEN_PANEL_IDS)
                .orEmpty()
            return PanelId.UNDO_HISTORY.name in openPanels
        }
        // A close tap can be consumed by the bottom-sheet exit transition on
        // API 35/36 while the editor panel state remains open. Use the editor's
        // own back-dismissal route as a deterministic fallback, then assert the
        // source-of-truth panel state actually closes.
        if (undoHistoryPanelOpen()) {
            compose.activity.runOnUiThread {
                compose.activity.onBackPressedDispatcher.onBackPressed()
            }
            compose.mainClock.advanceTimeBy(500L)
            compose.waitForIdle()
        }
        // Read the last (active) editor root. During NavHost transitions an
        // outgoing root can remain in the semantics tree with stale panel state.
        compose.waitUntil(timeoutMillis = 10_000L) { !undoHistoryPanelOpen() }
        compose.waitForIdle()
        return descriptions
    }


    fun waitForTag(tag: String, timeoutMillis: Long = 30_000L) {
        compose.waitUntil(timeoutMillis) {
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun dismissTutorialIfPresent() {
        runCatching {
            compose.waitUntil(timeoutMillis = 2_000L) {
                compose.onAllNodesWithTag(DirectorXTestTags.TUTORIAL_SKIP).fetchSemanticsNodes().isNotEmpty()
            }
        }
        if (compose.onAllNodesWithTag(DirectorXTestTags.TUTORIAL_SKIP).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag(DirectorXTestTags.TUTORIAL_SKIP).performClick()
        }
    }

    private fun awaitProject(): Project {
        var found: Project? = null
        compose.waitUntil(timeoutMillis = 30_000L) {
            found = runBlocking {
                database.projectDao().getAllProjectsSnapshot()
                    .filter { it.name == fixtureName }
                    .maxByOrNull(Project::updatedAt)
            }
            found != null
        }
        return requireNotNull(found)
    }

    private fun cleanupNamedProjects() {
        if (!targetContext.packageName.endsWith(QA_APPLICATION_SUFFIX)) return
        val projects = runBlocking {
            database.projectDao().getAllProjectsSnapshot() + database.projectDao().getTrashedProjects().first()
        }
        projects.filter { it.name == fixtureName }.forEach { project ->
            val state = runBlocking { autoSave.loadRecoveryData(project.id) }
            val sourceUris = state?.tracks?.flatMap { it.clips }?.map { it.sourceUri }.orEmpty()
            runBlocking { autoSave.clearRecoveryData(project.id) }
            runBlocking { database.projectDao().deleteById(project.id) }
            sourceUris.forEach(::deleteManagedMediaIfOwned)
        }
    }

    private fun deleteManagedMediaIfOwned(uri: android.net.Uri) {
        if (uri.scheme != "file") return
        val file = runCatching { File(requireNotNull(uri.path)).canonicalFile }.getOrNull() ?: return
        val root = runCatching { File(targetContext.filesDir, "media/imports").canonicalFile }.getOrNull() ?: return
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile) return
        file.delete()
        File(file.parentFile, "${file.name}.asset.json").delete()
    }

    private companion object {
        const val QA_APPLICATION_SUFFIX = ".qa"
        const val PROJECT_DATABASE_NAME = "directorx.db"
        const val QA_FIXTURE_ASSET = "qa-timeline-fixture.mp4"
    }
}
