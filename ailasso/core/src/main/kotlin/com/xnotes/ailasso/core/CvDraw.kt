package com.xnotes.ailasso.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Kotlin port of the parts of OpenCV 5.1.0 `modules/imgproc/src/drawing.cpp` that
 * `cv2.line(..., thickness, LINE_AA, shift)` and `cv2.circle(..., -1, LINE_AA, shift)` run on a
 * 3-channel 8-bit image: ThickLine, LineAA, FillConvexPoly, EllipseEx/ellipse2Poly, clipLine.
 *
 * Copyright (C) 2000-2008, Intel Corporation, all rights reserved.
 * Copyright (C) 2009, Willow Garage Inc., all rights reserved.
 * Copyright (C) 2013, OpenCV Foundation, all rights reserved.
 * Licensed under the Apache License, Version 2.0 (see NOTICE). Names follow the C++ on purpose, so the two
 * can be read side by side; the integer arithmetic (int64 fixed point, XY_SHIFT = 16) is reproduced exactly.
 */

/** An 8-bit image with 3 interleaved channels, in the channel order the caller draws in (OpenCV: BGR). */
class Canvas3(val width: Int, val height: Int) {
    val data = ByteArray(width * height * 3)

    fun fill(v: Int) = data.fill(v.toByte())
}

/** `cv2.line` / `cv2.circle` with `LINE_AA`, bit-exact to OpenCV 5.1.0. */
object CvDraw {
    private const val XY_SHIFT = 16
    private const val XY_ONE = 1L shl XY_SHIFT

    private val SlopeCorrTable =
        intArrayOf(
            181,
            181,
            181,
            182,
            182,
            183,
            184,
            185,
            187,
            188,
            190,
            192,
            194,
            196,
            198,
            201,
            203,
            206,
            209,
            211,
            214,
            218,
            221,
            224,
            227,
            231,
            235,
            238,
            242,
            246,
            250,
            254,
        )

    /** Gaussian for the antialiasing filter. */
    private val FilterTable =
        intArrayOf(
            168,
            177,
            185,
            194,
            202,
            210,
            218,
            224,
            231,
            236,
            241,
            246,
            249,
            252,
            254,
            254,
            254,
            254,
            252,
            249,
            246,
            241,
            236,
            231,
            224,
            218,
            210,
            202,
            194,
            185,
            177,
            168,
            158,
            149,
            140,
            131,
            122,
            114,
            105,
            97,
            89,
            82,
            75,
            68,
            62,
            56,
            50,
            45,
            40,
            36,
            32,
            28,
            25,
            22,
            19,
            16,
            14,
            12,
            11,
            9,
            8,
            7,
            5,
            5,
        )

    /** OpenCV's `SinTable` is `sin(k°)` rounded to 7 decimals as float32 (verified for all 451 entries). */
    private val SinTable = FloatArray(451) { (Math.round(sin(Math.toRadians(it.toDouble())) * 1e7) / 1e7).toFloat() }

    private class P(@JvmField var x: Long, @JvmField var y: Long)

    /** `cv2.line(img, (x0, y0), (x1, y1), color, thickness, LINE_AA, shift)`; coordinates are fixed point with [shift] fraction bits. */
    fun line(img: Canvas3, x0: Int, y0: Int, x1: Int, y1: Int, c0: Int, c1: Int, c2: Int, thickness: Int, shift: Int) {
        require(thickness in 1..32767 && shift in 0..XY_SHIFT)
        thickLine(img, P(x0.toLong(), y0.toLong()), P(x1.toLong(), y1.toLong()), intArrayOf(c0, c1, c2), thickness, 3, shift)
    }

    /** `cv2.circle(img, (x, y), radius, color, -1, LINE_AA, shift)`. */
    fun filledCircle(img: Canvas3, x: Int, y: Int, radius: Int, c0: Int, c1: Int, c2: Int, shift: Int) {
        require(radius >= 0 && shift in 0..XY_SHIFT)
        val r = radius.toLong() shl (XY_SHIFT - shift)
        ellipseEx(img, P(x.toLong() shl (XY_SHIFT - shift), y.toLong() shl (XY_SHIFT - shift)), r, r, 0, 0, 360, intArrayOf(c0, c1, c2), -1)
    }

    /** `cvRound`: round half to even. */
    private fun cvRound(v: Double): Int = Math.rint(v).toInt()

