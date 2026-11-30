package com.xnotes.ailasso.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater

/** Golden fixtures written by `handwriter/tools/golden_for_android.py` into `src/test/resources/golden`. */
object GoldenFixtures {
    val names =
        listOf("line_h", "diag_curve", "dot", "dot_and_line", "formula_x2_plus_1", "wide", "tall", "scribble", "tiny", "circle_offset")

    fun bytes(name: String): ByteArray =
        GoldenFixtures::class.java.getResourceAsStream("/golden/$name")?.use { it.readBytes() } ?: error("missing fixture $name")

    fun ink(name: String): List<InkStroke> {
        val a = JSONArray(String(bytes("$name.ink.json")))
        return (0 until a.length()).map { i ->
            val s = a.getJSONArray(i)
            InkStroke(List(s.length()) { InkPoint(s.getJSONArray(it).getDouble(0).toFloat(), s.getJSONArray(it).getDouble(1).toFloat()) })
        }
    }

    fun meta(name: String) = JSONObject(String(bytes("$name.json")))

    /** Minimal PNG reader (8-bit RGB, non-interlaced): `javax.imageio` is not on the Android unit-test classpath. */
    fun png(name: String): RgbImage {
        val b = bytes("$name.png")
        val bb = ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN)
        var pos = 8
        var w = 0
        var h = 0
        val idat = java.io.ByteArrayOutputStream()
        while (pos < b.size) {
            val len = bb.getInt(pos)
            val type = String(b, pos + 4, 4, Charsets.US_ASCII)
            if (type == "IHDR") {
                w = bb.getInt(pos + 8)
                h = bb.getInt(pos + 12)
                check(
                    b[pos + 16].toInt() == 8 && b[pos + 17].toInt() == 2 && b[pos + 20].toInt() == 0,
                ) { "only 8-bit RGB non-interlaced PNG" }
            }
            if (type == "IDAT") idat.write(b, pos + 8, len)
            pos += 12 + len
        }
        val inf = Inflater().apply { setInput(idat.toByteArray()) }
        val stride = w * 3
        val raw = ByteArray((stride + 1) * h)
        var got = 0
        while (got < raw.size) {
            val n = inf.inflate(raw, got, raw.size - got)
            check(n > 0)
            got += n
        }
        val out = ByteArray(stride * h)
        for (y in 0 until h) {
            val f = raw[y * (stride + 1)].toInt()
            for (x in 0 until stride) {
                val cur = raw[y * (stride + 1) + 1 + x].toInt() and 0xff
                val left = if (x >= 3) out[y * stride + x - 3].toInt() and 0xff else 0
                val up = if (y > 0) out[(y - 1) * stride + x].toInt() and 0xff else 0
                val ul = if (y > 0 && x >= 3) out[(y - 1) * stride + x - 3].toInt() and 0xff else 0
                val v =
                    when (f) {
                        0 -> cur
                        1 -> cur + left
                        2 -> cur + up
                        3 -> cur + (left + up) / 2
                        else -> {
                            val p = left + up - ul
                            val pa = Math.abs(p - left)
                            val pb = Math.abs(p - up)
                            val pc = Math.abs(p - ul)
                            cur +
                                if (pa <= pb && pa <= pc) {
                                    left
                                } else if (pb <= pc) {
                                    up
                                } else {
                                    ul
                                }
                        }
                    }
                out[y * stride + x] = v.toByte()
            }
        }
        return RgbImage(w, h, out)
    }

    fun tensor(name: String): FloatArray {
        val raw = GZIPInputStream(ByteArrayInputStream(bytes("$name.tensor.f32.gz"))).readBytes()
        val fb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }

    fun ids(name: String): List<Int> = meta(name).getJSONArray("ids").let { a -> (0 until a.length()).map { a.getInt(it) } }

    fun tokenizerCases(): JSONArray = JSONArray(String(bytes("tokenizer_cases.json")))

    /** Wherever the model files live; tests that need them are skipped when absent. */
    fun modelDir(): java.io.File? {
        val p = System.getProperty("ailasso.model.dir") ?: System.getenv("AILASSO_MODEL_DIR") ?: "/workspace/xnotes-model/v5-colour"
        return java.io.File(p).takeIf { java.io.File(it, "encoder_fp16.onnx").exists() && java.io.File(it, "tokenizer.json").exists() }
    }
}
