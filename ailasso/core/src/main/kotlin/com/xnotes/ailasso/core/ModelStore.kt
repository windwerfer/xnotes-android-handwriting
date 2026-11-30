package com.xnotes.ailasso.core

import java.io.File

/**
 * Where the installed model lives and whether it is intact. [root] is app-private (`filesDir/ailasso`); the model
 * sits in `root/model-v5`. "Installed" means every file is present and hashed correctly; a successful check is
 * remembered by (size, mtime) per file, so a tap does not hash 40 MB again until a file changes. The hashes are
 * constructor parameters only so tests can use small synthetic bundles.
 */
class ModelStore(
    private val root: File,
    private val zipSha256: String = ModelBundle.ZIP_SHA256,
    private val pinned: Map<String, String> = ModelBundle.FILE_SHA256,
) {
    val dir = File(root, DIR_NAME)
    private val cache = File(root, "$DIR_NAME.verified")

    /** True when the model is installed and verified; cheap after the first success. */
    fun isInstalled(): Boolean {
        val signature = signature() ?: return false
        if (cache.isFile && cache.readText() == signature) return true
        try {
            ModelInstaller.verify(dir, pinned)
        } catch (e: ModelInstallException) {
            cache.delete()
            return false
        }
        cache.writeText(signature)
        return true
    }

    /** Installs [zip] (verified, atomic). Throws [ModelInstallException]. */
    fun install(zip: File, progress: (Float) -> Unit = {}) {
        cache.delete()
        ModelInstaller.install(zip, dir, zipSha256, pinned, progress)
        isInstalled()
    }

    fun uninstall() {
        cache.delete()
        dir.deleteRecursively()
    }

    private fun signature(): String? {
        val parts = ModelBundle.ALL_FILES.sorted().map { name ->
            val f = File(dir, name)
            if (!f.isFile) return null
            "$name ${f.length()} ${f.lastModified()}"
        }
        return parts.joinToString("\n")
    }

    companion object {
        const val DIR_NAME = "model-v5"
    }
}