    private fun thickLine(img: Canvas3, p0In: P, p1In: P, color: IntArray, thicknessIn: Int, flags: Int, shift: Int) {
        // thickness > 1 && shift == 0 clips against the image first; every caller here uses shift > 0.
        var p0 = P(p0In.x shl (XY_SHIFT - shift), p0In.y shl (XY_SHIFT - shift))
        val p1 = P(p1In.x shl (XY_SHIFT - shift), p1In.y shl (XY_SHIFT - shift))
        if (thicknessIn <= 1) {
            lineAA(img, p0, p1, color)
            return
        }
        val invXyOne = 1.0 / XY_ONE.toDouble()
        val dx = (p0.x - p1.x) * invXyOne
        val dy = (p1.y - p0.y) * invXyOne
        var r = dx * dx + dy * dy
        val oddThickness = thicknessIn and 1
        val thickness = thicknessIn.toLong() shl (XY_SHIFT - 1)
        if (abs(r) > Math.ulp(1.0)) { // DBL_EPSILON
            r = (thickness + oddThickness * XY_ONE * 0.5) / sqrt(r)
            val dpx = cvRound(dy * r).toLong()
            val dpy = cvRound(dx * r).toLong()
            val pt =
                arrayOf(
                    P(p0.x + dpx, p0.y + dpy),
                    P(p0.x - dpx, p0.y - dpy),
                    P(p1.x - dpx, p1.y - dpy),
                    P(p1.x + dpx, p1.y + dpy),
                )
            fillConvexPoly(img, pt, 4, color, XY_SHIFT)
        }
        for (i in 0 until 2) {
            if (flags and (i + 1) != 0) ellipseEx(img, p0, thickness, thickness, 0, 0, 360, color, -1)
            p0 = p1
        }
    }

    private fun ellipseEx(
        img: Canvas3,
        center: P,
        axesW: Long,
        axesH: Long,
        angle: Int,
        arcStart: Int,
        arcEnd: Int,
        color: IntArray,
        thickness: Int,
    ) {
        val aw = abs(axesW)
        val ah = abs(axesH)
        var delta = ((max(aw, ah) + (XY_ONE shr 1)) shr XY_SHIFT).toInt()
        delta =
            if (delta < 3) {
                90
            } else if (delta < 10) {
                30
            } else if (delta < 15) {
                18
            } else {
                5
            }

        val raw = ellipse2Poly(center.x.toDouble(), center.y.toDouble(), aw.toDouble(), ah.toDouble(), angle, arcStart, arcEnd, delta)
        val v = ArrayList<P>()
        var prevX = -1L
        var prevY = -1L // Point2l(0xFFFFFFFFFFFFFFFF, ...)
        for ((rx, ry) in raw) {
            var px = cvRound(rx / XY_ONE.toDouble()).toLong() shl XY_SHIFT
            var py = cvRound(ry / XY_ONE.toDouble()).toLong() shl XY_SHIFT
            px += cvRound(rx - px)
            py += cvRound(ry - py)
            if (px != prevX || py != prevY) {
                v.add(P(px, py))
                prevX = px
                prevY = py
            }
        }
        if (v.size <= 1) {
            v.clear()
            v.add(P(center.x, center.y))
            v.add(P(center.x, center.y))
        }
        // The filled full ellipse is the only case this port needs (thickness == -1, 360 degrees).
        require(thickness < 0 && arcEnd - arcStart >= 360) { "only filled full ellipses are ported" }
        fillConvexPoly(img, v.toTypedArray(), v.size, color, XY_SHIFT)
    }

    private fun ellipse2Poly(
        cx: Double,
        cy: Double,
        aw: Double,
        ah: Double,
        angleIn: Int,
        arcStartIn: Int,
        arcEndIn: Int,
        delta: Int,
    ): List<Pair<Double, Double>> {
        var angle = angleIn
        var arcStart = arcStartIn
        var arcEnd = arcEndIn
        while (angle < 0) angle += 360
        while (angle > 360) angle -= 360
        if (arcStart > arcEnd) {
            val t = arcStart
            arcStart = arcEnd
            arcEnd = t
        }
        while (arcStart < 0) {
            arcStart += 360
            arcEnd += 360
        }
        while (arcEnd > 360) {
            arcEnd -= 360
            arcStart -= 360
        }
        if (arcEnd - arcStart > 360) {
            arcStart = 0
            arcEnd = 360
        }
        val a = angle + (if (angle < 0) 360 else 0)
        val beta = SinTable[a]
        val alpha = SinTable[450 - a]
        val pts = ArrayList<Pair<Double, Double>>()
        var i = arcStart
        while (i < arcEnd + delta) {
            var ang = i
            if (ang > arcEnd) ang = arcEnd
            if (ang < 0) ang += 360
            val x = aw * SinTable[450 - ang]
            val y = ah * SinTable[ang]
            pts.add(Pair(cx + x * alpha - y * beta, cy + x * beta + y * alpha))
            i += delta
        }
        if (pts.size == 1) {
            pts.clear()
            pts.add(Pair(cx, cy))
            pts.add(Pair(cx, cy))
        }
        return pts
    }

