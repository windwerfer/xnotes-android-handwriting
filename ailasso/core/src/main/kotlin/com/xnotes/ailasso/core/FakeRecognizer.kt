package com.xnotes.ailasso.core

/**
 * Scripted [Recognizer] for UI and integration tests: answers [result] (or whatever [respond] returns), records
 * every input, and can fail on demand. Never touches ONNX Runtime.
 */
class FakeRecognizer(
    private val respond: (RecognitionInput) -> RecognitionResult = { RecognitionResult("x^{2}+1", 1.0, 0.0, emptyList()) },
) : Recognizer {
    constructor(result: RecognitionResult) : this({ result })

    val inputs = mutableListOf<RecognitionInput>()

    /** When set, [recognize] throws it (after recording the input). */
    var failure: Throwable? = null

    override suspend fun recognize(input: RecognitionInput): RecognitionResult {
        inputs.add(input)
        failure?.let { throw it }
        return respond(input)
    }
}
