package com.xnotes.ailasso.core

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Why an install failed; the UI maps each to a message. */
enum class InstallError { NOT_A_ZIP, ZIP_HASH_MISMATCH, BAD_ENTRY, MISSING_FILE, FILE_HASH_MISMATCH, IO }

class ModelInstallException(val error: InstallError, detail: String, cause: Throwable? = null) : IOException(detail, cause)

/** Hex SHA-256 of a file, streamed (the model is 40 MB). */
fun sha256Hex(file: File, onBytes: (Long) -> Unit = {}): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(BUFFER)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
            total += n
            onBytes(total)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private const val BUFFER = 64 * 1024

/**
 * Installs the model zip: verify the zip hash, unpack (zip-slip safe, only the expected names) into a temp
 * directory next to [target], verify every file against `SHA256SUMS` and the hashes pinned in [ModelBundle], then
 * atomically rename onto [target]. Pure JVM; the Android layer only supplies the files.
 */
object ModelInstaller {
    /** [progress] gets 0..1 over the whole install. */
    fun install(
        zip: File,
        target: File,
        expectedZipSha256: String = ModelBundle.ZIP_SHA256,
        pinned: Map<String, String> = ModelBundle.FILE_SHA256,
        progress: (Float) -> Unit = {},
    ) {
        val parent = target.absoluteFile.parentFile ?: throw ModelInstallException(InstallError.IO, "no parent for $target")
        parent.mkdirs()
        val total = zip.length().coerceAtLeast(1)
        val actual = sha256Hex(zip) { progress(0.3f * it / total) }
        if (!actual.equals(expectedZipSha256, ignoreCase = true)) {
            throw ModelInstallException(InstallError.ZIP_HASH_MISMATCH, "zip sha256 $actual")
        }
        val temp = File(parent, target.name + ".tmp")
        temp.deleteRecursively()
        try {
            unpack(zip, temp) { progress(0.3f + 0.4f * it) }
            verify(temp, pinned) { progress(0.7f + 0.3f * it) }
            target.deleteRecursively()
            if (!temp.renameTo(target)) throw ModelInstallException(InstallError.IO, "cannot rename $temp to $target")
        } finally {
            temp.deleteRecursively()
        }
        progress(1f)
    }

    /** Extracts only [ModelBundle.ALL_FILES] under [ModelBundle.ZIP_FOLDER]; anything else is rejected. */
    internal fun unpack(zip: File, into: File, progress: (Float) -> Unit) {
        val zf =
            try {
                ZipFile(zip)
            } catch (e: IOException) {
                throw ModelInstallException(InstallError.NOT_A_ZIP, "not a zip: ${e.message}", e)
            }
        zf.use { z ->
            into.mkdirs()
            val root = into.canonicalFile
            val seen = mutableSetOf<String>()
            val prefix = ModelBundle.ZIP_FOLDER + "/"
            for (entry in z.entries()) {
                if (entry.isDirectory) {
                    if (entry.name != prefix) throw ModelInstallException(InstallError.BAD_ENTRY, entry.name)
                    continue
                }
                val name = entry.name.removePrefix(prefix)
                if (!entry.name.startsWith(prefix) || name !in ModelBundle.ALL_FILES || !seen.add(name)) {
                    throw ModelInstallException(InstallError.BAD_ENTRY, entry.name)
                }
                val out = File(root, name).canonicalFile
                if (out.parentFile != root) throw ModelInstallException(InstallError.BAD_ENTRY, entry.name)
                z.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it, BUFFER) } }
                progress(seen.size.toFloat() / ModelBundle.ALL_FILES.size)
            }
            ModelBundle.ALL_FILES.firstOrNull { it !in seen }?.let { throw ModelInstallException(InstallError.MISSING_FILE, it) }
        }
    }

    /** Checks every file of [dir] against `SHA256SUMS` and the pinned hashes. */
    fun verify(dir: File, pinned: Map<String, String> = ModelBundle.FILE_SHA256, progress: (Float) -> Unit = {}) {
        val sums = parseSums(File(dir, ModelBundle.SUMS).takeIf { it.isFile }?.readText() ?: throw missing(ModelBundle.SUMS))
        val files = ModelBundle.DATA_FILES
        files.forEachIndexed { i, name ->
            val f = File(dir, name).takeIf { it.isFile } ?: throw missing(name)
            val hash = sha256Hex(f)
            val listed = sums[name] ?: throw ModelInstallException(InstallError.MISSING_FILE, "$name not in ${ModelBundle.SUMS}")
            val pin = pinned[name]
            if (!hash.equals(listed, true) || (pin != null && !hash.equals(pin, true))) {
                throw ModelInstallException(InstallError.FILE_HASH_MISMATCH, name)
            }
            progress((i + 1f) / files.size)
        }
    }

    private fun missing(name: String) = ModelInstallException(InstallError.MISSING_FILE, name)

    /** `sha256sum` lines: `<hex>  <name>` (a `*` before the name marks binary mode). */
    internal fun parseSums(text: String): Map<String, String> = text
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { line ->
            val i = line.indexOf(' ')
            if (i <= 0) null else line.substring(i).trim().removePrefix("*") to line.substring(0, i)
        }.toMap()
}
