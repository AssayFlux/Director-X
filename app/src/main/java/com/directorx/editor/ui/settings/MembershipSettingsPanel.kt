package com.directorx.editor.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.directorx.editor.R
import com.directorx.editor.engine.billing.BillingOffer
import com.directorx.editor.engine.billing.SubscriptionTier

@Composable
private fun MembershipFeatureGroup(
    title: String,
    description: String,
    features: List<String>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall)
            features.forEach { feature ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("•", color = MaterialTheme.colorScheme.primary)
                    Text(feature, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun MembershipPlanComparison() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("What each plan includes", style = MaterialTheme.typography.titleLarge)
        Text(
            "Paid plans include the lower-tier features. Actual export formats also depend on device encoder support; AI tools require their compatible model and media input.",
            style = MaterialTheme.typography.bodySmall,
        )
        MembershipFeatureGroup(
            title = "Free",
            description = "Core editing and standard export, with the Director X watermark.",
            features = listOf(
                "Timeline editing, project management, text, overlays and transitions",
                "Standard effects: colour adjustments, filters, blur, distortion, chroma key, speed and reverse",
                "Standard background removal",
                "Standard audio mixer and audio effects",
                "Scene detection, smart crop, auto colour and standard stabilisation",
                "Denoise, motion tracking and built-in AI stabilisation",
                "Export up to 720p at 30 fps, H.264 and Medium quality",
            ),
        )
        MembershipFeatureGroup(
            title = "Plus",
            description = "Everything in Free, with watermark-free export and advanced everyday editing.",
            features = listOf(
                "Watermark-free export while Plus is active",
                "Export up to Full HD (1080p) at 60 fps; supported codec choices",
                "Premium colour-grading and LUT workflows",
                "Advanced keyframes and speed curves",
                "Limited advanced AI per clip: captions up to 10 min, standard Udnie style transfer up to 2 min, face tracking up to 5 min and smart reframe up to 10 min",
                "Plus limits apply per run; Pro removes these subscription-level AI duration caps",
            ),
        )
        MembershipFeatureGroup(
            title = "Pro",
            description = "Everything in Plus, with professional delivery and advanced AI workflows.",
            features = listOf(
                "Export up to 8K where the device supports it, at up to 60 fps",
                "HDR export/preservation where supported",
                "Batch export and audio stem export",
                "Professional audio mastering presets",
                "All high-end AI tools and models, with no Plus per-run duration caps",
                "AI upscaling, video upscaling, frame interpolation and LaMa object removal",
                "SAM 2.1 Tap-to-Segment, MODNet premium matting and AI background replacement",
                "SigLIP2 semantic vision analysis and the optional Granite 3.3 2B AI editing planner",
                "Advanced neural style transfer and premium AI model workflows",
            ),
        )
        MembershipFeatureGroup(
            title = "Watermark-free export pass",
            description = "A separate monthly add-on for Free users. It removes only the export watermark; it does not include Plus or Pro editing features.",
            features = listOf("Monthly access; the live price is supplied by Google Play."),
        )
    }
}

