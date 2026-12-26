package com.directorx.editor.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.directorx.editor.R
import com.directorx.editor.engine.PrivacyDashboard
import com.directorx.editor.engine.PrivacyDashboard.DashboardEntry
import com.directorx.editor.engine.PrivacyDashboard.Section
import com.directorx.editor.ui.theme.DirectorXAccents
import com.directorx.editor.ui.theme.LocalDirectorXColors
import com.directorx.editor.ui.theme.Radius

/**
 * Settings → Privacy panel (R5.5c UI / RESEARCH_FEATURE_PLAN_2026-05-25
 * Highest-Value #8).
 *
 * Consumes `PrivacyDashboard.groupForDisplay()` so the displayed list
 * automatically tracks engine reality — the panel never hand-codes which
 * categories show. Risk-ordered: cloud + telemetry first, then on-device
 * collected by default, then on-device opt-in.
 *
 * A row advertises Export / Delete / Opt out, so it must not present an
 * affordance that does nothing. [actionsFor] lets the host supply the actions
 * it can genuinely perform from here; any row the host cannot act on renders
 * non-interactive and states where its control actually lives
 * ([DashboardEntry.controlLocation]) instead.
 */
@Composable
fun PrivacyDashboardPanel(
    modifier: Modifier = Modifier,
    actionsFor: (DashboardEntry) -> List<PrivacyDashboardAction> = { emptyList() },
) {
    val grouped = PrivacyDashboard.groupForDisplay()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Header()
        for ((section, entries) in grouped) {
            SectionHeader(section)
            for (entry in entries) {
                EntryCard(entry = entry, actions = actionsFor(entry))
            }
        }
    }
}

/** An action the dashboard can actually run for a row. */
data class PrivacyDashboardAction(
    val label: String,
    val onClick: () -> Unit,
)

