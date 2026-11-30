package com.xnotes.ailasso.core

import kotlin.math.ceil

/*
 * Kotlin port of Pillow 13.0.0 `src/libImaging/Resample.c` (8-bit multi-band path, BICUBIC filter):
 * precompute_coeffs, normalize_coeffs_8bpc and the horizontal/vertical passes with 22-bit fixed point.
 *
 * Pillow is licensed under the MIT-CMU (HPND) licence, see NOTICE:
 * Copyright © 1997-2011 by Secret Labs AB, Copyright © 1995-2011 by Fredrik Lundh and contributors,
 * Copyright © 2010 by Jeffrey A. Clark and contributors.
 */

/** `Image.resize((w, h), Image.BICUBIC)` on an interleaved 8-bit image with [bands] channels, whole-image box. */
object PilResize {
    private const val PRECISION_BITS = 32 - 8 - 2
    private const val BICUBIC_SUPPORT = 2.0

    private fun bicubicFilter(xIn: Double): Double {
        val a = -0.5
        val x = if (xIn < 0.0) -xIn else xIn
        if (x < 1.0) return ((a + 2.0) * x - (a + 3.0)) * x * x + 1
        if (x < 2.0) return (((x - 5) * x + 8) * x - 4) * a
        return 0.0
    }

    private class Coeffs(val ksize: Int, val bounds: IntArray, val kk: IntArray)

    private fun precomputeCoeffs(inSize: Int, in0: Float, in1: Float, outSize: Int): Coeffs {
        val scale = (in1 - in0).toDouble() / outSize
        val filterscale = if (scale < 1.0) 1.0 else scale
        val support = BICUBIC_SUPPORT * filterscale
        val ksize = ceil(support).toInt() * 2 + 1
        val kk = DoubleArray(outSize * ksize)
        val bounds = IntArray(outSize * 2)
        val invFilterscale = 1.0 / filterscale
        for (xx in 0 until outSize) {
            val center = in0 + (xx + 0.5) * scale
            var ww = 0.0
            var xmin = (center - support + 0.5).toInt()
            if (xmin < 0) xmin = 0
            var xmax = (center + support + 0.5).toInt()
            if (xmax > inSize) xmax = inSize
            xmax -= xmin
            val base = xx * ksize
            for (x in 0 until xmax) {
                val w = bicubicFilter((x + xmin - center + 0.5) * invFilterscale)
                kk[base + x] = w
                ww += w
            }
            if (ww != 0.0) for (x in 0 until xmax) kk[base + x] /= ww
            bounds[xx * 2] = xmin
            bounds[xx * 2 + 1] = xmax
        }
        val fixed =
            IntArray(kk.size) {
                val v = kk[it]
                if (v < 0) (-0.5 + v * (1 shl PRECISION_BITS)).toInt() else (0.5 + v * (1 shl PRECISION_BITS)).toInt()
            }
        return Coeffs(ksize, bounds, fixed)
    }

    private fun clip8(v: Int): Int = (v shr PRECISION_BITS).coerceIn(0, 255)

    fun resize(src: ByteArray, w: Int, h: Int, bands: Int, newW: Int, newH: Int): ByteArray {
        val needH = newW != w
        val needV = newH != h
        if (!needH && !needV) return src.copyOf()
        // Pillow runs the vertical pass first when the height shrinks by more than twice what the width does.
        val horizontalFirst = !((h - newH) > 0 && (h - newH) > (w - newW) * 2)
        val vert = if (needV) precomputeCoeffs(h, 0f, h.toFloat(), newH) else null
        val horiz = if (needH) precomputeCoeffs(w, 0f, w.toFloat(), newW) else null
        var cur = src
        var cw = w
        var ch = h
        if (horizontalFirst) {
            if (horiz != null) {
                cur = horizontal(cur, cw, ch, bands, newW, horiz)
                cw = newW
            }
            if (vert != null) {
                cur = vertical(cur, cw, ch, bands, newH, vert)
                ch = newH
            }
        } else {
            if (vert != null) {
                cur = vertical(cur, cw, ch, bands, newH, vert)
                ch = newH
            }
            if (horiz != null) {
                cur = horizontal(cur, cw, ch, bands, newW, horiz)
                cw = newW
            }
        }
        return cur
    }

    private fun horizontal(src: ByteArray, w: Int, h: Int, bands: Int, newW: Int, c: Coeffs): ByteArray {
        val out = ByteArray(newW * h * bands)
        for (yy in 0 until h) {
            for (xx in 0 until newW) {
                val xmin = c.bounds[xx * 2]
                val xmax = c.bounds[xx * 2 + 1]
                for (b in 0 until bands) {
                    var ss = 1 shl (PRECISION_BITS - 1)
                    for (x in 0 until xmax) ss += (src[(yy * w + x + xmin) * bands + b].toInt() and 0xff) * c.kk[xx * c.ksize + x]
                    out[(yy * newW + xx) * bands + b] = clip8(ss).toByte()
                }
            }
        }
        return out
    }

    private fun vertical(src: ByteArray, w: Int, h: Int, bands: Int, newH: Int, c: Coeffs): ByteArray {
        val out = ByteArray(w * newH * bands)
        for (yy in 0 until newH) {
            val ymin = c.bounds[yy * 2]
            val ymax = c.bounds[yy * 2 + 1]
            for (xx in 0 until w * bands) {
                var ss = 1 shl (PRECISION_BITS - 1)
                for (y in 0 until ymax) ss += (src[(y + ymin) * w * bands + xx].toInt() and 0xff) * c.kk[yy * c.ksize + y]
                out[yy * w * bands + xx] = clip8(ss).toByte()
            }
        }
        return out
    }
}
