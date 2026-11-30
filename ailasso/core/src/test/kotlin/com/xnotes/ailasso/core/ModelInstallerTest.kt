package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Install/verify logic against small synthetic bundles: the real files are never needed. */
class ModelInstallerTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** Content of every bundle file; the three pinned ones are replaced by their hashes' absence (tests pin nothing). */
    private fun contents() = ModelBundle.DATA_FILES.associateWith { "data of $it".toByteArray() }

    private fun sums(c: Map<String, ByteArray>) = c.entries.joinToString("\n") { "${sha(it.value)}  ${it.key}" }.toByteArray()

    private fun zip(
        c: Map<String, ByteArray> = contents(),
        sumsBytes: ByteArray = sums(c),
        extra: Map<String, ByteArray> = emptyMap(),
        folder: String = ModelBundle.ZIP_FOLDER,
    ): File {
        val f = tmp.newFile()
        ZipOutputStream(f.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("$folder/"))
            z.closeEntry()
            for ((n, b) in c + (ModelBundle.SUMS to sumsBytes) + extra) {
                z.putNextEntry(ZipEntry(if (n.startsWith("..") || n.startsWith("/")) n else "$folder/$n"))
                z.write(b)
                z.closeEntry()
            }
        }
        return f
    }

    /** Synthetic files cannot have the real pinned hashes, so the test pins its own for the three loaded files. */
    private fun installFlexible(zip: File, target: File, c: Map<String, ByteArray> = contents()) {
        val pins = ModelBundle.FILE_SHA256.keys.associateWith { sha(c.getValue(it)) }
        ModelInstaller.install(zip, target, expectedZipSha256 = sha(zip.readBytes()), pinned = pins)
    }

    private fun expectFail(error: InstallError, block: () -> Unit) {
        try {
            block()
            fail("expected $error")
        } catch (e: ModelInstallException) {
            assertEquals(error, e.error)
        }
    }

    @Test fun goodZipInstalls() {
        val target = File(tmp.root, "out/model")
        installFlexible(zip(), target)
        assertEquals(ModelBundle.ALL_FILES, target.list()!!.toSet())
        assertEquals("data of encoder_fp16.onnx", File(target, ModelBundle.ENCODER).readText())
        assertFalse(File(tmp.root, "out/model.tmp").exists())
    }

    @Test fun consistentZipWithWrongEncoderIsRejectedByPinnedHashes() {
        // Valid zip and a SHA256SUMS that agrees with it, but the encoder is not the pinned one.
        val target = File(tmp.root, "out/model")
        val z = zip()
        expectFail(InstallError.FILE_HASH_MISMATCH) { ModelInstaller.install(z, target, expectedZipSha256 = sha(z.readBytes())) }
        assertFalse(target.exists())
        assertFalse(File(tmp.root, "out/model.tmp").exists())
    }

    @Test fun badZipHashIsRejectedBeforeUnpacking() {
        val target = File(tmp.root, "out/model")
        expectFail(InstallError.ZIP_HASH_MISMATCH) { ModelInstaller.install(zip(), target) }
        assertFalse(File(tmp.root, "out/model.tmp").exists())
        assertFalse(target.exists())
    }

    @Test fun notAZipIsReported() {
        val f = tmp.newFile().also { it.writeText("hello") }
        expectFail(InstallError.NOT_A_ZIP) { ModelInstaller.install(f, File(tmp.root, "m"), expectedZipSha256 = sha(f.readBytes())) }
    }

    @Test fun badFileHashInSumsIsRejected() {
        val c = contents()
        val wrong = sums(c).decodeToString().replace(sha(c.getValue("parity.json")), "0".repeat(64)).toByteArray()
        expectFail(InstallError.FILE_HASH_MISMATCH) { installFlexible(zip(c, wrong), File(tmp.root, "m"), c) }
    }

    @Test fun zipSlipEntryIsRejected() {
        val z = zip(extra = mapOf("../evil.txt" to byteArrayOf(1)))
        expectFail(InstallError.BAD_ENTRY) { installFlexible(z, File(tmp.root, "sub/m")) }
        assertFalse(File(tmp.root, "sub/evil.txt").exists())
        assertFalse(File(tmp.root, "evil.txt").exists())
    }

    @Test fun unexpectedAndWrongFolderEntriesAreRejected() {
        expectFail(InstallError.BAD_ENTRY) { installFlexible(zip(extra = mapOf("extra.bin" to byteArrayOf(1))), File(tmp.root, "a")) }
        expectFail(InstallError.BAD_ENTRY) { installFlexible(zip(folder = "other"), File(tmp.root, "b")) }
    }

    @Test fun missingFileIsRejected() {
        val c = contents() - "parity.json"
        expectFail(InstallError.MISSING_FILE) { installFlexible(zip(c), File(tmp.root, "m"), c) }
    }

    @Test fun parseSumsReadsShaSumLines() {
        val m = ModelInstaller.parseSums("${"a".repeat(64)}  one.txt\n\n${"b".repeat(64)} *two.bin\n")
        assertEquals(mapOf("one.txt" to "a".repeat(64), "two.bin" to "b".repeat(64)), m)
    }

    /** The real release bundle, when present locally: installs, is found installed, and survives a re-check. */
    @Test fun realBundleInstallsAndIsRememberedAsVerified() {
        val real = File(System.getenv("AILASSO_BUNDLE") ?: "/workspace/release_v5/${ModelBundle.ZIP_NAME}")
        org.junit.Assume.assumeTrue("release zip not found (set AILASSO_BUNDLE)", real.isFile)
        val store = ModelStore(tmp.newFolder("ailasso"))
        assertFalse(store.isInstalled())
        store.install(real)
        assertTrue(store.isInstalled())
        assertTrue(store.isInstalled()) // second answer comes from the (size, mtime) cache
        File(store.dir, ModelBundle.TOKENIZER).appendText(" ")
        assertFalse(store.isInstalled())
    }
}
