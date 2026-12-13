package com.directorx.editor.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.directorx.editor.engine.billing.SubscriptionTier

@Composable
fun MembershipSettingsPanel(
    viewModel: MembershipViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var secretCode by rememberSaveable { mutableStateOf("") }
    var adminTier by rememberSaveable { mutableStateOf("PLUS") }
    var durationDays by rememberSaveable { mutableStateOf("30") }
    var codeCount by rememberSaveable { mutableStateOf("1") }
    var revokeCode by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Director X Membership", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            if (state.backendConfigured) "Membership is checked against the Director X secure service."
            else "Payment services are not configured for this build yet.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Current plan", style = MaterialTheme.typography.titleMedium)
                Text(
                    when (state.tier) {
                        SubscriptionTier.PRO -> "Director X Pro"
                        SubscriptionTier.PLUS -> "Director X Plus"
                        SubscriptionTier.FREE -> "Free"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                )
                state.expiresAt?.let { Text("Access through: $it", style = MaterialTheme.typography.bodySmall) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = viewModel::restore, enabled = state.backendConfigured && !state.busy) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Restore purchases")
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
                        }) { Text("Manage subscription") }
                    }
                    if (state.busy) {
                        Spacer(Modifier.width(12.dp))
                        CircularProgressIndicator()
                    }
                }
            }
        }

        Text("Choose a subscription", style = MaterialTheme.typography.titleLarge)
        val orderedOffers = state.offers.sortedWith(compareBy({ it.productId }, { it.basePlanId }))
        if (orderedOffers.isEmpty()) {
            Text("Subscription plans appear here when Play Console products are configured and available to this tester.")
        }
        orderedOffers.forEach { offer ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (offer.productId == "directorx_pro") "Director X Pro" else "Director X Plus", fontWeight = FontWeight.SemiBold)
                        Text(if (offer.basePlanId == "yearly") "Yearly" else "Monthly", style = MaterialTheme.typography.bodySmall)
                        Text(offer.formattedPrice, style = MaterialTheme.typography.titleMedium)
                    }
                    Button(
                        enabled = state.backendConfigured && !state.busy,
                        onClick = {
                            (context as? Activity)?.let { viewModel.purchase(it, offer.productId, offer.basePlanId) }
                        },
                    ) { Text("Subscribe") }
                }
            }
        }

        Text("Redeem a secret code", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = secretCode,
            onValueChange = { secretCode = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Secret code") },
            singleLine = true,
            enabled = state.backendConfigured && !state.busy,
        )
        Button(
            onClick = { viewModel.redeem(secretCode) },
            enabled = state.backendConfigured && secretCode.isNotBlank() && !state.busy,
        ) { Text("Redeem code") }

        state.message?.let {
            Text(it, color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }

        if (state.issuedCodes.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("New codes — copy and store securely", style = MaterialTheme.typography.titleMedium)
                    state.issuedCodes.forEach { code ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(code, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { clipboard.setText(AnnotatedString(code)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy code")
                            }
                        }
                    }
                }
            }
        }

        if (state.isAdmin) {
            Spacer(Modifier.height(8.dp))
            Text("Administrator tools", style = MaterialTheme.typography.titleLarge)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Generate secret codes", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { adminTier = "PLUS" }) { Text(if (adminTier == "PLUS") "✓ Plus" else "Plus") }
                        TextButton(onClick = { adminTier = "PRO" }) { Text(if (adminTier == "PRO") "✓ Pro" else "Pro") }
                    }
                    OutlinedTextField(
                        value = durationDays, onValueChange = { durationDays = it.filter(Char::isDigit).take(4) },
                        label = { Text("Validity in days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = codeCount, onValueChange = { codeCount = it.filter(Char::isDigit).take(3) },
                        label = { Text("Number of codes (1–100)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = !state.busy && (durationDays.toIntOrNull() ?: 0) in 1..3650 &&
                            (codeCount.toIntOrNull() ?: 0) in 1..100,
                        onClick = { viewModel.generate(adminTier, durationDays.toInt(), codeCount.toInt()) },
                    ) { Text("Generate codes") }
                    Text("Codes are shown only once. The redemption window is 30 days.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = revokeCode, onValueChange = { revokeCode = it },
                        label = { Text("Code to revoke") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = !state.busy && revokeCode.isNotBlank(),
                        onClick = { viewModel.revoke(revokeCode) },
                    ) { Text("Revoke code") }
                }
            }
        }
    }
}
