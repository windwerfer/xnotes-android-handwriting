package com.xnotes.ailasso.core

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.sqrt

/** One ink sample. Float32 on purpose: the model's training renders were float32 too. */
data class InkPoint(val x: Float, val y: Float)

/** One pen stroke in drawing order. The core's own type; adapters convert from the host app's strokes. */
class InkStroke(val points: List<InkPoint>) {
    init {
        require(points.isNotEmpty()) { "a stroke needs at least one point" }
    }

    internal val x = FloatArray(points.size) { points[it].x }
    internal val y = FloatArray(points.size) { points[it].y }
    val size get() = points.size

    companion object {
        fun of(x: FloatArray, y: FloatArray): InkStroke {
            require(x.size == y.size)
            return InkStroke(List(x.size) { InkPoint(x[it], y[it]) })
        }
    }
}

/** 8-bit RGB, row-major, `data[(y * width + x) * 3 + c]`. */
class RgbImage(val width: Int, val height: Int, val data: ByteArray)

/**
 * Port of `hw/ink.py` `render_eval(strokes, color=True)`: the image the recogniser was trained on. Time along the
 * whole ink, stroke direction and a constant darkness go into R, G and B (see the Python docstring). The float32
 * arithmetic and its order are kept as in NumPy 2 so the pixels match; [CvDraw] supplies OpenCV's antialiased
 * lines, so the output is byte-identical to `cv2` 5.1.0 for the same input.
 */
object StrokeColourRenderer {
    private const val HPX = 200.0f // eval formula height in px
    private const val WIDTH = 2
    private const val MARGIN = 4
    private const val S = 4 // sub-pixel bits
    private const val INK = 20

    fun render(strokes: List<InkStroke>): RgbImage {
        require(strokes.isNotEmpty())
        var loX = Float.POSITIVE_INFINITY
        var loY = Float.POSITIVE_INFINITY
        var hiX = Float.NEGATIVE_INFINITY
        var hiY = Float.NEGATIVE_INFINITY
        for (s in strokes) {
            for (i in 0 until s.size) {
                if (s.x[i] < loX) loX = s.x[i]
                if (s.x[i] > hiX) hiX = s.x[i]
                if (s.y[i] < loY) loY = s.y[i]
                if (s.y[i] > hiY) hiY = s.y[i]
            }
        }
        val extX = maxOf(hiX - loX, 1.0f)
        val extY = maxOf(hiY - loY, 1.0f)
        val extMax = maxOf(extX, extY)
        // NumPy 2: python floats are "weak", so all of these stay float32.
        val side = minOf(512.0f, HPX * extMax / extY)
        val scale = (side - 2 * MARGIN) / extMax
        val w = (ceil((extX * scale).toDouble()).toFloat() + 2 * MARGIN).toInt()
        val h = (ceil((extY * scale).toDouble()).toFloat() + 2 * MARGIN).toInt()

        val img = Canvas3(w, h)
        img.fill(255)
        val (times, dirs) = strokeFeatures(strokes)
        val rad = maxOf(1, WIDTH / 2)
        for ((k, st) in strokes.withIndex()) {
            val n = st.size
            val qx = IntArray(n) { Math.rint((((st.x[it] - loX) * scale + MARGIN) * (1 shl S)).toDouble()).toInt() }
            val qy = IntArray(n) { Math.rint((((st.y[it] - loY) * scale + MARGIN) * (1 shl S)).toDouble()).toInt() }
            if (n == 1) {
                val c = featureColor(times[k][0].toDouble(), dirs[k][0].toDouble())
                CvDraw.filledCircle(img, qx[0], qy[0], rad shl S, c[2], c[1], c[0], S) // BGR
                continue
            }
            for (i in 1 until n) {
                val c = featureColor(times[k][i].toDouble(), dirs[k][i].toDouble())
                CvDraw.line(img, qx[i - 1], qy[i - 1], qx[i], qy[i], c[2], c[1], c[0], WIDTH, S)
            }
        }
        val rgb = ByteArray(img.data.size)
        var p = 0
        while (p < rgb.size) { // BGR -> RGB
            rgb[p] = img.data[p + 2]
            rgb[p + 1] = img.data[p + 1]
            rgb[p + 2] = img.data[p]
            p += 3
        }
        return RgbImage(w, h, rgb)
    }

    /** `stroke_features`: per-sample normalised arc length (float32) and segment direction in [0, 1]. */
    internal fun strokeFeatures(strokes: List<InkStroke>): Pair<List<FloatArray>, List<FloatArray>> {
        val seglen =
            strokes.map { st ->
                val sl = FloatArray(st.size)
                for (i in 1 until st.size) {
                    val dx = st.x[i] - st.x[i - 1]
                    val dy = st.y[i] - st.y[i - 1]
                    sl[i] = sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                }
                sl
            }
        var sumF = 0.0f // python sum() of float32 scalars accumulates in float32
        for (sl in seglen) sumF += npSum(sl)
        val total = sumF.toDouble() + 1e-6
        val times = ArrayList<FloatArray>()
        val dirs = ArrayList<FloatArray>()
        var acc = 0.0
        for ((k, st) in strokes.withIndex()) {
            val sl = seglen[k]
            val accF = acc.toFloat()
            val totalF = total.toFloat()
            var cum = 0.0f
            times.add(
                FloatArray(sl.size) {
                    cum += sl[it]
                    (accF + cum) / totalF
                },
            )
            if (st.size == 1) {
                dirs.add(floatArrayOf(0.5f))
            } else {
                val pi = Math.PI.toFloat()
                val twoPi = (2 * Math.PI).toFloat()
                val u =
                    FloatArray(st.size - 1) {
                        val ang = atan2((st.y[it + 1] - st.y[it]).toDouble(), (st.x[it + 1] - st.x[it]).toDouble()).toFloat()
                        (ang + pi) / twoPi
                    }
                dirs.add(FloatArray(st.size) { if (it < u.size) u[it] else u[u.size - 1] })
            }
            acc += npSum(sl).toDouble()
        }
        return Pair(times, dirs)
    }

    /** `feature_color(t, d, ink=20)` -> (r, g, b); the python math is double precision with `int()` truncation. */
    internal fun featureColor(t: Double, d: Double): IntArray {
        fun c(v: Double) = v.coerceIn(0.0, 200.0).toInt()
        return intArrayOf(c(INK + t * 140), c(INK + d * 140), c(INK.toDouble()))
    }

    /** `numpy.sum` over a contiguous float32 vector: NumPy's pairwise summation (8 accumulators, blocks of 128). */
    internal fun npSum(a: FloatArray): Float = pairwise(a, 0, a.size)

    private fun pairwise(a: FloatArray, off: Int, n: Int): Float {
        if (n < 8) {
            var res = 0.0f
            // numpy starts the reduction from -0.0 for n < 8, which only matters for an all -0.0 input
            for (i in 0 until n) res += a[off + i]
            return res
        }
        if (n <= 128) {
            val r = FloatArray(8) { a[off + it] }
            var i = 8
            while (i < n - (n % 8)) {
                for (k in 0 until 8) r[k] += a[off + i + k]
                i += 8
            }
            var res = ((r[0] + r[1]) + (r[2] + r[3])) + ((r[4] + r[5]) + (r[6] + r[7]))
            while (i < n) {
                res += a[off + i]
                i++
            }
            return res
        }
        var n2 = n / 2
        n2 -= n2 % 8
        return pairwise(a, off, n2) + pairwise(a, off + n2, n - n2)
    }
}
