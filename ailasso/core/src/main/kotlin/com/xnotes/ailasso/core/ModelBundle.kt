package com.xnotes.ailasso.core

/**
 * The one place that knows the model distribution bundle (see MODELS.md). The weights are CC BY-NC-SA and are never
 * committed or bundled in the APK; the user installs them at runtime and we verify them against these hashes.
 */
object ModelBundle {
    /** The release page shown to the user (they can download the zip from there and import it). */
    const val RELEASE_PAGE_URL = "https://github.com/windwerfer/handwritten-math-latex/releases/tag/model-v5"

    /** Direct asset URL, used only by the debug-build "Get AI model directly" button. */
    const val DOWNLOAD_URL =
        "https://github.com/windwerfer/handwritten-math-latex/releases/download/model-v5/handwriter-v5-fp16.zip"

    const val ZIP_NAME = "handwriter-v5-fp16.zip"
    const val ZIP_SHA256 = "fa5110bf6a0218c6102465caf86c426e89f147cc081750b52c23ea2a6f7013ba"
    const val ZIP_BYTES = 37_162_350L

    /** The single top-level folder inside the zip. */
    const val ZIP_FOLDER = "handwriter-v5-fp16"

    /** Checksum list inside the zip, in `sha256sum` format. */
    const val SUMS = "SHA256SUMS"

    const val ENCODER = "encoder_fp16.onnx"
    const val DECODER = "decoder_fp16.onnx"
    const val TOKENIZER = "tokenizer.json"

    /** Every file the zip holds besides [SUMS]; nothing else is unpacked. */
    val DATA_FILES: List<String> =
        listOf(
            ENCODER,
            DECODER,
            TOKENIZER,
            "tokenizer_config.json",
            "special_tokens_map.json",
            "parity.json",
            "MODEL_LICENSE.txt",
        )

    /** The only entry names (files) a bundle may contain. */
    val ALL_FILES: Set<String> = (DATA_FILES + SUMS).toSet()

    /** File name -> SHA-256, pinned in code for the files the recogniser actually loads. */
    val FILE_SHA256: Map<String, String> =
        mapOf(
            ENCODER to "edc5925128c631c93c92d76068c4b4f361c52cf4c14b42e5fc2279204a72a456",
            DECODER to "c37ce4ed9d72fa0e61b11793def83dd6379f30883acbc8114ecba3a75378d90c",
            TOKENIZER to "1240f9d178e1ad2a0076fe95ba62e332871c702accdd5ce3ae3ef33ffd6c3a1e",
        )
}