    private fun fillConvexPoly(img: Canvas3, v: Array<P>, npts: Int, color: IntArray, shift: Int) {
        // line_type == LINE_AA: delta1 = XY_ONE - 1, delta2 = 0
        val delta = (1 shl shift) shr 1
        val delta1 = XY_ONE - 1
        val delta2 = 0L
        var imin = 0
        var edges = npts
        val width = img.width
        val height = img.height

        var p0 = P(v[npts - 1].x shl (XY_SHIFT - shift), v[npts - 1].y shl (XY_SHIFT - shift))
        var xmin = v[0].x
        var xmax = v[0].x
        var ymin = v[0].y
        var ymax = v[0].y
        for (i in 0 until npts) {
            val p = P(v[i].x, v[i].y)
            if (p.y < ymin) {
                ymin = p.y
                imin = i
            }
            ymax = max(ymax, p.y)
            xmax = max(xmax, p.x)
            xmin = min(xmin, p.x)
            p.x = p.x shl (XY_SHIFT - shift)
            p.y = p.y shl (XY_SHIFT - shift)
            lineAA(img, p0, p, color)
            p0 = p
        }
        xmin = (xmin + delta) shr shift
        xmax = (xmax + delta) shr shift
        ymin = (ymin + delta) shr shift
        ymax = (ymax + delta) shr shift
        if (npts < 3 || xmax.toInt() < 0 || ymax.toInt() < 0 || xmin.toInt() >= width || ymin.toInt() >= height) return

        ymax = min(ymax, (height - 1).toLong())
        val eIdx = intArrayOf(imin, imin)
        val eDi = intArrayOf(1, npts - 1)
        val eX = longArrayOf(-XY_ONE, -XY_ONE)
        val eDx = longArrayOf(0, 0)
        var y = ymin.toInt()
        val eYe = intArrayOf(y, y)

        do {
            if (y < ymax.toInt() || y == ymin.toInt()) {
                for (i in 0 until 2) {
                    if (y >= eYe[i]) {
                        var idx0 = eIdx[i]
                        val di = eDi[i]
                        var idx = idx0 + di
                        if (idx >= npts) idx -= npts
                        while (edges-- > 0) {
                            val ty = ((v[idx].y + delta) shr shift).toInt()
                            if (ty > y) {
                                var xs = v[idx0].x
                                var xe = v[idx].x
                                if (shift != XY_SHIFT) {
                                    xs = xs shl (XY_SHIFT - shift)
                                    xe = xe shl (XY_SHIFT - shift)
                                }
                                eYe[i] = ty
                                eDx[i] = ((xe - xs) * 2 + (ty.toLong() - y)) / (2 * (ty.toLong() - y))
                                eX[i] = xs
                                eIdx[i] = idx
                                break
                            }
                            idx0 = idx
                            idx += di
                            if (idx >= npts) idx -= npts
                        }
                    }
                }
            }
            if (edges < 0) break
            if (y >= 0) {
                var left = 0
                var right = 1
                if (eX[0] > eX[1]) {
                    left = 1
                    right = 0
                }
                var xx1 = ((eX[left] + delta1) shr XY_SHIFT).toInt()
                var xx2 = ((eX[right] + delta2) shr XY_SHIFT).toInt()
                if (xx2 >= 0 && xx1 < width) {
                    if (xx1 < 0) xx1 = 0
                    if (xx2 >= width) xx2 = width - 1
                    hLine(img, y, xx1, xx2, color)
                }
            }
            eX[0] += eDx[0]
            eX[1] += eDx[1]
        } while (++y <= ymax.toInt())
    }

