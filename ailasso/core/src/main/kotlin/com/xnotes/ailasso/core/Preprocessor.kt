package com.xnotes.ailasso.core

/**
 * Port of `hw/data.py` `preprocess(img, 384, color=True)` (eval path): crop the white margin, fit into
 * [SIZE] x [SIZE] with PIL bicubic, pad with black, normalise. Output is CHW float32, the encoder's `pixel_values`.
 */
object Preprocessor {
    const val SIZE = 384
    private const val MEAN = 0.7931 // python floats; weak against float32 arrays, so they act as float32 below
    private const val STD = 0.1738

    class Crop(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
    }

    /** `crop_margin`: box of pixels whose min-max-normalised PIL luma is below 200 (null: flat image, keep it whole). */
    fun cropBox(img: RgbImage): Crop {
        val n = img.width * img.height
        val l = IntArray(n)
        var lo = Int.MAX_VALUE
        var hi = Int.MIN_VALUE
        for (i in 0 until n) {
            val r = img.data[i * 3].toInt() and 0xff
            val g = img.data[i * 3 + 1].toInt() and 0xff
            val b = img.data[i * 3 + 2].toInt() and 0xff
            l[i] = (r * 19595 + g * 38470 + b * 7471 + 0x8000) shr 16 // PIL convert("L")
            if (l[i] < lo) lo = l[i]
            if (l[i] > hi) hi = l[i]
        }
        if (hi == lo) return Crop(0, 0, img.width, img.height)
        val loF = lo.toFloat()
        val range = hi.toFloat() - loF
        var x0 = Int.MAX_VALUE
        var y0 = Int.MAX_VALUE
        var x1 = -1
        var y1 = -1
        for (y in 0 until img.height) {
            for (x in 0 until img.width) {
                if ((l[y * img.width + x].toFloat() - loF) / range * 255f < 200f) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
            }
        }
        return Crop(x0, y0, x1 + 1, y1 + 1)
    }

    /** Fitted size after the crop: `round(w * r)` with python's half-even rounding. */
    fun fittedSize(w: Int, h: Int): Pair<Int, Int> {
        val r = minOf(SIZE.toDouble() / w, SIZE.toDouble() / h)
        return Pair(maxOf(1, Math.rint(w * r).toInt()), maxOf(1, Math.rint(h * r).toInt()))
    }

    fun preprocess(img: RgbImage): FloatArray {
        val c = cropBox(img)
        val cropped = ByteArray(c.width * c.height * 3)
        for (y in 0 until c.height) {
            System.arraycopy(
                img.data,
                ((c.top + y) * img.width + c.left) * 3,
                cropped,
                y * c.width * 3,
                c.width * 3,
            )
        }
        val (nw, nh) = fittedSize(c.width, c.height)
        val small = PilResize.resize(cropped, c.width, c.height, 3, nw, nh)
        val dw = SIZE - nw
        val dh = SIZE - nh
        val offX = dw / 2 // ImageOps.expand left/top = dw // 2
        val offY = dh / 2
        val plane = SIZE * SIZE
        val out = FloatArray(3 * plane)
        val meanF = MEAN.toFloat()
        val stdF = STD.toFloat()
        // padding is black: (0 / 255 - mean) / std
        val pad = (0.0f / 255.0f - meanF) / stdF
        out.fill(pad)
        for (y in 0 until nh) {
            for (x in 0 until nw) {
                for (ch in 0 until 3) {
                    val v = (small[(y * nw + x) * 3 + ch].toInt() and 0xff).toFloat() / 255.0f
                    out[ch * plane + (y + offY) * SIZE + x + offX] = (v - meanF) / stdF
                }
            }
        }
        return out
    }
}
