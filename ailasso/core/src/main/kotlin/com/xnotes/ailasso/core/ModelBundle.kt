package com.xnotes.ailasso.core

/**
 * The one place that knows the model distribution bundle (see MODELS.md). The weights are CC BY-NC-SA and are never
 * committed or bundled in the APK; the user installs them at runtime and we verify them against these hashes.
 */
object ModelBundle {
    /** Placeholder: no release asset is published yet (open question in HANDOFF.md). */
    const val DOWNLOAD_URL =
        "https://github.com/windwerfer/handwritten-math-latex/releases/download/v5-onnx/handwriter-v5-colour-onnx.zip"

    const val ZIP_NAME = "handwriter-v5-colour-onnx.zip"
    const val ZIP_SHA256 = "9bd32d0a8d148bd896220753421a40d6c025154fc55f0babe87856d62bc73748"
    const val ZIP_BYTES = 40_168_555L

    const val ENCODER = "encoder_fp16.onnx"
    const val DECODER = "decoder_fp16.onnx"
    const val TOKENIZER = "tokenizer.json"

    /** File name in the zip -> SHA-256 of its contents. */
    val FILE_SHA256: Map<String, String> =
        mapOf(
            ENCODER to "edc5925128c631c93c92d76068c4b4f361c52cf4c14b42e5fc2279204a72a456",
            DECODER to "c37ce4ed9d72fa0e61b11793def83dd6379f30883acbc8114ecba3a75378d90c",
            TOKENIZER to "1240f9d178e1ad2a0076fe95ba62e332871c702accdd5ce3ae3ef33ffd6c3a1e",
        )
}
