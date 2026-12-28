package com.directorx.editor.ui.editor

import com.directorx.editor.ui.theme.DirectorXAccents
import com.directorx.editor.ui.theme.LocalDirectorXColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.directorx.editor.R
import com.directorx.editor.ai.AutoEditIntent
import com.directorx.editor.ai.AutoEditResult

private val AI_EDIT_LANGUAGE_OPTIONS = listOf(
    "en" to "English",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "it" to "Italian",
    "pt" to "Portuguese",
    "ru" to "Russian",
    "ja" to "Japanese",
    "ko" to "Korean",
    "zh" to "Chinese",
    "ar" to "Arabic",
    "hi" to "Hindi",
    "bn" to "Bengali",
    "ur" to "Urdu",
    "tr" to "Turkish",
    "id" to "Indonesian",
    "vi" to "Vietnamese",
    "th" to "Thai",
    "ms" to "Malay",
    "ta" to "Tamil",
    "te" to "Telugu",
    "ml" to "Malayalam",
    "kn" to "Kannada",
    "mr" to "Marathi",
    "gu" to "Gujarati",
    "pa" to "Punjabi",
    "sw" to "Swahili",
    "ne" to "Nepali",
    "si" to "Sinhala",
    "fa" to "Persian",
    "nl" to "Dutch",
    "pl" to "Polish",
    "sv" to "Swedish",
    "da" to "Danish",
    "no" to "Norwegian",
    "fi" to "Finnish",
    "el" to "Greek",
    "he" to "Hebrew",
    "uk" to "Ukrainian",
    "cs" to "Czech",
    "ro" to "Romanian",
    "hu" to "Hungarian",
    "tl" to "Filipino",
)

