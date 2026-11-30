package com.xnotes.ailasso

import android.content.ClipData
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.xnotes.ailasso.core.InstallError
import com.xnotes.ailasso.core.ModelBundle

/**
 * Shown when the AI button is tapped and no model is installed: where to get it (release page, selectable, copyable,
 * tappable), import from a file, why it is not bundled, and (debug builds only) a direct download.
 */
@Composable
internal fun ModelMissingDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val state by AiLasso.setupState.collectAsState()
    val busy = state is SetupState.Working
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                AiLasso.importModel {
                    checkNotNull(context.contentResolver.openInputStream(uri)) { "cannot open $uri" }
                }
            }
        }
    val copied = stringResource(R.string.model_link_copied)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.model_missing_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.model_missing_body), style = MaterialTheme.typography.bodyMedium)
                SelectionContainer {
                    Text(
                        ModelBundle.RELEASE_PAGE_URL,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().clickable { uriHandler.openUri(ModelBundle.RELEASE_PAGE_URL) },
                    )
                }
                TextButton(onClick = {
                    copyText(context, "model link", ModelBundle.RELEASE_PAGE_URL)
                    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.model_link_copy)) }
                Button(onClick = {
                    picker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.model_import))
                }
                Text(stringResource(R.string.model_license_note), style = MaterialTheme.typography.bodySmall)
                if (AiLasso.canDownload) {
                    OutlinedButton(onClick = { AiLasso.downloadModel() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.model_get_direct))
                    }
                    Text(stringResource(R.string.model_get_direct_note), style = MaterialTheme.typography.labelSmall)
                }
                SetupStatus(state)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ai_close)) } },
    )
}

@Composable
private fun SetupStatus(state: SetupState) {
    when (state) {
        is SetupState.Working ->
            Column(Modifier.padding(top = 4.dp)) {
                Text(
                    stringResource(if (state.downloading) R.string.model_downloading else R.string.model_importing),
                    style = MaterialTheme.typography.bodySmall,
                )
                LinearProgressIndicator(progress = { state.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        is SetupState.Failed ->
            Text(failureText(state), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        else -> Unit
    }
}

@Composable
private fun failureText(f: SetupState.Failed): String = when (f.error) {
    InstallError.NOT_A_ZIP -> stringResource(R.string.model_error_not_zip)
    InstallError.ZIP_HASH_MISMATCH -> stringResource(R.string.model_error_wrong_file)
    InstallError.BAD_ENTRY, InstallError.MISSING_FILE -> stringResource(R.string.model_error_bad_contents)
    InstallError.FILE_HASH_MISMATCH -> stringResource(R.string.model_error_corrupt)
    InstallError.IO, null -> stringResource(R.string.model_error_io, f.detail)
}

internal fun copyText(context: android.content.Context, label: String, text: String) {
    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