    private fun hLine(img: Canvas3, y: Int, xl: Int, xr: Int, color: IntArray) {
        var p = (y * img.width + xl) * 3
        for (x in xl..xr) {
            img.data[p] = color[0].toByte()
            img.data[p + 1] = color[1].toByte()
            img.data[p + 2] = color[2].toByte()
            p += 3
        }
    }

    private fun clipLine(w: Long, h: Long, pt1: P, pt2: P): Boolean {
        val right = w - 1
        val bottom = h - 1
        if (w <= 0 || h <= 0) return false
        var x1 = pt1.x
        var y1 = pt1.y
        var x2 = pt2.x
        var y2 = pt2.y

        fun b(c: Boolean) = if (c) 1 else 0
        var c1 = b(x1 < 0) + b(x1 > right) * 2 + b(y1 < 0) * 4 + b(y1 > bottom) * 8
        var c2 = b(x2 < 0) + b(x2 > right) * 2 + b(y2 < 0) * 4 + b(y2 > bottom) * 8
        if ((c1 and c2) == 0 && (c1 or c2) != 0) {
            var a: Long
            if (c1 and 12 != 0) {
                a = if (c1 < 8) 0 else bottom
                x1 += ((a - y1).toDouble() * (x2 - x1) / (y2 - y1)).toLong()
                y1 = a
                c1 = b(x1 < 0) + b(x1 > right) * 2
            }
            if (c2 and 12 != 0) {
                a = if (c2 < 8) 0 else bottom
                x2 += ((a - y2).toDouble() * (x2 - x1) / (y2 - y1)).toLong()
                y2 = a
                c2 = b(x2 < 0) + b(x2 > right) * 2
            }
            if ((c1 and c2) == 0 && (c1 or c2) != 0) {
                if (c1 != 0) {
                    a = if (c1 == 1) 0 else right
                    y1 += ((a - x1).toDouble() * (y2 - y1) / (x2 - x1)).toLong()
                    x1 = a
                    c1 = 0
                }
                if (c2 != 0) {
                    a = if (c2 == 1) 0 else right
                    y2 += ((a - x2).toDouble() * (y2 - y1) / (x2 - x1)).toLong()
                    x2 = a
                    c2 = 0
                }
            }
        }
        pt1.x = x1
        pt1.y = y1
        pt2.x = x2
        pt2.y = y2
        return (c1 or c2) == 0
    }

