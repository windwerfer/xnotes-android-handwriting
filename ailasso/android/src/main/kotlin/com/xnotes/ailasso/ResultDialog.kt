package com.xnotes.ailasso

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.Latex
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import kotlin.math.roundToInt

/** The recognition result: rendered preview, selectable LaTeX, confidence and timing, Copy LaTeX / Close. */
@Composable
internal fun ResultDialog(onDismiss: () -> Unit) {
    val state by AiLasso.resultState.collectAsState()
    val context = LocalContext.current
    val copied = stringResource(R.string.result_copied)
    val done = state as? ResultState.Done
    val replaceError by AiLasso.replaceError.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.result_title)) },
        text = { ResultBody(state, replaceError) },
        confirmButton = {
            Row {
                if (done != null) {
                    if (AiLasso.canReplace) {
                        TextButton(onClick = AiLasso::replaceWithResult) { Text(stringResource(R.string.result_replace)) }
                    }
                    TextButton(onClick = {
                        copyText(context, "LaTeX", done.latex)
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.result_copy)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ai_close)) }
            }
        },
    )
}

@Composable
private fun ResultBody(state: ResultState, replaceError: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        when (state) {
            is ResultState.Done -> {
                // The preview comes from the app's own LaTeX renderer; the text below is the source of truth.
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Latex(
                        latex = state.latex,
                        config = LatexConfig(
                            fontSize = 26.sp,
                            theme = LatexTheme.light(color = MaterialTheme.colorScheme.onSurface, backgroundColor = Color.Transparent),
                        ),
                    )
                }
                Text(stringResource(R.string.result_latex), style = MaterialTheme.typography.labelSmall)
                SelectionContainer {
                    Text(state.latex, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    stringResource(R.string.result_stats, (state.confidence * PERCENT).roundToInt(), state.millis, state.strokes),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (replaceError) {
                    Text(stringResource(R.string.result_replace_failed), color = MaterialTheme.colorScheme.error)
                }
            }
            is ResultState.Running ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.padding(4.dp))
                    Text(stringResource(R.string.result_running, state.strokes))
                }
            is ResultState.Empty -> Text(stringResource(R.string.result_empty))
            is ResultState.Failed -> Text(stringResource(R.string.result_failed, state.message), color = MaterialTheme.colorScheme.error)
            ResultState.Idle -> Unit
        }
    }
}

private const val PERCENT = 100
