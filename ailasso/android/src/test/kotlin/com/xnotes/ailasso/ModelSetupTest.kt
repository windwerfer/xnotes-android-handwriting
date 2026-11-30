package com.xnotes.ailasso

import com.xnotes.ailasso.core.InstallError
import com.xnotes.ailasso.core.ModelBundle
import com.xnotes.ailasso.core.ModelStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The import/download flow with synthetic bundles; the Android-only parts (SAF stream, HTTP) just supply streams. */
class ModelSetupTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private val files = ModelBundle.DATA_FILES.associateWith { "data of $it".toByteArray() }

    private fun bundle(): ByteArray {
        val sums = files.entries.joinToString("\n") { "${sha(it.value)}  ${it.key}" }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((n, b) in files + (ModelBundle.SUMS to sums.toByteArray())) {
                z.putNextEntry(ZipEntry("${ModelBundle.ZIP_FOLDER}/$n"))
                z.write(b)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun setup(zip: ByteArray): Triple<ModelSetup, ModelStore, File> {
        val store = ModelStore(
            tmp.newFolder(),
            zipSha256 = sha(zip),
            pinned = ModelBundle.FILE_SHA256.keys.associateWith { sha(files.getValue(it)) },
        )
        val temp = tmp.newFolder()
        return Triple(ModelSetup(store, temp, zip.size.toLong()), store, temp)
    }

    @Test fun goodZipInstallsAndLeavesNoTempFile() {
        val zip = bundle()
        val (s, store, temp) = setup(zip)
        runBlocking { s.install(false) { ByteArrayInputStream(zip) } }
        assertEquals(SetupState.Done, s.state.value)
        assertTrue(store.isInstalled())
        assertTrue(temp.listFiles().isNullOrEmpty())
    }

    @Test fun wrongFileIsReportedAsHashMismatch() {
        val zip = bundle()
        val (s, store, _) = setup(zip)
        runBlocking { s.install(false) { ByteArrayInputStream("not a model".toByteArray()) } }
        val failed = s.state.value as SetupState.Failed
        assertTrue(failed.error == InstallError.ZIP_HASH_MISMATCH || failed.error == InstallError.NOT_A_ZIP)
        assertFalse(store.isInstalled())
    }

    @Test fun unreadableStreamIsAnIoFailure() {
        val (s, store, temp) = setup(bundle())
        runBlocking { s.install(true) { error("no network") } }
        assertEquals(SetupState.Failed(null, "no network"), s.state.value)
        assertFalse(store.isInstalled())
        assertTrue(temp.listFiles().isNullOrEmpty())
    }

    @Test fun resetReturnsToIdle() {
        val (s, _, _) = setup(bundle())
        runBlocking { s.install(false) { error("x") } }
        s.reset()
        assertEquals(SetupState.Idle, s.state.value)
    }
}
