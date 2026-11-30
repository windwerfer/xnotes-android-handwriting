package com.xnotes.ailasso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/** Host composable: the host app composes this once next to the AI toolbar button; it shows whichever dialog is due. */
@Composable
fun AiLassoDialogs() {
    val dialog by AiLasso.dialog.collectAsState()
    when (dialog) {
        AiDialog.MODEL_MISSING -> ModelMissingDialog(AiLasso::dismissDialog)
        AiDialog.RESULT -> ResultDialog(AiLasso::dismissDialog)
        AiDialog.NONE -> Unit
    }
}