    private fun lineAA(img: Canvas3, a1: P, a2: P, color: IntArray) {
        var pt1 = P(a1.x, a1.y)
        var pt2 = P(a2.x, a2.y)
        val width = img.width
        val height = img.height
        if (!clipLine(width.toLong() shl XY_SHIFT, height.toLong() shl XY_SHIFT, pt1, pt2)) return

        var dx = pt2.x - pt1.x
        var dy = pt2.y - pt1.y
        var j = if (dx < 0) -1L else 0L
        val ax = (dx xor j) - j
        var i = if (dy < 0) -1L else 0L
        val ay = (dy xor i) - i

        val xStep: Long
        val yStep: Long
        val ecount0: Int
        val slope0: Int
        if (ax > ay) {
            dy = (dy xor j) - j
            if (j != 0L) {
                val t = pt1
                pt1 = pt2
                pt2 = t
            }
            xStep = XY_ONE
            yStep = (dy shl XY_SHIFT) / (ax or 1)
            pt2.x += XY_ONE
            ecount0 = ((pt2.x shr XY_SHIFT) - (pt1.x shr XY_SHIFT)).toInt()
            j = -(pt1.x and (XY_ONE - 1))
            pt1.y += ((yStep * j) shr XY_SHIFT) + (XY_ONE shr 1)
            var s = ((yStep shr (XY_SHIFT - 5)) and 0x3f).toInt()
            s = s xor (if (yStep < 0) 0x3f else 0)
            slope0 = s
            i = (pt1.x shr (XY_SHIFT - 7)) and 0x78
            j = (pt2.x shr (XY_SHIFT - 7)) and 0x78
        } else {
            dx = (dx xor i) - i
            if (i != 0L) {
                val t = pt1
                pt1 = pt2
                pt2 = t
            }
            xStep = (dx shl XY_SHIFT) / (ay or 1)
            yStep = XY_ONE
            pt2.y += XY_ONE
            ecount0 = ((pt2.y shr XY_SHIFT) - (pt1.y shr XY_SHIFT)).toInt()
            j = -(pt1.y and (XY_ONE - 1))
            pt1.x += ((xStep * j) shr XY_SHIFT) + (XY_ONE shr 1)
            var s = ((xStep shr (XY_SHIFT - 5)) and 0x3f).toInt()
            s = s xor (if (xStep < 0) 0x3f else 0)
            slope0 = s
            i = (pt1.y shr (XY_SHIFT - 7)) and 0x78
            j = (pt2.y shr (XY_SHIFT - 7)) and 0x78
        }
        val slope = if (slope0 and 0x20 != 0) 0x100 else SlopeCorrTable[slope0]

        val t0 = slope shl 7
        val t1 = ((0x78 - i.toInt()) or 4) * slope
        val t2 = (j.toInt() or 4) * slope
        val ep = IntArray(9)
        ep[0] = 0
        ep[8] = slope
        ep[1] = ((((((j - i) and 0x78) or 4) * slope) shr 8) and 0x1ff).toInt()
        ep[3] = ep[1]
        ep[2] = (t1 shr 8) and 0x1ff
        ep[4] = ((((((j - i) + 0x80) or 4) * slope) shr 8) and 0x1ff).toInt()
        ep[5] = ((t1 + t0) shr 8) and 0x1ff
        ep[6] = (t2 shr 8) and 0x1ff
        ep[7] = ((t2 + t0) shr 8) and 0x1ff

        val data = img.data
        val cb = color[0]
        val cg = color[1]
        val cr = color[2]

        fun put(x: Int, y: Int, a: Int) {
            val p = (y * width + x) * 3
            var v0 = data[p].toInt() and 0xff
            v0 += ((cb - v0) * a + 127) shr 8
            v0 += ((cb - v0) * a + 127) shr 8
            var v1 = data[p + 1].toInt() and 0xff
            v1 += ((cg - v1) * a + 127) shr 8
            v1 += ((cg - v1) * a + 127) shr 8
            var v2 = data[p + 2].toInt() and 0xff
            v2 += ((cr - v2) * a + 127) shr 8
            v2 += ((cr - v2) * a + 127) shr 8
            data[p] = v0.toByte()
            data[p + 1] = v1.toByte()
            data[p + 2] = v2.toByte()
        }

        var ecount = ecount0
        var scount = 0
        if (ax > ay) {
            var x = (pt1.x shr XY_SHIFT).toInt()
            while (ecount >= 0) {
                if (x in 0 until width) {
                    val y = ((pt1.y shr XY_SHIFT) - 1).toInt()
                    val epCorr =
                        ep[
                            (((if (scount >= 2) 1 else 0) + 1) and (scount or 2)) * 3 +
                                (((if (ecount >= 2) 1 else 0) + 1) and (ecount or 2)),
                        ]
                    val dist = ((pt1.y shr (XY_SHIFT - 5)) and 31).toInt()
                    if (y in 0 until height) put(x, y, (epCorr * FilterTable[dist + 32] shr 8) and 0xff)
                    if (y + 1 in 0 until height) put(x, y + 1, (epCorr * FilterTable[dist] shr 8) and 0xff)
                    if (y + 2 in 0 until height) put(x, y + 2, (epCorr * FilterTable[63 - dist] shr 8) and 0xff)
                }
                x++
                pt1.y += yStep
                scount++
                ecount--
            }
        } else {
            var y = (pt1.y shr XY_SHIFT).toInt()
            while (ecount >= 0) {
                if (y in 0 until height) {
                    val x = ((pt1.x shr XY_SHIFT) - 1).toInt()
                    val epCorr =
                        ep[
                            (((if (scount >= 2) 1 else 0) + 1) and (scount or 2)) * 3 +
                                (((if (ecount >= 2) 1 else 0) + 1) and (ecount or 2)),
                        ]
                    val dist = ((pt1.x shr (XY_SHIFT - 5)) and 31).toInt()
                    if (x in 0 until width) put(x, y, (epCorr * FilterTable[dist + 32] shr 8) and 0xff)
                    if (x + 1 in 0 until width) put(x + 1, y, (epCorr * FilterTable[dist] shr 8) and 0xff)
                    if (x + 2 in 0 until width) put(x + 2, y, (epCorr * FilterTable[63 - dist] shr 8) and 0xff)
                }
                y++
                pt1.x += xStep
                scount++
                ecount--
            }
        }
    }
}
