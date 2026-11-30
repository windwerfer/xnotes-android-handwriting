package com.xnotes.mathrec

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Real fp16 model through desktop ONNX Runtime, from ink to LaTeX. Skipped when the model directory is absent:
 * set `-Dmathrec.model.dir=` or env `MATHREC_MODEL_DIR` (default /workspace/xnotes-model/v5-colour).
 */
class EndToEndTest {

    @Test fun reproducesThePythonTokenIds() {
        val dir = MathRecFixtures.modelDir()
        assumeTrue("model dir not found (set MATHREC_MODEL_DIR)", dir != null)
        dir!!
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) }
        env.createSession(File(dir, "encoder_fp16.onnx").path, opts).use { enc ->
            env.createSession(File(dir, "decoder_fp16.onnx").path, opts).use { dec ->
                val encoder = MathEncoder { px ->
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(px), longArrayOf(1, 3, 384, 384)).use { t ->
                        enc.run(mapOf("pixel_values" to t)).use { r ->
                            val out = (r[0] as OnnxTensor).floatBuffer
                            FloatArray(out.remaining()).also { out.get(it) }
                        }
                    }
                }
                val decoder = MathDecoder { memory, prefix ->
                    OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(prefix.size) { prefix[it].toLong() }), longArrayOf(1, prefix.size.toLong())).use { ids ->
                        OnnxTensor.createTensor(env, FloatBuffer.wrap(memory), longArrayOf(1, 144, 384)).use { h ->
                            dec.run(mapOf("input_ids" to ids, "encoder_hidden_states" to h)).use { r ->
                                val lg = (r[0] as OnnxTensor).floatBuffer
                                val vocab = lg.remaining() / prefix.size
                                FloatArray(vocab) { lg.get((prefix.size - 1) * vocab + it) }
                            }
                        }
                    }
                }
                val tok = LatexTokenizer.parse(File(dir, "tokenizer.json").readText())
                val decoderLoop = LatexDecoder(encoder, decoder)
                for (name in MathRecFixtures.names) {
                    val px = Preprocessor.preprocess(StrokeColourRenderer.render(MathRecFixtures.ink(name)))
                    val r = decoderLoop.greedy(px)
                    println("$name ids=${r.ids} latex=${tok.decode(r.ids)} meanProb=${"%.3f".format(r.meanProb)} meanLogProb=${"%.3f".format(r.meanLogProb)}")
                    assertEquals(name, MathRecFixtures.ids(name), r.ids)
                    assertEquals(name, MathRecFixtures.meta(name).getString("latex"), tok.decode(r.ids))
                }
            }
        }
    }
}
