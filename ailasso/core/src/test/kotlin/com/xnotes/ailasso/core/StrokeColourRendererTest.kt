package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

class StrokeColourRendererTest {
    /** Compares our render with the OpenCV/Pillow golden; returns (mismatching bytes, max abs diff). */
    private fun diff(a: RgbImage, b: RgbImage): Pair<Int, Int> {
        assertEquals(b.width, a.width)
        assertEquals(b.height, a.height)
        var n = 0
        var mx = 0
        for (i in a.data.indices) {
            val d = abs((a.data[i].toInt() and 0xff) - (b.data[i].toInt() and 0xff))
            if (d != 0) n++
            if (d > mx) mx = d
        }
        return Pair(n, mx)
    }

    @Test fun rendersByteIdenticalToTheGoldenPngs() {
        val report = StringBuilder()
        var totalBad = 0
        for (name in GoldenFixtures.names) {
            val golden = GoldenFixtures.png(name)
            val (bad, mx) = diff(StrokeColourRenderer.render(GoldenFixtures.ink(name)), golden)
            report.append("$name ${golden.width}x${golden.height}: $bad of ${golden.data.size} bytes differ, max |d| = $mx\n")
            totalBad += bad
        }
        println("render parity:\n$report")
        assertEquals(report.toString(), 0, totalBad)
    }

    @Test fun npSumMatchesSequentialForShortVectorsAndPairwiseForLong() {
        val a = FloatArray(1000) { 0.1f + it * 0.37f }
        // pairwise differs from naive accumulation in float32, but both stay close
        var naive = 0.0
        for (v in a) naive += v
        assertEquals(naive, StrokeColourRenderer.npSum(a).toDouble(), 1.0)
        assertEquals(3.0f, StrokeColourRenderer.npSum(floatArrayOf(1f, 2f)), 0f)
    }

    @Test fun featureColorTruncatesAndClips() {
        assertEquals(listOf(20, 160, 20), StrokeColourRenderer.featureColor(0.0, 1.0).toList())
        assertEquals(160, StrokeColourRenderer.featureColor(1.0, 0.0)[0])
        assertEquals(20 + 70, StrokeColourRenderer.featureColor(0.5, 0.5)[1])
        assertEquals(200, StrokeColourRenderer.featureColor(5.0, 0.0)[0])
    }
}
