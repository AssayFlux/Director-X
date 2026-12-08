package com.directorx.editor.ui.editor

import com.directorx.editor.ui.theme.DirectorXAccents
import com.directorx.editor.ui.theme.LocalDirectorXColors
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Subject
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.directorx.editor.R
import com.directorx.editor.model.Transcript

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranscriptEditorPanel(
    transcript: Transcript?,
    selectedWordIndices: Set<Int>,
    clipId: String?,
    onWordTapped: (Int) -> Unit,
    onWordSeek: (Long) -> Unit,
    onSelectFillers: () -> Unit,
    onClearSelection: () -> Unit,
    onApplyDeletions: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalDirectorXColors.current
    PremiumEditorPanel(
        title = stringResource(R.string.v369_text_edit_title),
        subtitle = stringResource(R.string.v369_text_edit_subtitle),
        icon = Icons.AutoMirrored.Filled.Subject,
        accent = DirectorXAccents.Blue,
        onClose = onClose,
        closeContentDescription = stringResource(R.string.cd_close_speed_curve),
        modifier = modifier,
        scrollable = false
    ) {
        if (transcript == null || transcript.words.isEmpty()) {
            PremiumPanelCard(accent = DirectorXAccents.Sapphire) {
                Text(
                    text = stringResource(R.string.v369_text_edit_need_transcript),
                    style = MaterialTheme.typography.bodyMedium,
                    color = semanticColors.subtext
                )
            }
            return@PremiumEditorPanel
        }

        PremiumPanelCard(accent = DirectorXAccents.Blue) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PremiumPanelPill(
                    text = "${transcript.words.size} words",
                    accent = DirectorXAccents.Blue
                )
                if (selectedWordIndices.isNotEmpty()) {
                    PremiumPanelPill(
                        text = "${selectedWordIndices.size} selected",
                        accent = DirectorXAccents.Peach
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onSelectFillers,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = DirectorXAccents.Mauve.copy(alpha = 0.15f),
                        contentColor = DirectorXAccents.Mauve
                    )
                ) {
                    Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text(stringResource(R.string.v369_select_fillers))
                }
                if (selectedWordIndices.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = onClearSelection,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = semanticColors.surface,
                            contentColor = semanticColors.subtext
                        )
                    ) {
                        Text(stringResource(R.string.transcript_clear))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        PremiumPanelCard(accent = if (selectedWordIndices.isNotEmpty()) DirectorXAccents.Peach else DirectorXAccents.Blue) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                transcript.words.forEachIndexed { index, word ->
                    val isSelected = index in selectedWordIndices
                    TranscriptWord(
                        text = word.text,
                        isSelected = isSelected,
                        onTap = { onWordTapped(index) },
                        onLongPress = { onWordSeek(word.startMs) }
                    )
                }
            }
        }

        if (selectedWordIndices.isNotEmpty() && clipId != null) {
            Spacer(modifier = Modifier.height(8.dp))

            FilledTonalButton(
                onClick = onApplyDeletions,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = DirectorXAccents.Red.copy(alpha = 0.15f),
                    contentColor = DirectorXAccents.Red
                )
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Text(stringResource(R.string.transcript_remove_selected, selectedWordIndices.size))
            }
        }
    }
}

@Composable
internal fun TranscriptWord(
    text: String,
    isSelected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalDirectorXColors.current
    val bg = when {
        isSelected -> DirectorXAccents.Red.copy(alpha = 0.25f)
        else -> semanticColors.surfaceLow
    }
    val textColor = when {
        isSelected -> DirectorXAccents.Red
        else -> semanticColors.text
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .combinedClickable(
                role = Role.Checkbox,
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .padding(horizontal = 3.dp, vertical = 2.dp)
            .semantics {
                selected = isSelected
                contentDescription = if (isSelected) "$text (selected for removal)" else text
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
