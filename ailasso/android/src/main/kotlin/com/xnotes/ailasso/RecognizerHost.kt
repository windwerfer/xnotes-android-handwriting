package com.xnotes.ailasso

import com.xnotes.ailasso.core.FakeRecognizer
import com.xnotes.ailasso.core.ModelStore
import com.xnotes.ailasso.core.OnnxRecognizer
import com.xnotes.ailasso.core.RecognitionResult
import com.xnotes.ailasso.core.Recognizer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Thrown when this build has no ONNX Runtime (release builds, until the feature ships; D6). */
class EngineUnavailableException(cause: Throwable) : IllegalStateException("AI engine is not included in this build", cause)

/**
 * Loads the ONNX sessions once on first use and reuses them (the encoder and decoder together hold ~40 MB).
 * Greedy decoding, up to 4 intra-op threads. In debug builds the settings can swap in [FakeRecognizer].
 */
class RecognizerHost(private val store: ModelStore, private val settings: AiLassoSettings) {
    private val lock = Mutex()
    private var onnx: OnnxRecognizer? = null
    private val fake = FakeRecognizer { RecognitionResult("x^{2}+1", FAKE_CONFIDENCE, 0.0, emptyList()) }

    /** Whether a recognition can run now: the fake is on (debug), or the model is installed and verified. */
    fun isReady(): Boolean = (BuildConfig.DEBUG && settings.useFake) || store.isInstalled()

    suspend fun get(): Recognizer {
        if (BuildConfig.DEBUG && settings.useFake) return fake
        lock.withLock {
            onnx?.let { return it }
            try {
                return OnnxRecognizer.open(store.dir).also { onnx = it }
            } catch (e: LinkageError) {
                throw EngineUnavailableException(e)
            }
        }
    }

    /** Drops the loaded sessions (after an uninstall or re-install). */
    suspend fun release() {
        lock.withLock {
            onnx?.close()
            onnx = null
        }
    }

    private companion object {
        const val FAKE_CONFIDENCE = 0.97
    }
}
