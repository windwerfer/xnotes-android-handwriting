package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** Checks the pinned hashes against the local release zip; skipped when it is absent. */
class ModelBundleTest {
    private val zip = File(System.getenv("AILASSO_BUNDLE") ?: "/workspace/release_v5/${ModelBundle.ZIP_NAME}")

    @Test fun pinnedHashesMatchTheLocalBundle() {
        assumeTrue("bundle zip not found (set AILASSO_BUNDLE)", zip.isFile)
        assertEquals(ModelBundle.ZIP_BYTES, zip.length())
        assertEquals(ModelBundle.ZIP_SHA256, sha256Hex(zip))
        ZipFile(zip).use { z ->
            val prefix = ModelBundle.ZIP_FOLDER + "/"
            val files = z.entries().asSequence().filter { !it.isDirectory }.map { it.name.removePrefix(prefix) }.toSet()
            assertEquals(ModelBundle.ALL_FILES, files)
            for ((name, expected) in ModelBundle.FILE_SHA256) {
                val bytes = z.getInputStream(z.getEntry(prefix + name)).readBytes()
                val hash = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                assertEquals(name, expected, hash)
            }
        }
    }
}
