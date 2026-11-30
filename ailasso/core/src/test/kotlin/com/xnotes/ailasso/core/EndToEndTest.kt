package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Real fp16 model through desktop ONNX Runtime ([OnnxRecognizer]), from ink to LaTeX. Skipped when the model
 * directory is absent: set `-Pailasso.model.dir=` / env `AILASSO_MODEL_DIR` (default /workspace/xnotes-model/v5-colour).
 */
class EndToEndTest {
    @Test fun reproducesThePythonTokenIdsAndLatex() {
        val dir = GoldenFixtures.modelDir()
        assumeTrue("model dir not found (set AILASSO_MODEL_DIR)", dir != null)
        OnnxRecognizer.open(dir!!).use { rec ->
            for (name in GoldenFixtures.names) {
                val r = rec.recognizeBlocking(RecognitionInput(GoldenFixtures.ink(name)))
                println("$name ids=${r.ids} latex=${r.latex} confidence=${"%.3f".format(r.confidence)}")
                assertEquals(name, GoldenFixtures.ids(name), r.ids)
                assertEquals(name, GoldenFixtures.meta(name).getString("latex"), r.latex)
            }
        }
    }
}
