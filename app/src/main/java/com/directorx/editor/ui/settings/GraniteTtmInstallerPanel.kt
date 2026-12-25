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
import androidx.compose.ui.res.stringResource
import com.directorx.editor.R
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
        mutableStateOf(if (installed) R.string.settings_granite_ttm_installed else R.string.settings_granite_ttm_not_installed)
    }
    val scope = rememberCoroutineScope()
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        modelUri = it
    }
    val manifestPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        manifestUri = it
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_granite_ttm_title))
        Text(stringResource(R.string.settings_granite_ttm_description))
        OutlinedButton(
            onClick = { modelPicker.launch(arrayOf("application/octet-stream", "application/onnx", "*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (modelUri == null) R.string.settings_granite_ttm_select_model else R.string.settings_granite_ttm_model_selected))
        }
        OutlinedButton(
            onClick = { manifestPicker.launch(arrayOf("application/json", "text/json", "*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (manifestUri == null) R.string.settings_granite_ttm_select_manifest else R.string.settings_granite_ttm_manifest_selected))
        }
        Button(
            onClick = {
                val model = modelUri ?: return@Button
                val manifest = manifestUri ?: return@Button
                scope.launch {
                    busy = true
                    message = R.string.settings_granite_ttm_installing
                    val success = onInstall(model, manifest)
                    busy = false
                    message = if (success) R.string.settings_granite_ttm_success else R.string.settings_granite_ttm_failed
                    if (success) {
                        modelUri = null
                        manifestUri = null
                    }
                }
            },
            enabled = !busy && modelUri != null && manifestUri != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (busy) R.string.settings_granite_ttm_installing else R.string.settings_granite_ttm_install))
        }
        Text(stringResource(message))
    }
}
