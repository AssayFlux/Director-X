package com.directorx.editor.ui.export

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.directorx.editor.R
import com.directorx.editor.model.AspectRatio
import com.directorx.editor.model.ExportConfig
import com.directorx.editor.model.PlatformPreset
import com.directorx.editor.ui.theme.DirectorXAccents
import com.directorx.editor.ui.theme.LocalDirectorXColors
import com.directorx.editor.ui.theme.Radius
import com.directorx.editor.ui.theme.TouchTarget

private val featuredPresets = listOf(
    PlatformPreset.YOUTUBE_1080,
    PlatformPreset.TIKTOK,
)

private val overflowPresets = PlatformPreset.entries.filterNot(featuredPresets::contains)

@Composable
private fun ExportPresetChoice(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = LocalDirectorXColors.current
    val accent = DirectorXAccents.Green
    Surface(
        modifier = modifier
            .heightIn(min = TouchTarget.minimum)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(Radius.md),
        color = if (selected) accent.copy(alpha = 0.16f) else colors.panelRaised,
        border = BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.45f) else colors.cardStroke,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (selected) accent else colors.subtext,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.weight(1f, fill = false),
            )
            trailingIcon?.invoke()
        }
    }
}

@Composable
internal fun ExportQuickPresetSelector(
    config: ExportConfig,
    sourceAspectRatio: AspectRatio,
    outputAspectRatio: AspectRatio,
    onConfigChanged: (ExportConfig) -> Unit,
) {
    val semanticColors = LocalDirectorXColors.current
    val overflowSelection = config.platformPreset?.takeIf(overflowPresets::contains)
    var showOverflowPresets by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        featuredPresets.forEach { preset ->
            ExportPresetChoice(
                label = preset.displayName,
                selected = config.platformPreset == preset,
                modifier = Modifier.weight(1f),
                onClick = { onConfigChanged(config.withPlatformPreset(preset)) },
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            ExportPresetChoice(
                label = overflowSelection?.displayName
                    ?: stringResource(R.string.export_more_presets),
                selected = overflowSelection != null,
                modifier = Modifier.fillMaxWidth(),
                onClick = { showOverflowPresets = true },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = if (overflowSelection != null) DirectorXAccents.Green else semanticColors.subtext,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
            DropdownMenu(
                expanded = showOverflowPresets,
                onDismissRequest = { showOverflowPresets = false },
                containerColor = semanticColors.panelHighest,
                shape = RoundedCornerShape(Radius.md),
            ) {
                overflowPresets.forEach { preset ->
                    val isSelected = config.platformPreset == preset
                    DropdownMenuItem(
                        text = { Text(preset.displayName) },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = DirectorXAccents.Green,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            onConfigChanged(config.withPlatformPreset(preset))
                            showOverflowPresets = false
                        },
                    )
                }
            }
        }
    }

    if (config.platformPreset != null && outputAspectRatio != sourceAspectRatio) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = DirectorXAccents.Yellow.copy(alpha = 0.12f),
            shape = RoundedCornerShape(Radius.md),
            border = BorderStroke(1.dp, DirectorXAccents.Yellow.copy(alpha = 0.28f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = DirectorXAccents.Yellow,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(
                        R.string.export_preset_reframe_disclosure,
                        sourceAspectRatio.label,
                        outputAspectRatio.label,
                    ),
                    color = semanticColors.text,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