@Composable
private fun Header() {
    Column {
        Text(
            text = stringResource(R.string.privacy_dashboard_title),
            color = LocalDirectorXColors.current.text,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.privacy_dashboard_subtitle),
            color = LocalDirectorXColors.current.subtext,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun SectionHeader(section: Section) {
    val (icon, accent, labelRes) = when (section) {
        Section.CLOUD_AND_TELEMETRY -> Triple(
            Icons.Default.Cloud,
            DirectorXAccents.Peach,
            R.string.privacy_dashboard_section_cloud,
        )
        Section.BUNDLED_APP_CONTENT -> Triple(
            Icons.Default.Computer,
            DirectorXAccents.Green,
            R.string.privacy_dashboard_section_bundled,
        )
        Section.ON_DEVICE_COLLECTED -> Triple(
            Icons.Default.Computer,
            DirectorXAccents.Sky,
            R.string.privacy_dashboard_section_on_device,
        )
        Section.ON_DEVICE_OPT_IN -> Triple(
            Icons.Default.LockOpen,
            DirectorXAccents.Green,
            R.string.privacy_dashboard_section_opt_in,
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(20.dp)
                .padding(end = 6.dp),
        )
        Text(
            text = stringResource(labelRes),
            color = LocalDirectorXColors.current.text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun EntryCard(entry: DashboardEntry, actions: List<PrivacyDashboardAction>) {
    val sectionAccent = sectionAccent(PrivacyDashboard.sectionFor(entry))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.lg))
            .border(BorderStroke(1.dp, LocalDirectorXColors.current.cardStrokeStrong.copy(alpha = 0.55f)), RoundedCornerShape(Radius.lg))
            .background(LocalDirectorXColors.current.panelHighest.copy(alpha = 0.55f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(categoryLabelRes(entry.category)),
            color = LocalDirectorXColors.current.text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        MetaLine(
            label = stringResource(R.string.privacy_dashboard_storage_label),
            value = stringResource(storageLocationLabelRes(entry.location)),
            accent = sectionAccent,
        )
        MetaLine(
            label = stringResource(R.string.privacy_dashboard_retention_label),
            value = stringResource(retentionPolicyRes(entry.category)),
        )
        MetaLine(
            label = stringResource(R.string.privacy_dashboard_collected_by_label),
            value = entry.collectedBy.joinToString(", "),
        )
        MetaLine(
            label = stringResource(R.string.privacy_dashboard_controls_label),
            value = stringResource(controlSummaryRes(entry)),
            accent = DirectorXAccents.Mauve,
        )
        if (actions.isEmpty()) {
            // No affordance is rendered here, so say where the control is.
            MetaLine(
                label = stringResource(R.string.privacy_dashboard_managed_in_label),
                value = stringResource(controlLocationRes(entry.category)),
                accent = DirectorXAccents.Peach,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                actions.forEach { action ->
                    Text(
                        text = action.label,
                        color = DirectorXAccents.Sky,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.md))
                            .clickable(onClick = action.onClick)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaLine(label: String, value: String, accent: Color = Color.Unspecified) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            color = if (accent == Color.Unspecified) LocalDirectorXColors.current.subtextStrong else accent,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = value,
            color = LocalDirectorXColors.current.subtext,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun categoryLabelRes(category: PrivacyDashboard.Category): Int = when (category) {
    PrivacyDashboard.Category.PROJECT_CONTENT -> R.string.privacy_dashboard_category_project_content
    PrivacyDashboard.Category.MEDIA_METADATA -> R.string.privacy_dashboard_category_media_metadata
    PrivacyDashboard.Category.ML_MODELS -> R.string.privacy_dashboard_category_ml_models
    PrivacyDashboard.Category.APP_PREFERENCES -> R.string.privacy_dashboard_category_app_preferences
    PrivacyDashboard.Category.TEMPLATE_LIBRARY -> R.string.privacy_dashboard_category_template_library
    PrivacyDashboard.Category.SETTINGS_RESET_REPORTS -> R.string.privacy_dashboard_category_settings_reset_reports
    PrivacyDashboard.Category.DIAGNOSTIC_LOGS -> R.string.privacy_dashboard_category_diagnostic_logs
    PrivacyDashboard.Category.CRASH_RECORDS -> R.string.privacy_dashboard_category_crash_records
    PrivacyDashboard.Category.PROCESS_EXIT_HISTORY -> R.string.privacy_dashboard_category_process_exit_history
    PrivacyDashboard.Category.CLOUD_GENERATIVE -> R.string.privacy_dashboard_category_cloud_generative
    PrivacyDashboard.Category.MEDIAPIPE_METRICS -> R.string.privacy_dashboard_category_mediapipe_metrics
    PrivacyDashboard.Category.AI_USAGE_LEDGER -> R.string.privacy_dashboard_category_ai_usage_ledger
    PrivacyDashboard.Category.OPT_IN_TELEMETRY -> R.string.privacy_dashboard_category_opt_in_telemetry
    PrivacyDashboard.Category.UPDATE_CHECK -> R.string.privacy_dashboard_category_update_check
}

private fun storageLocationLabelRes(location: PrivacyDashboard.StorageLocation): Int = when (location) {
    PrivacyDashboard.StorageLocation.DEVICE_INTERNAL -> R.string.privacy_dashboard_location_device_internal
    PrivacyDashboard.StorageLocation.DEVICE_SHARED -> R.string.privacy_dashboard_location_device
    PrivacyDashboard.StorageLocation.CLOUD_ON_DEMAND -> R.string.privacy_dashboard_location_cloud
}

private fun retentionPolicyRes(category: PrivacyDashboard.Category): Int = when (category) {
    PrivacyDashboard.Category.PROJECT_CONTENT -> R.string.privacy_dashboard_retention_project_content
    PrivacyDashboard.Category.MEDIA_METADATA -> R.string.privacy_dashboard_retention_media_metadata
    PrivacyDashboard.Category.ML_MODELS -> R.string.privacy_dashboard_retention_ml_models
    PrivacyDashboard.Category.APP_PREFERENCES -> R.string.privacy_dashboard_retention_app_preferences
    PrivacyDashboard.Category.TEMPLATE_LIBRARY -> R.string.privacy_dashboard_retention_template_library
    PrivacyDashboard.Category.SETTINGS_RESET_REPORTS -> R.string.privacy_dashboard_retention_settings_reset_reports
    PrivacyDashboard.Category.DIAGNOSTIC_LOGS -> R.string.privacy_dashboard_retention_diagnostic_logs
    PrivacyDashboard.Category.CRASH_RECORDS -> R.string.privacy_dashboard_retention_crash_records
    PrivacyDashboard.Category.PROCESS_EXIT_HISTORY -> R.string.privacy_dashboard_retention_process_exit_history
    PrivacyDashboard.Category.CLOUD_GENERATIVE -> R.string.privacy_dashboard_retention_cloud_generative
    PrivacyDashboard.Category.MEDIAPIPE_METRICS -> R.string.privacy_dashboard_retention_mediapipe_metrics
    PrivacyDashboard.Category.AI_USAGE_LEDGER -> R.string.privacy_dashboard_retention_ai_usage_ledger
    PrivacyDashboard.Category.OPT_IN_TELEMETRY -> R.string.privacy_dashboard_retention_opt_in_telemetry
    PrivacyDashboard.Category.UPDATE_CHECK -> R.string.privacy_dashboard_retention_update_check
}

private fun controlLocationRes(category: PrivacyDashboard.Category): Int = when (category) {
    PrivacyDashboard.Category.PROJECT_CONTENT -> R.string.privacy_dashboard_controls_project_content
    PrivacyDashboard.Category.MEDIA_METADATA -> R.string.privacy_dashboard_controls_media_metadata
    PrivacyDashboard.Category.ML_MODELS -> R.string.privacy_dashboard_controls_ml_models
    PrivacyDashboard.Category.APP_PREFERENCES -> R.string.privacy_dashboard_controls_app_preferences
    PrivacyDashboard.Category.TEMPLATE_LIBRARY -> R.string.privacy_dashboard_controls_template_library
    PrivacyDashboard.Category.SETTINGS_RESET_REPORTS -> R.string.privacy_dashboard_controls_settings_reset_reports
    PrivacyDashboard.Category.DIAGNOSTIC_LOGS -> R.string.privacy_dashboard_controls_diagnostic_logs
    PrivacyDashboard.Category.CRASH_RECORDS -> R.string.privacy_dashboard_controls_crash_records
    PrivacyDashboard.Category.PROCESS_EXIT_HISTORY -> R.string.privacy_dashboard_controls_process_exit_history
    PrivacyDashboard.Category.CLOUD_GENERATIVE -> R.string.privacy_dashboard_controls_cloud_generative
    PrivacyDashboard.Category.MEDIAPIPE_METRICS -> R.string.privacy_dashboard_controls_mediapipe_metrics
    PrivacyDashboard.Category.AI_USAGE_LEDGER -> R.string.privacy_dashboard_controls_ai_usage_ledger
    PrivacyDashboard.Category.OPT_IN_TELEMETRY -> R.string.privacy_dashboard_controls_opt_in_telemetry
    PrivacyDashboard.Category.UPDATE_CHECK -> R.string.privacy_dashboard_controls_update_check
}

private fun controlSummaryRes(entry: DashboardEntry): Int = when {
    entry.controls.canExport && entry.controls.canDelete && entry.controls.hasOptOut -> R.string.privacy_dashboard_control_export_delete_opt_out
    entry.controls.canExport && entry.controls.canDelete -> R.string.privacy_dashboard_control_export_delete
    entry.controls.canExport && entry.controls.hasOptOut -> R.string.privacy_dashboard_control_export_opt_out
    entry.controls.canDelete && entry.controls.hasOptOut -> R.string.privacy_dashboard_control_delete_opt_out
    entry.controls.canExport -> R.string.privacy_dashboard_control_export
    entry.controls.canDelete -> R.string.privacy_dashboard_control_delete
    entry.controls.hasOptOut -> R.string.privacy_dashboard_control_opt_out
    else -> R.string.privacy_dashboard_control_read_only
}

@Composable
private fun sectionAccent(section: Section): Color = when (section) {
    Section.CLOUD_AND_TELEMETRY -> DirectorXAccents.Peach
    Section.BUNDLED_APP_CONTENT -> DirectorXAccents.Green
    Section.ON_DEVICE_COLLECTED -> DirectorXAccents.Sky
    Section.ON_DEVICE_OPT_IN -> DirectorXAccents.Green
}
