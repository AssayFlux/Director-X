package com.directorx.editor.ui.editor

object PreviewFirstEditorLayoutPolicy {
    private const val MIN_TIMELINE_LAYOUT_HEIGHT_DP = 240
    data class Decision(
        val previewCritical: Boolean,
        val lockBottomToolArea: Boolean,
        val bottomToolRailHeightDp: Int,
        val previewMinHeightDp: Int,
        val timelineMinHeightDp: Int,
        val timelineMaxHeightDp: Int
    )

    private val previewCriticalPanels = setOf(
        PanelId.TRANSFORM,
        PanelId.CROP,
        PanelId.COLOR_GRADING,
        PanelId.KEYFRAME_EDITOR,
        PanelId.SPEED_CURVE,
        PanelId.MASK_EDITOR,
        PanelId.BLEND_MODE,
        PanelId.PIP_PRESETS,
        PanelId.CHROMA_KEY,
        PanelId.CAPTION_EDITOR,
        PanelId.SMART_REFRAME,
        PanelId.SPEED_PRESETS
    )

    fun isPreviewCriticalPanel(panel: PanelId): Boolean = panel in previewCriticalPanels

    fun decide(
        paneMode: AdaptiveEditorLayoutPolicy.PaneMode,
        screenHeightDp: Int,
        compactEditorHeight: Boolean,
        clipSelected: Boolean,
        currentTool: EditorTool,
        openPanels: Set<PanelId>,
        selectedEffectActive: Boolean,
        bottomToolPanelExpanded: Boolean,
        timelineEditGestureActive: Boolean,
        fontScale: Float = 1f
    ): Decision {
        val previewCritical = clipSelected && (
            timelineEditGestureActive ||
                currentTool in previewCriticalTools ||
                openPanels.any(::isPreviewCriticalPanel) ||
                selectedEffectActive
            )
        val singlePane = paneMode == AdaptiveEditorLayoutPolicy.PaneMode.SINGLE_PANE
        // Preview-critical tools do not make the navigation rail unavailable by
        // themselves. Keep Edit/More accessible until an active gesture or modal
        // preview-critical panel/effect actually needs the extra preview space.
        val lockBottomToolArea = singlePane && clipSelected && (
            timelineEditGestureActive ||
                openPanels.any(::isPreviewCriticalPanel) ||
                selectedEffectActive
            )
        val effectiveBottomExpanded = bottomToolPanelExpanded && !lockBottomToolArea
        val bottomToolRailHeightDp = if (effectiveBottomExpanded) 126 else 64
        val previewMinHeightDp = previewMinHeightDp(
            paneMode = paneMode,
            screenHeightDp = screenHeightDp,
            compactEditorHeight = compactEditorHeight,
            clipSelected = clipSelected,
            previewCritical = previewCritical
        )
        // Timeline chrome contains a summary row, a separate 48dp action row,
        // ruler and track controls. Never squeeze that stack into a sub-240dp
        // viewport: on short screens EditorScreen switches to outer scrolling.
        // The resizable workspace is the area between the editor toolbar and
        // bottom tool rail, excluding the dedicated 40dp resize grip. Cap the
        // timeline at two-thirds of that workspace while preserving the
        // preview's minimum height. Short windows retain the minimum timeline
        // viewport and use the existing outer-scroll fallback instead.
        val timelineWorkspaceHeight = (
            screenHeightDp - 64 - bottomToolRailHeightDp - 40
        ).coerceAtLeast(0)
        val timelineBudget = (
            timelineWorkspaceHeight - previewMinHeightDp
        ).coerceAtLeast(MIN_TIMELINE_LAYOUT_HEIGHT_DP)
        val timelineRange = timelineRangeDp(
            paneMode = paneMode,
            compactEditorHeight = compactEditorHeight,
            clipSelected = clipSelected,
            previewCritical = previewCritical,
            bottomToolExpanded = effectiveBottomExpanded
        )
        val timelineMin = maxOf(timelineRange.first, MIN_TIMELINE_LAYOUT_HEIGHT_DP)
            .coerceAtMost(timelineBudget)
        val twoThirdsWorkspace = timelineWorkspaceHeight * 2 / 3
        val previewPreservingMaximum = timelineWorkspaceHeight - previewMinHeightDp
        val timelineMax = maxOf(
            timelineMin,
            minOf(timelineBudget, twoThirdsWorkspace, previewPreservingMaximum)
        )
        return Decision(
            previewCritical = previewCritical,
            lockBottomToolArea = lockBottomToolArea,
            bottomToolRailHeightDp = bottomToolRailHeightDp,
            previewMinHeightDp = previewMinHeightDp,
            timelineMinHeightDp = timelineMin,
            timelineMaxHeightDp = timelineMax
        )
    }

    private fun previewMinHeightDp(
        paneMode: AdaptiveEditorLayoutPolicy.PaneMode,
        screenHeightDp: Int,
        compactEditorHeight: Boolean,
        clipSelected: Boolean,
        previewCritical: Boolean
    ): Int {
        return when (paneMode) {
            AdaptiveEditorLayoutPolicy.PaneMode.TABLETOP_SPLIT -> 240
            AdaptiveEditorLayoutPolicy.PaneMode.THREE_PANE -> 220
            AdaptiveEditorLayoutPolicy.PaneMode.TWO_PANE -> 200
            AdaptiveEditorLayoutPolicy.PaneMode.SINGLE_PANE -> when {
                previewCritical && screenHeightDp < 560 -> 200
                previewCritical && screenHeightDp < 720 -> 232
                previewCritical -> 280
                clipSelected && compactEditorHeight -> 210
                clipSelected -> 230
                else -> 180
            }
        }
    }

    private fun timelineRangeDp(
        paneMode: AdaptiveEditorLayoutPolicy.PaneMode,
        compactEditorHeight: Boolean,
        clipSelected: Boolean,
        previewCritical: Boolean,
        bottomToolExpanded: Boolean
    ): Pair<Int, Int> {
        return when (paneMode) {
            AdaptiveEditorLayoutPolicy.PaneMode.TABLETOP_SPLIT -> 280 to 380
            AdaptiveEditorLayoutPolicy.PaneMode.THREE_PANE -> 280 to 420
            AdaptiveEditorLayoutPolicy.PaneMode.TWO_PANE -> 252 to 360
            AdaptiveEditorLayoutPolicy.PaneMode.SINGLE_PANE -> when {
                previewCritical && compactEditorHeight -> 200 to 260
                previewCritical -> 220 to 300
                clipSelected && bottomToolExpanded -> 220 to 260
                clipSelected && compactEditorHeight -> 220 to 280
                clipSelected -> 280 to 390
                else -> 240 to 330
            }
        }
    }

    private val previewCriticalTools = setOf(
        EditorTool.TRIM,
        EditorTool.SPLIT,
        EditorTool.SPEED,
        EditorTool.TRANSFORM,
        EditorTool.CROP
    )
}
