package com.directorx.editor.ui.editor

import com.directorx.editor.ui.theme.DirectorXAccents
import com.directorx.editor.ui.theme.LocalDirectorXColors
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.directorx.editor.ui.DirectorXTestTags
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.directorx.editor.R
import com.directorx.editor.model.Keyframe
import com.directorx.editor.model.KeyframeInterpolation
import com.directorx.editor.model.KeyframeProperty
import java.util.Locale

private val CORE_KEYFRAME_PROPERTIES = listOf(
    KeyframeProperty.POSITION_X,
    KeyframeProperty.POSITION_Y,
    KeyframeProperty.SCALE_X,
    KeyframeProperty.SCALE_Y,
    KeyframeProperty.ROTATION,
    KeyframeProperty.OPACITY,
    KeyframeProperty.VOLUME
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyframeCurveEditor(
    keyframes: List<Keyframe>,
    clipDurationMs: Long,
    playheadMs: Long,
    activeProperties: Set<KeyframeProperty>,
    onKeyframesChanged: (List<Keyframe>) -> Unit,
    onPropertyToggled: (KeyframeProperty) -> Unit,
    onAddKeyframe: (KeyframeProperty, Long, Float) -> Unit,
    onDeleteKeyframe: (Keyframe) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    // Gesture-scoped drag commit: started captures one undo entry, dragged
    // updates state only, ended persists once. Defaults preserve the
    // one-shot behavior for callers that don't wire them.
    onKeyframeDragStarted: () -> Unit = {},
    onKeyframesDragged: (List<Keyframe>) -> Unit = onKeyframesChanged,
    onKeyframeDragEnded: () -> Unit = {}
) {
    val semanticColors = LocalDirectorXColors.current
    // Resolve appearance-specific colors during composition so draw callbacks
    // only capture immutable Color values and never read CompositionLocals.
    val propertyColors = mapOf(
        KeyframeProperty.POSITION_X to DirectorXAccents.Red,
        KeyframeProperty.POSITION_Y to DirectorXAccents.Green,
        KeyframeProperty.SCALE_X to DirectorXAccents.Blue,
        KeyframeProperty.SCALE_Y to DirectorXAccents.Teal,
        KeyframeProperty.ROTATION to DirectorXAccents.Yellow,
        KeyframeProperty.OPACITY to DirectorXAccents.Mauve,
        KeyframeProperty.VOLUME to DirectorXAccents.Peach,
        KeyframeProperty.ANCHOR_X to DirectorXAccents.Red.copy(alpha = 0.5f),
        KeyframeProperty.ANCHOR_Y to DirectorXAccents.Green.copy(alpha = 0.5f),
        KeyframeProperty.MASK_FEATHER to DirectorXAccents.Teal.copy(alpha = 0.5f),
        KeyframeProperty.MASK_EXPANSION to DirectorXAccents.Blue.copy(alpha = 0.5f),
        KeyframeProperty.MASK_OPACITY to DirectorXAccents.Mauve.copy(alpha = 0.5f),
    )
    var selectedKeyframe by remember { mutableStateOf<Keyframe?>(null) }
    var showPresets by remember { mutableStateOf(false) }

    LaunchedEffect(keyframes) {
        selectedKeyframe = selectedKeyframe?.takeIf { current ->
            keyframes.any { it == current }
        }
    }

    val currentSelection = selectedKeyframe
    val selectionAccent = selectedKeyframe?.let { propertyColors[it.property] } ?: DirectorXAccents.Mauve
    val activeKeyframeCount = keyframes.count { it.property in activeProperties }
    val summaryBody = when {
        activeProperties.isEmpty() -> stringResource(R.string.panel_keyframes_summary_empty)
        currentSelection != null -> stringResource(
            R.string.panel_keyframes_summary_selected,
            currentSelection.property.displayLabel()
        )
        else -> stringResource(R.string.panel_keyframes_summary_ready)
    }

    PremiumEditorPanel(
        title = stringResource(R.string.panel_keyframes_title),
        subtitle = stringResource(R.string.panel_keyframes_subtitle),
        icon = Icons.Default.Tune,
        accent = selectionAccent,
        onClose = onClose,
        modifier = modifier,
        scrollable = true,
        closeContentDescription = stringResource(R.string.panel_keyframes_close_cd),
        closeButtonTestTag = DirectorXTestTags.KEYFRAME_EDITOR_CLOSE,
        headerActions = {
            androidx.compose.foundation.layout.Box {
                PremiumPanelIconButton(
                    icon = Icons.Default.AutoAwesome,
                    contentDescription = stringResource(R.string.cd_keyframe_presets),
                    onClick = { showPresets = true },
                    tint = DirectorXAccents.Yellow
                )
                DropdownMenu(
                    expanded = showPresets,
                    onDismissRequest = { showPresets = false }
                ) {
                    // Grouped presets — Cinematic (subtle motion), Fades (opacity), Emphasis
                    // (punch/attention). Groups are ordered from most-used to most-niche.
                    val applyPreset: (String) -> Unit = { id ->
                        val preset = when (id) {
                            "kenburns" -> com.directorx.editor.engine.KeyframeEngine.createKenBurnsKeyframes(clipDurationMs)
                            "fadein" -> com.directorx.editor.engine.KeyframeEngine.createFadeIn()
                            "fadeout" -> com.directorx.editor.engine.KeyframeEngine.createFadeOut(clipDurationMs)
                            "pulse" -> com.directorx.editor.engine.KeyframeEngine.createPulse(clipDurationMs)
                            "shake" -> com.directorx.editor.engine.KeyframeEngine.createShake(clipDurationMs)
                            "drift" -> com.directorx.editor.engine.KeyframeEngine.createDrift(clipDurationMs)
                            "spin" -> com.directorx.editor.engine.KeyframeEngine.createSpin360(clipDurationMs)
                            "zoominout" -> com.directorx.editor.engine.KeyframeEngine.createZoomInOut(clipDurationMs)
                            else -> emptyList()
                        }
                        onKeyframesChanged(keyframes + preset)
                        showPresets = false
                    }

                    Text(
                        text = stringResource(R.string.keyframe_preset_group_cinematic),
                        color = semanticColors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    listOf(
                        stringResource(R.string.keyframe_preset_ken_burns) to "kenburns",
                        stringResource(R.string.keyframe_preset_drift) to "drift",
                        stringResource(R.string.keyframe_preset_zoom) to "zoominout"
                    ).forEach { (label, id) ->
                        DropdownMenuItem(text = { Text(text = label) }, onClick = { applyPreset(id) })
                    }

                    androidx.compose.material3.HorizontalDivider(color = semanticColors.cardStroke.copy(alpha = 0.4f))
                    Text(
                        text = stringResource(R.string.keyframe_preset_group_fades),
                        color = semanticColors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    listOf(
                        stringResource(R.string.keyframe_preset_fade_in) to "fadein",
                        stringResource(R.string.keyframe_preset_fade_out) to "fadeout"
                    ).forEach { (label, id) ->
                        DropdownMenuItem(text = { Text(text = label) }, onClick = { applyPreset(id) })
                    }

                    androidx.compose.material3.HorizontalDivider(color = semanticColors.cardStroke.copy(alpha = 0.4f))
                    Text(
                        text = stringResource(R.string.keyframe_preset_group_emphasis),
                        color = semanticColors.subtext,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    listOf(
                        stringResource(R.string.keyframe_preset_pulse) to "pulse",
                        stringResource(R.string.keyframe_preset_shake) to "shake",
                        stringResource(R.string.keyframe_preset_spin) to "spin"
                    ).forEach { (label, id) ->
                        DropdownMenuItem(text = { Text(text = label) }, onClick = { applyPreset(id) })
                    }
                }
            }
        }
    ) {
        PremiumPanelCard(accent = selectionAccent) {
            Text(
                text = stringResource(R.string.panel_keyframes_summary_title),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = summaryBody,
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PremiumPanelPill(
                    text = pluralStringResource(
                        R.plurals.panel_keyframes_curves,
                        activeProperties.size,
                        activeProperties.size
                    ),
                    accent = selectionAccent
                )
                PremiumPanelPill(
                    text = pluralStringResource(
                        R.plurals.panel_keyframes_keys,
                        activeKeyframeCount,
                        activeKeyframeCount
                    ),
                    accent = DirectorXAccents.Sky
                )
                PremiumPanelPill(
                    text = stringResource(
                        R.string.panel_keyframes_playhead_format,
                        formatEditorTimestamp(playheadMs)
                    ),
                    accent = DirectorXAccents.Blue
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PremiumPanelCard(accent = DirectorXAccents.Sapphire) {
            Text(
                text = stringResource(R.string.panel_keyframes_properties_title),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (activeProperties.isEmpty()) {
                    stringResource(R.string.panel_keyframes_properties_empty)
                } else {
                    stringResource(R.string.panel_keyframes_properties_description)
                },
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CORE_KEYFRAME_PROPERTIES.forEach { property ->
                    val isActive = property in activeProperties
                    val chipAccent = propertyColors[property] ?: semanticColors.text
                    FilterChip(
                        selected = isActive,
                        onClick = { onPropertyToggled(property) },
                        label = {
                            Text(
                                text = property.displayLabel(),
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipAccent.copy(alpha = 0.18f),
                            selectedLabelColor = chipAccent,
                            labelColor = semanticColors.subtext
                        ),
                        leadingIcon = if (isActive) {
                            {
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(chipAccent, CircleShape)
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.testTag(
                            DirectorXTestTags.KEYFRAME_PROPERTY_PREFIX + property.name.lowercase(Locale.ROOT)
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PremiumPanelCard(accent = DirectorXAccents.Blue) {
            Text(
                text = stringResource(R.string.panel_keyframes_curve_title),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (activeProperties.isEmpty()) {
                    stringResource(R.string.panel_keyframes_curve_description_empty)
                } else {
                    stringResource(R.string.panel_keyframes_curve_description)
                },
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium
            )
            if (clipDurationMs > 0L) {
                CurveCanvas(
                    keyframes = keyframes,
                    clipDurationMs = clipDurationMs,
                    playheadMs = playheadMs,
                    activeProperties = activeProperties,
                    propertyColors = propertyColors,
                    selectedKeyframe = selectedKeyframe,
                    onKeyframeSelected = { selectedKeyframe = it },
                    onKeyframeMoved = { keyframe, newTime, newValue ->
                        val updated = keyframes.toMutableList()
                        val index = updated.indexOf(keyframe)
                        if (index >= 0) {
                            val moved = keyframe.copy(
                                timeOffsetMs = newTime.coerceIn(0L, clipDurationMs),
                                value = newValue
                            )
                            updated[index] = moved
                            // Keep selection tracking the moved keyframe —
                            // Keyframe has no id, so the stale pre-move value
                            // would otherwise be pruned on the next list emit
                            // and the drag would deselect itself.
                            selectedKeyframe = moved
                            onKeyframesDragged(updated)
                        }
                    },
                    onDragStarted = onKeyframeDragStarted,
                    onDragEnded = onKeyframeDragEnded,
                    onAddKeyframe = onAddKeyframe,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                        .background(semanticColors.surfaceLow, RoundedCornerShape(12.dp))
                        .padding(8.dp)
                )
            } else {
                Text(
                    text = stringResource(R.string.panel_keyframes_curve_unavailable),
                    color = semanticColors.subtext,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PremiumPanelCard(accent = selectionAccent) {
            if (currentSelection == null) {
                Text(
                    text = stringResource(R.string.panel_keyframes_selection_empty_title),
                    color = semanticColors.text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.panel_keyframes_selection_empty_body),
                    color = semanticColors.subtext,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                val keyframe = currentSelection
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.panel_keyframes_selection_title),
                            color = semanticColors.text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.panel_keyframes_selection_description),
                            color = semanticColors.subtext,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    PremiumPanelIconButton(
                        icon = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.cd_keyframe_delete),
                        onClick = {
                            onDeleteKeyframe(keyframe)
                            selectedKeyframe = null
                        },
                        tint = DirectorXAccents.Red
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PremiumPanelPill(
                        text = stringResource(
                            R.string.panel_keyframes_value_format,
                            formatKeyframeValue(keyframe.value)
                        ),
                        accent = propertyColors[keyframe.property] ?: selectionAccent
                    )
                    PremiumPanelPill(
                        text = stringResource(
                            R.string.panel_keyframes_time_format,
                            formatEditorTimestamp(keyframe.timeOffsetMs)
                        ),
                        accent = DirectorXAccents.Sky
                    )
                    PremiumPanelPill(
                        text = stringResource(
                            R.string.panel_keyframes_interpolation_format,
                            keyframe.interpolation.displayLabel()
                        ),
                        accent = DirectorXAccents.Pink
                    )
                }

                Text(
                    text = keyframe.property.displayLabel(),
                    color = propertyColors[keyframe.property] ?: semanticColors.text,
                    style = MaterialTheme.typography.labelLarge
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KeyframeInterpolation.entries.forEach { interpolation ->
                        val isSelected = interpolation == keyframe.interpolation
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val updated = keyframes.toMutableList()
                                val index = updated.indexOf(keyframe)
                                if (index >= 0) {
                                    updated[index] = keyframe.copy(interpolation = interpolation)
                                    onKeyframesChanged(updated)
                                    selectedKeyframe = updated[index]
                                }
                            },
                            label = {
                                Text(
                                    text = interpolation.displayLabel(),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = selectionAccent.copy(alpha = 0.18f),
                                selectedLabelColor = selectionAccent,
                                labelColor = semanticColors.subtext
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    var timeText by remember(keyframe.timeOffsetMs) {
                        mutableStateOf(formatEditorDecimal(keyframe.timeOffsetMs / 1000.0, 3))
                    }
                    val range = getPropertyRange(keyframe.property)
                    var valueText by remember(keyframe.value) {
                        mutableStateOf(formatKeyframeValue(keyframe.value))
                    }

                    androidx.compose.material3.OutlinedTextField(
                        value = timeText,
                        onValueChange = { newText ->
                            timeText = newText
                            val seconds = parseEditorDecimal(newText) ?: return@OutlinedTextField
                            val newTimeMs = (seconds * 1000).toLong().coerceIn(0L, clipDurationMs)
                            val updated = keyframes.toMutableList()
                            val index = updated.indexOf(keyframe)
                            if (index >= 0) {
                                updated[index] = keyframe.copy(timeOffsetMs = newTimeMs)
                                onKeyframesChanged(updated)
                                selectedKeyframe = updated[index]
                            }
                        },
                        label = { Text(stringResource(R.string.keyframe_time_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = semanticColors.text,
                            unfocusedTextColor = semanticColors.text,
                            focusedBorderColor = DirectorXAccents.Sky,
                            unfocusedBorderColor = semanticColors.surface,
                            focusedLabelColor = DirectorXAccents.Sky,
                            unfocusedLabelColor = semanticColors.subtext,
                            cursorColor = DirectorXAccents.Sky
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium
                    )

                    androidx.compose.material3.OutlinedTextField(
                        value = valueText,
                        onValueChange = { newText ->
                            valueText = newText
                            val newValue = parseEditorDecimal(newText)?.toFloat() ?: return@OutlinedTextField
                            val clamped = newValue.coerceIn(range.first, range.second)
                            val updated = keyframes.toMutableList()
                            val index = updated.indexOf(keyframe)
                            if (index >= 0) {
                                updated[index] = keyframe.copy(value = clamped)
                                onKeyframesChanged(updated)
                                selectedKeyframe = updated[index]
                            }
                        },
                        label = { Text(stringResource(R.string.keyframe_value_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = semanticColors.text,
                            unfocusedTextColor = semanticColors.text,
                            focusedBorderColor = propertyColors[keyframe.property] ?: selectionAccent,
                            unfocusedBorderColor = semanticColors.surface,
                            focusedLabelColor = propertyColors[keyframe.property] ?: selectionAccent,
                            unfocusedLabelColor = semanticColors.subtext,
                            cursorColor = propertyColors[keyframe.property] ?: selectionAccent
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
internal fun CurveCanvas(
    keyframes: List<Keyframe>,
    clipDurationMs: Long,
    playheadMs: Long,
    activeProperties: Set<KeyframeProperty>,
    propertyColors: Map<KeyframeProperty, Color> = emptyMap(),
    selectedKeyframe: Keyframe?,
    onKeyframeSelected: (Keyframe?) -> Unit,
    onKeyframeMoved: (Keyframe, Long, Float) -> Unit,
    onAddKeyframe: (KeyframeProperty, Long, Float) -> Unit,
    modifier: Modifier = Modifier,
    onDragStarted: () -> Unit = {},
    onDragEnded: () -> Unit = {}
) {
    val semanticColors = LocalDirectorXColors.current
    val keyframeHitRadiusPx = with(LocalDensity.current) { 24.dp.toPx() }
    if (clipDurationMs <= 0L) return

    // pointerInput must NOT key on the state the gesture mutates: every move
    // recomposes with a new keyframes list, which would cancel and relaunch
    // the gesture coroutine mid-drag (the relaunched detector then waits for
    // a new press that never comes). Same idiom as SpeedCurveCanvas.
    val currentKeyframes by rememberUpdatedState(keyframes)
    val currentActiveProperties by rememberUpdatedState(activeProperties)
    val currentSelectedKeyframe by rememberUpdatedState(selectedKeyframe)
    val currentOnKeyframeSelected by rememberUpdatedState(onKeyframeSelected)
    val currentOnKeyframeMoved by rememberUpdatedState(onKeyframeMoved)
    val currentOnAddKeyframe by rememberUpdatedState(onAddKeyframe)
    val currentOnDragStarted by rememberUpdatedState(onDragStarted)
    val currentOnDragEnded by rememberUpdatedState(onDragEnded)

    fun androidx.compose.ui.input.pointer.PointerInputScope.hitTestKeyframe(
        offset: Offset
    ): Keyframe? {
        val hitRadius = keyframeHitRadiusPx
        var nearest: Keyframe? = null
        var nearestDistance = Float.MAX_VALUE
        for (keyframe in currentKeyframes) {
            if (keyframe.property !in currentActiveProperties) continue
            val x = (keyframe.timeOffsetMs.toFloat() / clipDurationMs) * size.width
            val range = getPropertyRange(keyframe.property)
            val y = (1f - (keyframe.value - range.first) / (range.second - range.first)) * size.height
            val distance = kotlin.math.sqrt(
                (offset.x - x) * (offset.x - x) + (offset.y - y) * (offset.y - y)
            )
            if (distance < hitRadius && distance < nearestDistance) {
                nearest = keyframe
                nearestDistance = distance
            }
        }
        return nearest
    }

    fun activeAccessibilityKeyframes(): List<Keyframe> = currentKeyframes
        .filter { it.property in currentActiveProperties }
        .sortedWith(compareBy<Keyframe> { it.timeOffsetMs }.thenBy { it.property.ordinal })

    fun moveAccessibilityKeyframe(deltaTimeMs: Long = 0L, deltaValue: Float = 0f): Boolean {
        val selected = currentSelectedKeyframe ?: activeAccessibilityKeyframes().firstOrNull() ?: return false
        val range = getPropertyRange(selected.property)
        val time = (selected.timeOffsetMs + deltaTimeMs).coerceIn(0L, clipDurationMs)
        val value = (selected.value + deltaValue).coerceIn(range.first, range.second)
        currentOnKeyframeSelected(selected)
        currentOnDragStarted()
        currentOnKeyframeMoved(selected, time, value)
        currentOnDragEnded()
        return true
    }

    fun selectAccessibilityKeyframe(delta: Int): Boolean {
        val candidates = activeAccessibilityKeyframes()
        if (candidates.isEmpty()) return false
        val currentIndex = candidates.indexOf(currentSelectedKeyframe)
        val targetIndex = when {
            currentIndex < 0 -> if (delta < 0) candidates.lastIndex else 0
            else -> (currentIndex + delta).coerceIn(0, candidates.lastIndex)
        }
        if (targetIndex == currentIndex) return false
        currentOnKeyframeSelected(candidates[targetIndex])
        return true
    }

    fun addAccessibilityKeyframe(): Boolean {
        val property = currentActiveProperties.firstOrNull() ?: return false
        val range = getPropertyRange(property)
        val propertyKeyframes = currentKeyframes.filter { it.property == property }
        val value = com.directorx.editor.engine.KeyframeEngine.getValueAt(
            propertyKeyframes,
            property,
            playheadMs.coerceIn(0L, clipDurationMs),
        ) ?: (range.first + range.second) / 2f
        currentOnAddKeyframe(property, playheadMs.coerceIn(0L, clipDurationMs), value)
        return true
    }

    val selectedForAccessibility = currentSelectedKeyframe
        ?.takeIf { it.property in currentActiveProperties }
    val accessibilityState = stringResource(
        R.string.keyframe_curve_accessibility_state,
        selectedForAccessibility?.property?.displayLabel()
            ?: stringResource(R.string.keyframe_curve_no_selection),
        selectedForAccessibility?.let { formatEditorTimestamp(it.timeOffsetMs) }
            ?: stringResource(R.string.keyframe_curve_no_value),
        selectedForAccessibility?.let { formatKeyframeValue(it.value) }
            ?: stringResource(R.string.keyframe_curve_no_value),
        activeAccessibilityKeyframes().size,
    )
    val keyframeTimeStepMs = (clipDurationMs / 100L).coerceAtLeast(1L)
    val accessibilityValueStep = selectedForAccessibility?.let {
        (getPropertyRange(it.property).second - getPropertyRange(it.property).first) * 0.05f
    } ?: 0f
    val accessibilityActions = listOf(
        CustomAccessibilityAction(stringResource(R.string.keyframe_move_earlier)) {
            moveAccessibilityKeyframe(deltaTimeMs = -keyframeTimeStepMs)
        },
        CustomAccessibilityAction(stringResource(R.string.keyframe_move_later)) {
            moveAccessibilityKeyframe(deltaTimeMs = keyframeTimeStepMs)
        },
        CustomAccessibilityAction(stringResource(R.string.keyframe_increase_value)) {
            moveAccessibilityKeyframe(deltaValue = accessibilityValueStep)
        },
        CustomAccessibilityAction(stringResource(R.string.keyframe_decrease_value)) {
            moveAccessibilityKeyframe(deltaValue = -accessibilityValueStep)
        },
        CustomAccessibilityAction(stringResource(R.string.keyframe_select_previous)) {
            selectAccessibilityKeyframe(-1)
        },
        CustomAccessibilityAction(stringResource(R.string.keyframe_select_next)) {
            selectAccessibilityKeyframe(1)
        },
        CustomAccessibilityAction(stringResource(R.string.keyframe_add_at_playhead)) {
            addAccessibilityKeyframe()
        },
    )

    androidx.compose.foundation.Canvas(
        modifier = modifier.then(
            Modifier
                .fillMaxWidth()
            // Canvas has no intrinsic height; an explicit drawing surface is
            // required for pointer hit-testing and curve rendering.
            .height(180.dp)
            .testTag(DirectorXTestTags.KEYFRAME_CURVE_CANVAS)
            .pointerInput(keyframeHitRadiusPx) {
                detectTapGestures(
                    onTap = { offset ->
                        currentOnKeyframeSelected(hitTestKeyframe(offset))
                    },
                    onDoubleTap = { offset ->
                        val firstActive = currentActiveProperties.firstOrNull() ?: return@detectTapGestures
                        val time = (offset.x / size.width * clipDurationMs).toLong()
                        val range = getPropertyRange(firstActive)
                        val value = range.first + (1f - offset.y / size.height) * (range.second - range.first)
                        currentOnAddKeyframe(firstActive, time, value)
                    }
                )
            }
            .pointerInput(keyframeHitRadiusPx) {
                var dragging = false
                var grabbedIndex = -1
                fun finishDrag() {
                    if (!dragging) return
                    // Clear ownership before invoking the callback so normal end,
                    // cancellation, and coroutine disposal cannot close one undo
                    // gesture more than once.
                    dragging = false
                    grabbedIndex = -1
                    currentOnDragEnded()
                }
                try {
                    detectDragGestures(
                        orientationLock = null,
                        onDragStart = { down, _, _ ->
                            val offset = down.position
                            // Allow grabbing a handle directly without a prior tap.
                            val hit = hitTestKeyframe(offset)
                            hit?.let { currentOnKeyframeSelected(it) }
                            // Follow the grabbed keyframe by its place in the list. The
                            // selection only catches up on the next recomposition, and
                            // move events can arrive before it does.
                            grabbedIndex = (hit ?: currentSelectedKeyframe)?.let(currentKeyframes::indexOf) ?: -1
                            dragging = grabbedIndex >= 0
                            if (dragging) currentOnDragStarted()
                        },
                        onDrag = { change, _ ->
                            val keyframe = currentKeyframes.getOrNull(grabbedIndex) ?: return@detectDragGestures
                            val time = (change.position.x / size.width * clipDurationMs).toLong()
                            val range = getPropertyRange(keyframe.property)
                            val value = range.first + (1f - change.position.y / size.height) * (range.second - range.first)
                            currentOnKeyframeMoved(keyframe, time, value.coerceIn(range.first, range.second))
                        },
                        onDragEnd = { _ -> finishDrag() },
                        onDragCancel = {
                            // Commit what was applied — state already reflects the
                            // partial drag and the undo entry restores pre-drag.
                            finishDrag()
                        }
                    )
                } finally {
                    // pointerInput is cancelled when the curve leaves composition;
                    // the detector's cancellation callback is not guaranteed to run
                    // when its coroutine is disposed. Close any still-owned gesture.
                    finishDrag()
                }
            }
                .semantics {
                    stateDescription = accessibilityState
                    customActions = accessibilityActions
                }
        )
    ) {
        val width = size.width
        val height = size.height

        for (index in 1..3) {
            val y = height * index / 4f
            drawLine(semanticColors.cardStroke, Offset(0f, y), Offset(width, y), 0.5f)
        }
        for (index in 1..9) {
            val x = width * index / 10f
            drawLine(semanticColors.cardStroke, Offset(x, 0f), Offset(x, height), 0.5f)
        }

        activeProperties.forEach { property ->
            val propertyKeyframes = keyframes.filter { it.property == property }.sortedBy { it.timeOffsetMs }
            if (propertyKeyframes.size < 2) return@forEach

            val color = propertyColors[property] ?: semanticColors.text
            val range = getPropertyRange(property)
            val rangeSpan = range.second - range.first

            val path = Path()
            val steps = 200
            for (index in 0..steps) {
                val fraction = index.toFloat() / steps
                val timeMs = (fraction * clipDurationMs).toLong()
                val value = com.directorx.editor.engine.KeyframeEngine.getValueAt(propertyKeyframes, property, timeMs)
                    ?: continue
                val x = fraction * width
                val y = (1f - (value - range.first) / rangeSpan) * height
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(2f))
        }

        keyframes.forEach { keyframe ->
            if (keyframe.property !in activeProperties) return@forEach
            val color = propertyColors[keyframe.property] ?: semanticColors.text
            val range = getPropertyRange(keyframe.property)
            val x = (keyframe.timeOffsetMs.toFloat() / clipDurationMs) * width
            val y = (1f - (keyframe.value - range.first) / (range.second - range.first)) * height
            val isSelected = keyframe == selectedKeyframe

            val diamondPath = Path().apply {
                moveTo(x, y - 6f)
                lineTo(x + 6f, y)
                lineTo(x, y + 6f)
                lineTo(x - 6f, y)
                close()
            }
            drawPath(diamondPath, if (isSelected) Color.White else color)
            if (isSelected) {
                drawPath(diamondPath, color, style = Stroke(2f))
            }
        }

        val playheadX = (playheadMs.toFloat() / clipDurationMs) * width
        drawLine(semanticColors.danger, Offset(playheadX, 0f), Offset(playheadX, height), 2f)
    }
}

private fun getPropertyRange(property: KeyframeProperty): Pair<Float, Float> {
    return when (property) {
        KeyframeProperty.POSITION_X, KeyframeProperty.POSITION_Y -> -1f to 1f
        KeyframeProperty.SCALE_X, KeyframeProperty.SCALE_Y -> 0.1f to 5f
        KeyframeProperty.ROTATION -> -360f to 360f
        KeyframeProperty.OPACITY, KeyframeProperty.MASK_OPACITY -> 0f to 1f
        KeyframeProperty.VOLUME -> 0f to 2f
        KeyframeProperty.ANCHOR_X, KeyframeProperty.ANCHOR_Y -> 0f to 1f
        KeyframeProperty.MASK_FEATHER -> 0f to 100f
        KeyframeProperty.MASK_EXPANSION -> -50f to 50f
    }
}

private fun KeyframeProperty.displayLabel(): String {
    return name.replace("_", " ").lowercase().replaceFirstChar { it.titlecase(Locale.getDefault()) }
}

private fun KeyframeInterpolation.displayLabel(): String {
    return name.lowercase().replaceFirstChar { it.titlecase(Locale.getDefault()) }
}

private fun formatKeyframeValue(value: Float): String {
    return formatEditorDecimal(value.toDouble(), 2)
}

private fun formatEditorTimestamp(timeMs: Long): String {
    val safeTime = timeMs.coerceAtLeast(0L)
    val totalSeconds = safeTime / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val milliseconds = safeTime % 1000L
    return String.format(Locale.getDefault(), "%02d:%02d.%03d", minutes, seconds, milliseconds)
}