@Composable
fun MembershipSettingsPanel(
    viewModel: MembershipViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var secretCode by remember { mutableStateOf("") }
    var adminTier by rememberSaveable { mutableStateOf("PLUS") }
    var durationDays by rememberSaveable { mutableStateOf("30") }
    var revokeCode by remember { mutableStateOf("") }
    var showDeleteConfirmation by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.membership_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            when {
                state.backendAvailable == true -> stringResource(R.string.membership_checked_service)
                state.backendConfigured && state.backendAvailable == false ->
                    state.backendMessage ?: stringResource(R.string.membership_backend_unavailable)
                state.backendConfigured -> stringResource(R.string.membership_backend_checking)
                else -> stringResource(R.string.membership_not_configured)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.backendAvailable == false) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            when (state.playBillingAvailable) {
                true -> stringResource(R.string.membership_play_billing_connected)
                false -> state.playBillingMessage ?: stringResource(R.string.membership_play_billing_unavailable)
                null -> stringResource(R.string.membership_play_billing_checking)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.playBillingAvailable == false) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.customerUid?.let { uid ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.membership_account_id), style = MaterialTheme.typography.labelMedium)
                    Text(uid, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { clipboard.setText(AnnotatedString(uid)) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.membership_copy_account_id))
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.membership_current_plan), style = MaterialTheme.typography.titleMedium)
                Text(
                    when (state.tier) {
                        SubscriptionTier.PRO -> stringResource(R.string.membership_tier_pro)
                        SubscriptionTier.PLUS -> stringResource(R.string.membership_tier_plus)
                        SubscriptionTier.FREE -> stringResource(R.string.membership_tier_free)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                )
                state.expiresAt?.let { Text(stringResource(R.string.membership_access_through_format, it), style = MaterialTheme.typography.bodySmall) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { viewModel.restore() }, enabled = state.backendConfigured && state.customerUid != null && !state.busy) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.membership_restore_purchases))
                    }
                    if (state.tier != SubscriptionTier.FREE) {
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://play.google.com/store/account/subscriptions?package=com.directorx.editor")
                                )
                            )
                        }) { Text(stringResource(R.string.membership_manage_subscription)) }
                    }
                    if (state.busy) {
                        Spacer(Modifier.width(12.dp))
                        CircularProgressIndicator()
                    }
                }
            }
        }

        if (state.tier == SubscriptionTier.FREE) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val rentalExpiresAt = state.rentalExpiresAt
                    Text(stringResource(R.string.membership_watermark_pass_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.membership_watermark_pass_description), style = MaterialTheme.typography.bodySmall)
                    if (state.watermarkFreeExport && rentalExpiresAt != null) {
                        Text(
                            stringResource(R.string.membership_watermark_pass_active_until, rentalExpiresAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        val offer = state.watermarkOffer
                        if (offer == null) {
                            Text(stringResource(R.string.membership_watermark_pass_unavailable), style = MaterialTheme.typography.bodySmall)
                        } else {
                            Button(
                                enabled = state.backendConfigured && !state.busy,
                                onClick = { (context as? Activity)?.let { viewModel.purchaseWatermarkFreeSubscription(it) } },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.membership_watermark_pass_subscribe, offer.formattedPrice))
                            }
                        }
                    }
                }
            }
        }

        MembershipPlanComparison()

        Text(stringResource(R.string.membership_choose_subscription), style = MaterialTheme.typography.titleLarge)
        val orderedOffers = state.offers.sortedWith(
            compareBy<BillingOffer>({ if (it.basePlanId.startsWith("plus-")) 0 else 1 }, { it.basePlanId })
        )
        var selectedBasePlanId by rememberSaveable { mutableStateOf("plus-monthly") }
        val selectedOffer = orderedOffers.firstOrNull { it.basePlanId == selectedBasePlanId }
            ?: orderedOffers.firstOrNull()
        if (orderedOffers.isEmpty()) {
            Text(stringResource(R.string.membership_plans_unavailable))
        }
        orderedOffers.forEach { offer ->
            val selected = offer.basePlanId == selectedOffer?.basePlanId
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !state.busy) { selectedBasePlanId = offer.basePlanId },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { selectedBasePlanId = offer.basePlanId },
                        enabled = !state.busy,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (offer.basePlanId.startsWith("pro-")) stringResource(R.string.membership_tier_pro)
                            else stringResource(R.string.membership_tier_plus),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (offer.basePlanId.endsWith("-yearly")) stringResource(R.string.membership_plan_yearly)
                            else stringResource(R.string.membership_plan_monthly),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(offer.formattedPrice, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        selectedOffer?.let { offer ->
            Button(
                enabled = state.backendConfigured && !state.busy,
                onClick = {
                    (context as? Activity)?.let { viewModel.purchase(it, offer.productId, offer.basePlanId) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.membership_subscribe))
                    Text(offer.formattedPrice)
                }
            }
        }

        Text(stringResource(R.string.membership_redeem_title), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = secretCode,
            onValueChange = { secretCode = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.membership_secret_code)) },
            singleLine = true,
            enabled = state.backendConfigured && !state.busy,
        )
        Button(
            onClick = { viewModel.redeem(secretCode) { secretCode = "" } },
            enabled = state.backendConfigured && secretCode.isNotBlank() && !state.busy,
        ) { Text(stringResource(R.string.membership_redeem_code)) }

        state.message?.let {
            Text(it, color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }


        if (state.customerUid != null) {
            TextButton(
                onClick = { showDeleteConfirmation = true },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.membership_delete_account), color = MaterialTheme.colorScheme.error) }
        }
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text(stringResource(R.string.membership_delete_account_title)) },
                text = { Text(stringResource(R.string.membership_delete_account_warning)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteConfirmation = false
                            viewModel.deleteAccount()
                        },
                        enabled = !state.busy,
                    ) { Text(stringResource(R.string.membership_delete_account_confirm), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmation = false }) {
                        Text(stringResource(R.string.membership_cancel_delete))
                    }
                },
            )
        }

        if (state.issuedCodes.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.membership_new_codes_title), style = MaterialTheme.typography.titleMedium)
                    state.issuedCodes.forEach { code ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(code, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { clipboard.setText(AnnotatedString(code)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.membership_copy_code))
                            }
                        }
                    }
                }
            }
        }

        if (state.isAdmin) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.membership_admin_tools), style = MaterialTheme.typography.titleLarge)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.membership_generate_codes), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { adminTier = "PLUS" }) { Text(if (adminTier == "PLUS") stringResource(R.string.membership_tier_plus_selected) else stringResource(R.string.membership_tier_plus)) }
                        TextButton(onClick = { adminTier = "PRO" }) { Text(if (adminTier == "PRO") stringResource(R.string.membership_tier_pro_selected) else stringResource(R.string.membership_tier_pro)) }
                    }
                    OutlinedTextField(
                        value = durationDays, onValueChange = { durationDays = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.membership_validity_days)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = !state.busy && (durationDays.toIntOrNull() ?: 0) in 1..3650,
                        onClick = { viewModel.generate(adminTier, durationDays.toInt(), 1) },
                    ) { Text(stringResource(R.string.membership_generate_code_button)) }
                    Text(stringResource(R.string.membership_single_code_note), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = revokeCode, onValueChange = { revokeCode = it },
                        label = { Text(stringResource(R.string.membership_code_to_revoke)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = !state.busy && revokeCode.isNotBlank(),
                        onClick = { viewModel.revoke(revokeCode) { revokeCode = "" } },
                    ) { Text(stringResource(R.string.membership_revoke_code)) }
                }
            }
        }
    }
}
