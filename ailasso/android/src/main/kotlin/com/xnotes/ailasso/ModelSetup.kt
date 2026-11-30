package com.xnotes.ailasso

import com.xnotes.ailasso.core.InstallError
import com.xnotes.ailasso.core.ModelInstallException
import com.xnotes.ailasso.core.ModelStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** Progress and outcome of an import or download, for the model-missing dialog. */
sealed interface SetupState {
    data object Idle : SetupState

    /** [fraction] 0..1 over copy + verify + unpack; [downloading] picks the label. */
    data class Working(val fraction: Float, val downloading: Boolean) : SetupState

    data class Failed(val error: InstallError?, val detail: String) : SetupState

    data object Done : SetupState
}

/**
 * Copies a zip from any stream (SAF import, debug download) into a temp file, then lets [ModelStore] verify and
 * install it. Android-free: the caller supplies the stream, tests supply synthetic ones. The temp copy is always
 * deleted.
 */
class ModelSetup(private val store: ModelStore, private val tempDir: File, private val expectedBytes: Long) {
    private val mutableState = MutableStateFlow<SetupState>(SetupState.Idle)
    val state: StateFlow<SetupState> = mutableState

    fun reset() {
        mutableState.value = SetupState.Idle
    }

    /** [open] is called once, on an IO thread. Never throws except for cancellation; read [state]. */
    suspend fun install(downloading: Boolean, open: () -> InputStream) {
        mutableState.value = SetupState.Working(0f, downloading)
        tempDir.mkdirs()
        val temp = File(tempDir, "model-import.zip")
        try {
            withContext(Dispatchers.IO) {
                // Copying is the first 40% of the bar, verify + unpack the rest.
                open().use { input ->
                    temp.outputStream().use { out ->
                        val buf = ByteArray(COPY_BUFFER)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            total += n
                            mutableState.value =
                                SetupState.Working(COPY_SHARE * (total.toFloat() / expectedBytes).coerceAtMost(1f), downloading)
                        }
                    }
                }
                store.install(temp) { mutableState.value = SetupState.Working(COPY_SHARE + (1 - COPY_SHARE) * it, downloading) }
            }
            mutableState.value = SetupState.Done
        } catch (e: CancellationException) {
            throw e
        } catch (e: ModelInstallException) {
            mutableState.value = SetupState.Failed(e.error, e.message.orEmpty())
        } catch (e: Exception) {
            mutableState.value = SetupState.Failed(null, e.message ?: e.javaClass.simpleName)
        } finally {
            temp.delete()
        }
    }

    private companion object {
        const val COPY_BUFFER = 64 * 1024
        const val COPY_SHARE = 0.4f
    }
}
