package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest

/** The expected PNGs are pinned by SHA-256 (`golden/png.sha256`, `sha256sum` format), besides the pixel comparison. */
class GoldenManifestTest {
    private fun manifest(): Map<String, String> = String(GoldenFixtures.bytes("png.sha256")).lines().filter { it.isNotBlank() }.associate {
        val (hash, name) = it.split(Regex("\\s+"), limit = 2)
        name.trim().removePrefix("*") to hash
    }

    @Test fun everyFixturePngMatchesItsPinnedHash() {
        val m = manifest()
        assertEquals(GoldenFixtures.names.map { "$it.png" }.sorted(), m.keys.sorted())
        for ((name, expected) in m) {
            val actual = MessageDigest.getInstance("SHA-256").digest(GoldenFixtures.bytes(name)).joinToString("") { "%02x".format(it) }
            assertEquals(name, expected, actual)
        }
    }
}