@Composable
fun AutoEditPanel(
    clipCount: Int,
    hasAudio: Boolean,
    isProcessing: Boolean,
    proposal: AutoEditResult?,
    onGenerate: (AutoEditIntent, Long) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    aiEditPrompt: String,
    aiEditModelInstalled: Boolean,
    aiEditModelInstalling: Boolean,
    aiEditIsRunning: Boolean,
    aiEditProgress: Float,
    aiEditProgressMessage: String?,
    aiEditSummary: String?,
    aiEditWarnings: List<String>,
    aiEditError: String?,
    aiEditReadyToApply: Boolean,
    aiEditPreviewReady: Boolean,
    aiEditPreviewValidated: Boolean,
    aiEditRevisionCount: Int,
    aiEditRevisionPrompt: String,
    onAiEditPromptChange: (String) -> Unit,
    onAiEditRevisionPromptChange: (String) -> Unit,
    onReviseAiEdit: (String) -> Unit,
    onPreviewAiEditInEditor: () -> Unit,
    onExportApprovedAiEdit: () -> Unit,
    onInstallGraniteModel: () -> Unit,
    onRunAiEdit: (String, Long, Int, Int, String) -> Unit,
    onCancelAiEdit: () -> Unit,
    onApplyAiEdit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalDirectorXColors.current
    var intent by remember { mutableStateOf(AutoEditIntent.HIGHLIGHT_REEL) }
    var targetDurationMs by remember { mutableStateOf(60_000L) }
    var transcriptionLanguage by remember { mutableStateOf("en") }
    var languageMenuExpanded by remember { mutableStateOf(false) }

    PremiumEditorPanel(
        title = stringResource(R.string.auto_edit_title),
        subtitle = stringResource(R.string.auto_edit_subtitle),
        icon = Icons.Default.AutoFixHigh,
        accent = DirectorXAccents.Mauve,
        onClose = onClose,
        modifier = modifier,
        scrollable = true
    ) {
        PremiumPanelCard(accent = DirectorXAccents.Mauve) {
            Text(
                text = stringResource(R.string.auto_edit_source_overview_title),
                style = MaterialTheme.typography.titleMedium,
                color = semanticColors.text
            )
            Text(
                text = stringResource(R.string.auto_edit_description),
                style = MaterialTheme.typography.bodyMedium,
                color = semanticColors.subtext
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AutoEditInfoCard(
                    label = stringResource(R.string.auto_edit_info_clips),
                    value = clipCount.toString(),
                    icon = Icons.Default.Videocam,
                    accent = DirectorXAccents.Blue,
                    modifier = Modifier.weight(1f)
                )
                AutoEditInfoCard(
                    label = stringResource(R.string.auto_edit_info_music),
                    value = if (hasAudio) stringResource(R.string.auto_edit_info_yes) else stringResource(R.string.auto_edit_info_no),
                    icon = Icons.Default.MusicNote,
                    accent = if (hasAudio) DirectorXAccents.Green else semanticColors.overlayStrong,
                    modifier = Modifier.weight(1f)
                )
                AutoEditInfoCard(
                    label = stringResource(R.string.auto_edit_info_target),
                    value = stringResource(R.string.auto_edit_duration_seconds, targetDurationMs / 1_000L),
                    icon = Icons.Default.Timer,
                    accent = DirectorXAccents.Peach,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PremiumPanelCard(accent = DirectorXAccents.Blue) {
            Text(
                text = stringResource(R.string.auto_edit_intent_title),
                style = MaterialTheme.typography.titleMedium,
                color = semanticColors.text
            )
            Text(
                text = stringResource(R.string.auto_edit_brief_unsupported),
                style = MaterialTheme.typography.bodyMedium,
                color = semanticColors.subtext
            )
            AutoEditIntent.entries.forEach { option ->
                FilterChip(
                    selected = intent == option,
                    onClick = { intent = option },
                    enabled = !isProcessing,
                    label = { Text(stringResource(option.labelResource())) }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30_000L, 60_000L, 90_000L).forEach { duration ->
                    FilterChip(
                        selected = targetDurationMs == duration,
                        onClick = { targetDurationMs = duration },
                        enabled = !isProcessing,
                        label = { Text(stringResource(R.string.auto_edit_duration_seconds, duration / 1_000L)) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (proposal != null) {
            PremiumPanelCard(accent = DirectorXAccents.Green) {
                Text(
                    text = stringResource(R.string.auto_edit_review_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = semanticColors.text
                )
                Text(
                    text = stringResource(
                        R.string.auto_edit_review_summary,
                        proposal.segments.size,
                        proposal.plannedDurationMs / 1_000f,
                        proposal.confidence * 100f
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = semanticColors.subtext
                )
                proposal.segments.forEachIndexed { index, segment ->
                    Text(
                        text = stringResource(
                            R.string.auto_edit_review_segment,
                            index + 1,
                            segment.clipIndex + 1,
                            formatAutoEditTime(segment.trimStartMs),
                            formatAutoEditTime(segment.trimEndMs),
                            segment.timelineEndMs - segment.timelineStartMs,
                            segment.score * 100f
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = semanticColors.text
                    )
                    Text(
                        text = segment.rationale.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = semanticColors.subtext
                    )
                    Text(
                        text = stringResource(
                            R.string.auto_edit_review_scores,
                            segment.scoreComponents.visualQuality * 100f,
                            segment.scoreComponents.motion * 100f,
                            segment.scoreComponents.subjectPresence * 100f,
                            segment.scoreComponents.audioEnergy * 100f
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = semanticColors.overlayStrong
                    )
                }
                if (proposal.warnings.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.auto_edit_review_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = DirectorXAccents.Peach
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.auto_edit_discard))
                    }
                    Button(onClick = onApply, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.auto_edit_apply))
                    }
                }
            }
        } else {
        PremiumPanelCard(accent = if (intent == AutoEditIntent.BEAT_SYNC && hasAudio) DirectorXAccents.Green else DirectorXAccents.Peach) {
            Text(
                text = stringResource(R.string.auto_edit_generate_title),
                style = MaterialTheme.typography.titleMedium,
                color = semanticColors.text
            )
            Text(
                text = if (intent == AutoEditIntent.BEAT_SYNC && hasAudio) {
                    stringResource(R.string.auto_edit_generate_with_audio)
                } else if (intent == AutoEditIntent.BEAT_SYNC) {
                    stringResource(R.string.auto_edit_generate_no_audio)
                } else {
                    stringResource(R.string.auto_edit_generate_visual)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = semanticColors.subtext
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PremiumPanelPill(
                    text = stringResource(R.string.auto_edit_clip_count, clipCount),
                    accent = DirectorXAccents.Blue
                )
                PremiumPanelPill(
                    text = if (hasAudio) stringResource(R.string.auto_edit_audio_ready) else stringResource(R.string.auto_edit_no_soundtrack),
                    accent = if (hasAudio) DirectorXAccents.Green else DirectorXAccents.Peach
                )
            }

            Button(
                onClick = { onGenerate(intent, targetDurationMs) },
                enabled = clipCount > 0 && !isProcessing,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DirectorXAccents.Mauve,
                    contentColor = semanticColors.surfaceBase,
                    disabledContainerColor = semanticColors.surface,
                    disabledContentColor = semanticColors.subtext
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = semanticColors.surfaceBase,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.panel_auto_edit_generating))
                } else {
                    Icon(
                        imageVector = Icons.Default.AutoFixHigh,
                        contentDescription = stringResource(R.string.cd_auto_edit_generate)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.auto_edit_start))
                }
            }

            if (intent == AutoEditIntent.BEAT_SYNC && !hasAudio) {
                Text(
                    text = stringResource(R.string.panel_auto_edit_add_music_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = semanticColors.subtext
                )
            }
            if (isProcessing) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.auto_edit_cancel_analysis))
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(14.dp))
        PremiumPanelCard(accent = DirectorXAccents.Mauve) {
            Text(stringResource(R.string.ai_edit_granite_title), style = MaterialTheme.typography.titleMedium, color = semanticColors.text)
            Text(
                stringResource(R.string.ai_edit_granite_description),
                style = MaterialTheme.typography.bodyMedium,
                color = semanticColors.subtext,
            )
            Text(
                if (aiEditModelInstalled) "Granite model: installed; checksum is rechecked before inference"
                else "Granite model: not installed (1.55 GB model pack required)",
                style = MaterialTheme.typography.bodySmall,
                color = if (aiEditModelInstalled) DirectorXAccents.Green else DirectorXAccents.Peach,
            )
            if (!aiEditModelInstalled) {
                OutlinedButton(
                    onClick = onInstallGraniteModel,
                    enabled = !aiEditModelInstalling && !aiEditIsRunning,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (aiEditModelInstalling) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(if (aiEditModelInstalling) stringResource(R.string.ai_edit_model_importing) else stringResource(R.string.ai_edit_import_model))
                }
            }
            OutlinedTextField(
                value = aiEditPrompt,
                onValueChange = onAiEditPromptChange,
                enabled = !aiEditIsRunning && !aiEditModelInstalling,
                label = { Text(stringResource(R.string.ai_edit_prompt_label)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Transcript language", style = MaterialTheme.typography.labelLarge, color = semanticColors.text)
                Box {
                    TextButton(
                        onClick = { languageMenuExpanded = true },
                        enabled = !aiEditIsRunning && !aiEditModelInstalling,
                    ) {
                        Text(AI_EDIT_LANGUAGE_OPTIONS.firstOrNull { it.first == transcriptionLanguage }?.second ?: transcriptionLanguage)
                    }
                    DropdownMenu(
                        expanded = languageMenuExpanded,
                        onDismissRequest = { languageMenuExpanded = false },
                    ) {
                        AI_EDIT_LANGUAGE_OPTIONS.forEach { (code, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    transcriptionLanguage = code
                                    languageMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
            Text(stringResource(R.string.ai_edit_output_format), style = MaterialTheme.typography.labelLarge, color = semanticColors.text)
            var outputShape by remember { mutableStateOf("landscape") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("landscape", "portrait", "square").forEach { shape ->
                    FilterChip(
                        selected = outputShape == shape,
                        onClick = { outputShape = shape },
                        enabled = !aiEditIsRunning,
                        label = { Text(when (shape) { "portrait" -> "9:16"; "square" -> "1:1"; else -> "16:9" }) },
                    )
                }
            }
            if (aiEditError != null) {
                Text(aiEditError, style = MaterialTheme.typography.bodySmall, color = DirectorXAccents.Peach)
            }
            if (aiEditIsRunning) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        aiEditProgressMessage?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.ai_edit_running_status),
                        style = MaterialTheme.typography.bodySmall,
                        color = semanticColors.subtext,
                    )
                }
                LinearProgressIndicator(
                    progress = aiEditProgress.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = onCancelAiEdit, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ai_edit_cancel))
                }
            } else if (aiEditReadyToApply) {
                Text(aiEditSummary.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = semanticColors.text)
                aiEditWarnings.forEach { warning ->
                    Text(stringResource(R.string.ai_edit_warning_bullet, warning), style = MaterialTheme.typography.bodySmall, color = DirectorXAccents.Peach)
                }
                Button(onClick = onApplyAiEdit, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(
                        if (aiEditPreviewReady) R.string.ai_edit_apply_revision
                        else R.string.ai_edit_apply_timeline
                    ))
                }
                OutlinedButton(onClick = onCancelAiEdit, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ai_edit_discard))
                }
            } else if (aiEditPreviewReady) {
                Text(
                    stringResource(R.string.ai_edit_preview_ready_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = DirectorXAccents.Green,
                )
                Text(
                    stringResource(R.string.ai_edit_preview_ready_body, aiEditRevisionCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = semanticColors.subtext,
                )
                Text(aiEditSummary.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = semanticColors.text)
                aiEditWarnings.forEach { warning ->
                    Text(stringResource(R.string.ai_edit_warning_bullet, warning), style = MaterialTheme.typography.bodySmall, color = DirectorXAccents.Peach)
                }
                OutlinedTextField(
                    value = aiEditRevisionPrompt,
                    onValueChange = onAiEditRevisionPromptChange,
                    label = { Text(stringResource(R.string.ai_edit_revision_prompt)) },
                    enabled = !aiEditIsRunning,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                )
                Button(
                    onClick = { onReviseAiEdit(aiEditRevisionPrompt) },
                    enabled = aiEditRevisionPrompt.isNotBlank() && !aiEditIsRunning,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.ai_edit_revise))
                }
                OutlinedButton(onClick = onPreviewAiEditInEditor, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ai_edit_play_preview))
                }
                Button(onClick = onExportApprovedAiEdit, enabled = aiEditPreviewValidated, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ai_edit_approve_export))
                }
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ai_edit_manual_takeover))
                }
            } else {
                Button(
                    onClick = {
                        val (width, height) = when (outputShape) {
                            "portrait" -> 1080 to 1920
                            "square" -> 1080 to 1080
                            else -> 1920 to 1080
                        }
                        onRunAiEdit(aiEditPrompt, targetDurationMs, width, height, transcriptionLanguage)
                    },
                    enabled = clipCount > 0 && aiEditModelInstalled && !aiEditModelInstalling,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DirectorXAccents.Mauve,
                        contentColor = semanticColors.surfaceBase,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.ai_edit_create))
                }
            }
        }
    }
}

private fun AutoEditIntent.labelResource(): Int = when (this) {
    AutoEditIntent.HIGHLIGHT_REEL -> R.string.auto_edit_intent_highlight
    AutoEditIntent.SOURCE_ORDER -> R.string.auto_edit_intent_source_order
    AutoEditIntent.BEAT_SYNC -> R.string.auto_edit_intent_beat_sync
}

private fun formatAutoEditTime(timeMs: Long): String =
    "%d:%02d.%03d".format(timeMs / 60_000L, (timeMs / 1_000L) % 60L, timeMs % 1_000L)

@Composable
private fun AutoEditInfoCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalDirectorXColors.current
    PremiumPanelCard(accent = accent, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = semanticColors.text
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = semanticColors.subtext
            )
        }
    }
}
