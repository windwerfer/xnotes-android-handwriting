package com.xnotes.ailasso.core

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * [Recognizer] backed by ONNX Runtime. The `ai.onnxruntime` Java API is identical on desktop and Android, so this
 * class lives in the core and compiles against the desktop artifact (`compileOnly`); the consumer supplies the
 * platform artifact at runtime (docs/agents/decisions.md D6). Loading this class without ORT on the classpath fails,
 * so callers check the model files first and touch it only when they are present.
 */
class OnnxRecognizer private constructor(
    private val encoderSession: OrtSession,
    private val decoderSession: OrtSession,
    tokenizer: LatexTokenizer,
    private val env: OrtEnvironment,
) : Recognizer,
    Closeable {
    private val pipeline = PipelineRecognizer(::encode, ::nextLogits, tokenizer)

    override suspend fun recognize(input: RecognitionInput): RecognitionResult = recognizeBlocking(input)

    fun recognizeBlocking(input: RecognitionInput): RecognitionResult = pipeline.recognizeBlocking(input)

    override fun close() {
        decoderSession.close()
        encoderSession.close()
    }

    private fun encode(pixels: FloatArray): FloatArray = OnnxTensor
        .createTensor(
            env,
            FloatBuffer.wrap(pixels),
            longArrayOf(1, 3, Preprocessor.SIZE.toLong(), Preprocessor.SIZE.toLong()),
        ).use { t ->
            encoderSession.run(mapOf("pixel_values" to t)).use { r ->
                val out = (r[0] as OnnxTensor).floatBuffer
                FloatArray(out.remaining()).also { out.get(it) }
            }
        }

    private fun nextLogits(memory: FloatArray, prefix: IntArray): FloatArray {
        val ids = LongBuffer.wrap(LongArray(prefix.size) { prefix[it].toLong() })
        return OnnxTensor.createTensor(env, ids, longArrayOf(1, prefix.size.toLong())).use { idTensor ->
            OnnxTensor.createTensor(env, FloatBuffer.wrap(memory), longArrayOf(1, MEMORY_TOKENS, MEMORY_DIM)).use { h ->
                decoderSession.run(mapOf("input_ids" to idTensor, "encoder_hidden_states" to h)).use { r ->
                    val logits = (r[0] as OnnxTensor).floatBuffer
                    val vocab = logits.remaining() / prefix.size
                    FloatArray(vocab) { logits.get((prefix.size - 1) * vocab + it) }
                }
            }
        }
    }

    companion object {
        private const val MEMORY_TOKENS = 144L
        private const val MEMORY_DIM = 384L

        /** Opens the fp16 encoder/decoder and `tokenizer.json` from [modelDir]; throws if a file is missing. */
        fun open(modelDir: File, threads: Int = minOf(4, Runtime.getRuntime().availableProcessors())): OnnxRecognizer {
            val files = listOf(ModelBundle.ENCODER, ModelBundle.DECODER, ModelBundle.TOKENIZER).map { File(modelDir, it) }
            files.firstOrNull { !it.isFile }?.let { throw java.io.FileNotFoundException(it.path) }
            val env = OrtEnvironment.getEnvironment()
            // No usage telemetry from ONNX Runtime (its Android startup provider is also removed in the manifest).
            runCatching { env.setTelemetry(false) }
            val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads) }
            val enc = env.createSession(files[0].path, opts)
            val dec = env.createSession(files[1].path, opts)
            return OnnxRecognizer(enc, dec, LatexTokenizer.parse(files[2].readText()), env)
        }
    }
}
