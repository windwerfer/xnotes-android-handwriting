package com.xnotes.ailasso

import com.xnotes.ailasso.core.FormulaAlternative
import com.xnotes.ailasso.core.InkStroke
import com.xnotes.ailasso.core.RecognitionInput
import com.xnotes.ailasso.core.Recognizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** What the result sheet shows. */
sealed interface ResultState {
    data object Idle : ResultState

    data class Running(val strokes: Int) : ResultState

    data class Done(
        val latex: String,
        val confidence: Double,
        val millis: Long,
        val strokes: Int,
        /** Beam top-k, best first; empty while the recogniser only runs greedy (step b of the formula roadmap). */
        val alternatives: List<FormulaAlternative> = emptyList(),
    ) : ResultState

    /** Nothing usable was selected (no strokes) or the model returned nothing. */
    data class Empty(val strokes: Int) : ResultState

    data class Failed(val message: String) : ResultState
}

/**
 * Runs one recognition off the UI thread and publishes the [ResultState]. No Android types: tests drive it with a
 * `FakeRecognizer`, a test dispatcher and a fake clock ([nowMs]).
 */
class ResultPresenter(
    private val recognizer: suspend () -> Recognizer,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nowMs: () -> Long = { System.nanoTime() / NANOS_PER_MS },
) {
    private val mutableState = MutableStateFlow<ResultState>(ResultState.Idle)
    val state: StateFlow<ResultState> = mutableState

    suspend fun recognize(strokes: List<InkStroke>) {
        if (strokes.isEmpty()) {
            mutableState.value = ResultState.Empty(0)
            return
        }
        mutableState.value = ResultState.Running(strokes.size)
        try {
            val started = nowMs()
            val r = withContext(dispatcher) { recognizer().recognize(RecognitionInput(strokes)) }
            val millis = nowMs() - started
            mutableState.value =
                if (r.latex.isBlank()) {
                    ResultState.Empty(strokes.size)
                } else {
                    ResultState.Done(r.latex, r.confidence, millis, strokes.size)
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            mutableState.value = ResultState.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun dismiss() {
        mutableState.value = ResultState.Idle
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}
