package com.xnotes.ailasso.core

/**
 * The full chain behind the [Recognizer] interface: render, preprocess, encode, decode, detokenise. Pure Kotlin;
 * the encoder/decoder come from [MathEncoder] / [MathDecoder], so tests script them and [OnnxRecognizer] backs them
 * with ONNX Runtime.
 */
class PipelineRecognizer(encoder: MathEncoder, decoder: MathDecoder, private val tokenizer: LatexTokenizer) : Recognizer {
    private val loop = LatexDecoder(encoder, decoder)

    override suspend fun recognize(input: RecognitionInput): RecognitionResult = recognizeBlocking(input)

    fun recognizeBlocking(input: RecognitionInput): RecognitionResult {
        if (input.strokes.isEmpty()) return RecognitionResult.EMPTY
        val pixels = Preprocessor.preprocess(StrokeColourRenderer.render(input.strokes))
        val r = if (input.beams > 1) loop.beam(pixels, input.beams) else loop.greedy(pixels)
        return RecognitionResult(tokenizer.decode(r.ids), r.meanProb, r.meanLogProb, r.ids)
    }
}
