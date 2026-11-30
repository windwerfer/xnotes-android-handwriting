package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Checks the pinned hashes against the local distribution bundle; skipped when it is absent. */
class ModelBundleTest {
    private val zip = File(System.getenv("AILASSO_BUNDLE") ?: "/workspace/xnotes-model/bundle/${ModelBundle.ZIP_NAME}")

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun pinnedHashesMatchTheLocalBundle() {
        assumeTrue("bundle zip not found (set AILASSO_BUNDLE)", zip.isFile)
        assertEquals(ModelBundle.ZIP_BYTES, zip.length())
        assertEquals(ModelBundle.ZIP_SHA256, sha(zip.readBytes()))
        ZipFile(zip).use { z ->
            assertEquals(
                ModelBundle.FILE_SHA256.keys,
                z
                    .entries()
                    .asSequence()
                    .map { it.name }
                    .toSet(),
            )
            for ((name, expected) in ModelBundle.FILE_SHA256) {
                assertEquals(name, expected, sha(z.getInputStream(z.getEntry(name)).readBytes()))
            }
        }
    }
}
