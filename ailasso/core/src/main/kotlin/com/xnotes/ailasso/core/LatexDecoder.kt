package com.xnotes.ailasso.core

import kotlin.math.exp
import kotlin.math.ln

/** Image -> encoder memory. The ONNX implementation takes `pixel_values f32[1,3,384,384]` and returns `f32[1,144,384]` flattened. */
fun interface MathEncoder {
    fun encode(pixelValues: FloatArray): FloatArray
}

/** Memory + token prefix -> logits of the *next* token (`f32[vocab]`, the last position of the ONNX `[1,T,687]` output). */
fun interface MathDecoder {
    fun nextLogits(memory: FloatArray, prefix: IntArray): FloatArray
}

/**
 * Decoded token ids (starting with `<s>`, ending with `</s>` unless cut off by the length limit) plus how sure the
 * model was. [meanProb] is the mean probability of the chosen tokens and [meanLogProb] their length-normalised
 * log-probability (`sum log p / n`), both over the generated tokens (`</s>` included, `<s>` not).
 */
class Recognition(val ids: List<Int>, val meanProb: Double, val meanLogProb: Double)

/** Greedy and beam decoding over [MathEncoder] / [MathDecoder], so the loop is testable without ONNX Runtime. */
class LatexDecoder(private val encoder: MathEncoder, private val decoder: MathDecoder, private val maxLen: Int = 256) {
    fun greedy(pixelValues: FloatArray): Recognition {
        val memory = encoder.encode(pixelValues)
        val ids = arrayListOf(LatexTokenizer.BOS)
        var sumLog = 0.0
        var sumProb = 0.0
        for (step in 0 until maxLen - 1) {
            val logits = decoder.nextLogits(memory, ids.toIntArray())
            val next = argmax(logits)
            val lp = logProbs(logits)[next]
            sumLog += lp
            sumProb += exp(lp)
            ids.add(next)
            if (next == LatexTokenizer.EOS) break
        }
        return recognition(ids, sumLog, sumProb)
    }

    /** Beam search with length penalty 0 (hypotheses ranked by summed log-probability), `early_stopping=False` style. No grammar constraints. */
    fun beam(pixelValues: FloatArray, beams: Int = 4): Recognition {
        val memory = encoder.encode(pixelValues)

        class Hyp(val ids: List<Int>, val score: Double, val sumProb: Double)
        var live = listOf(Hyp(listOf(LatexTokenizer.BOS), 0.0, 0.0))
        val finished = ArrayList<Hyp>()
        for (step in 0 until maxLen - 1) {
            val cands = ArrayList<Hyp>()
            for (h in live) {
                val lps = logProbs(decoder.nextLogits(memory, h.ids.toIntArray()))
                for (t in topK(lps, 2 * beams)) cands.add(Hyp(h.ids + t, h.score + lps[t], h.sumProb + exp(lps[t])))
            }
            cands.sortByDescending { it.score }
            val next = ArrayList<Hyp>()
            for ((rank, c) in cands.withIndex()) {
                if (c.ids.last() == LatexTokenizer.EOS) {
                    if (rank < beams) finished.add(c)
                } else {
                    next.add(c)
                }
                if (next.size == beams) break
            }
            live = next
            if (live.isEmpty()) break
            if (finished.size >= beams && finished.minOf { it.score } >= live.maxOf { it.score }) break
        }
        if (finished.isEmpty()) finished.addAll(live)
        val best = finished.maxByOrNull { it.score }!!
        return recognition(best.ids, best.score, best.sumProb)
    }

    private fun recognition(ids: List<Int>, sumLog: Double, sumProb: Double): Recognition {
        val n = maxOf(1, ids.size - 1)
        return Recognition(ids, sumProb / n, sumLog / n)
    }

    companion object {
        /** First maximum, like `numpy.argmax`. */
        fun argmax(a: FloatArray): Int {
            var best = 0
            for (i in 1 until a.size) if (a[i] > a[best]) best = i
            return best
        }

        fun logProbs(logits: FloatArray): DoubleArray {
            var mx = Double.NEGATIVE_INFINITY
            for (v in logits) if (v > mx) mx = v.toDouble()
            var sum = 0.0
            for (v in logits) sum += exp(v - mx)
            val lse = mx + ln(sum)
            return DoubleArray(logits.size) { logits[it] - lse }
        }

        private fun topK(a: DoubleArray, k: Int): List<Int> = a.indices.sortedByDescending { a[it] }.take(k)
    }
}
