package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ln

class LatexDecoderTest {
    private val vocab = 10

    /** Scripted decoder: row `prefix.size - 1` of [script] holds the logits (one-hot-ish with the given winner and margin). */
    private fun scripted(winners: List<Int>, margin: Float = 10f) = MathDecoder { _, prefix ->
        FloatArray(vocab).also { it[winners[prefix.size - 1]] = margin }
    }

    private val enc = MathEncoder { FloatArray(4) }

    @Test fun greedyStopsAtEos() {
        val r = LatexDecoder(enc, scripted(listOf(5, 6, LatexTokenizer.EOS, 7))).greedy(FloatArray(1))
        assertEquals(listOf(0, 5, 6, 2), r.ids)
        assertTrue(r.meanProb > 0.99)
    }

    @Test fun greedyStopsAtMaxLen() {
        val r = LatexDecoder(enc, scripted(List(50) { 4 }), maxLen = 6).greedy(FloatArray(1))
        assertEquals(listOf(0, 4, 4, 4, 4, 4), r.ids)
    }

    @Test fun confidenceIsMeanProbAndNormalisedLogProb() {
        // logits [m, 0, 0, ...]: p = e^m / (e^m + 9)
        val m = 2.0f
        val p = Math.exp(m.toDouble()) / (Math.exp(m.toDouble()) + (vocab - 1))
        val r = LatexDecoder(enc, scripted(listOf(3, LatexTokenizer.EOS), m)).greedy(FloatArray(1))
        assertEquals(p, r.meanProb, 1e-9)
        assertEquals(ln(p), r.meanLogProb, 1e-9)
    }

    @Test fun argmaxTakesTheFirstMaximum() {
        assertEquals(1, LatexDecoder.argmax(floatArrayOf(0f, 2f, 2f, 1f)))
    }

    @Test fun beamFindsAPathGreedyMisses() {
        // step 1: token 3 (p .5) vs 4 (p .4); after 3 only a mediocre continuation, after 4 a sure EOS
        val dec =
            MathDecoder { _, prefix ->
                val l = FloatArray(vocab) { -20f }
                when {
                    prefix.size == 1 -> {
                        l[3] = ln(0.5).toFloat()
                        l[4] = ln(0.4).toFloat()
                        l[5] = ln(0.1).toFloat()
                    }
                    prefix[1] == 3 && prefix.size == 2 -> {
                        l[6] = ln(0.3).toFloat()
                        l[7] = ln(0.3).toFloat()
                        l[8] = ln(0.4).toFloat()
                    }
                    prefix[1] == 3 -> l[LatexTokenizer.EOS] = 0f
                    else -> l[LatexTokenizer.EOS] = 0f
                }
                l
            }
        val d = LatexDecoder(enc, dec)
        assertEquals(listOf(0, 3, 8, 2), d.greedy(FloatArray(1)).ids)
        assertEquals(listOf(0, 4, 2), d.beam(FloatArray(1), 2).ids)
    }
}
