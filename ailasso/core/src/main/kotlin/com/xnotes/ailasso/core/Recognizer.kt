package com.xnotes.ailasso.core

/** What to recognise: strokes in drawing order, in any consistent unit (the renderer rescales). */
class RecognitionInput(val strokes: List<InkStroke>, val beams: Int = 1)

/**
 * Recognised LaTeX plus how sure the model was. [confidence] is the mean probability of the chosen tokens
 * (0..1, `Recognition.meanProb`), [meanLogProb] the length-normalised log-probability; [ids] are the raw token ids.
 */
class RecognitionResult(val latex: String, val confidence: Double, val meanLogProb: Double, val ids: List<Int>) {
    companion object {
        val EMPTY = RecognitionResult("", 0.0, 0.0, emptyList())
    }
}

/** Layer 2: ink in, LaTeX out. Implementations may block; callers pick the dispatcher. */
interface Recognizer {
    suspend fun recognize(input: RecognitionInput): RecognitionResult
}
