package com.directorx.editor.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Owner-driven import flow for the validated Granite TTM-R2 ONNX export.
 * The model is never downloaded or installed without an explicit user action.
 */
@Composable
internal fun GraniteTtmInstallerPanel(
    installed: Boolean,
    onInstall: suspend (Uri, Uri) -> Boolean,
    modifier: Modifier = Modifier,
) {
    var modelUri by remember { mutableStateOf<Uri?>(null) }
    var manifestUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember {
        mutableStateOf(if (installed) "Granite TTM-R2 is installed and verified." else "Optional memory forecasting model is not installed.")
    }
    val scope = rememberCoroutineScope()
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        modelUri = it
    }
    val manifestPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        manifestUri = it
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Granite TTM-R2 memory forecasting")
        Text("Download the validated ONNX model and manifest from the manual Granite TTM-R2 Actions run. Select both files here. Installation verifies the pinned checkpoint identity, export contract and ONNX SHA-256 before enabling inference. Forecasts remain advisory; native MAAM admission stays authoritative.")
        OutlinedButton(
            onClick = { modelPicker.launch(arrayOf("application/octet-stream", "application/onnx", "*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (modelUri == null) "Select model.onnx" else "Model selected")
        }
        OutlinedButton(
            onClick = { manifestPicker.launch(arrayOf("application/json", "text/json", "*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (manifestUri == null) "Select model.onnx.manifest.json" else "Manifest selected")
        }
        Button(
            onClick = {
                val model = modelUri ?: return@Button
                val manifest = manifestUri ?: return@Button
                scope.launch {
                    busy = true
                    message = "Verifying and installing Granite TTM-R2…"
                    val success = onInstall(model, manifest)
                    busy = false
                    message = if (success) "Granite TTM-R2 installed and SHA-256 verified." else "Installation failed. The model or manifest did not pass integrity checks."
                    if (success) {
                        modelUri = null
                        manifestUri = null
                    }
                }
            },
            enabled = !busy && modelUri != null && manifestUri != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (busy) "Installing…" else "Verify and install model")
        }
        Text(message)
    }
}
