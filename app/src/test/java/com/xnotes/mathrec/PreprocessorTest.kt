package com.xnotes.mathrec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PreprocessorTest {

    @Test fun tensorsMatchTheGoldenFromTheGoldenPng() {
        val report = StringBuilder()
        for (name in MathRecFixtures.names) {
            val t = Preprocessor.preprocess(MathRecFixtures.png(name))
            val g = MathRecFixtures.tensor(name)
            assertEquals(3 * 384 * 384, t.size)
            assertEquals(g.size, t.size)
            var mx = 0.0f
            var bad = 0
            for (i in g.indices) {
                val d = abs(t[i] - g[i])
                if (d != 0f) bad++
                if (d > mx) mx = d
            }
            report.append("$name: $bad of ${g.size} floats differ, max |d| = $mx\n")
            assertEquals("$name tensor", 0, bad)
        }
        println("preprocess parity:\n$report")
    }

    @Test fun endToEndFromInkMatchesTheGoldenTensors() {
        for (name in MathRecFixtures.names) {
            val t = Preprocessor.preprocess(StrokeColourRenderer.render(MathRecFixtures.ink(name)))
            val g = MathRecFixtures.tensor(name)
            var mx = 0.0f
            for (i in g.indices) mx = maxOf(mx, abs(t[i] - g[i]))
            assertEquals("$name ink->tensor", 0.0f, mx, 0f)
        }
    }

    @Test fun flatImageKeepsTheWholeFrame() {
        val img = RgbImage(5, 3, ByteArray(45) { 255.toByte() })
        val c = Preprocessor.cropBox(img)
        assertEquals(listOf(0, 0, 5, 3), listOf(c.left, c.top, c.right, c.bottom))
    }

    @Test fun cropsToTheDarkPixels() {
        val d = ByteArray(10 * 8 * 3) { 255.toByte() }
        for (c in 0 until 3) d[(4 * 10 + 6) * 3 + c] = 0
        for (c in 0 until 3) d[(2 * 10 + 3) * 3 + c] = 10
        val c = Preprocessor.cropBox(RgbImage(10, 8, d))
        assertEquals(listOf(3, 2, 7, 5), listOf(c.left, c.top, c.right, c.bottom))
    }

    @Test fun fittedSizeRoundsHalfToEven() {
        assertEquals(Pair(384, 192), Preprocessor.fittedSize(100, 50))
        assertEquals(Pair(1, 384), Preprocessor.fittedSize(1, 500))
        assertTrue(Preprocessor.fittedSize(7, 7).first == 384)
    }

    @Test fun resizeIdentityAndFlatColourStayExact() {
        val src = ByteArray(6 * 4 * 3) { 77 }
        assertEquals(src.toList(), PilResize.resize(src, 6, 4, 3, 6, 4).toList())
        val up = PilResize.resize(src, 6, 4, 3, 20, 11)
        assertTrue(up.all { it.toInt() == 77 })
    }
}
