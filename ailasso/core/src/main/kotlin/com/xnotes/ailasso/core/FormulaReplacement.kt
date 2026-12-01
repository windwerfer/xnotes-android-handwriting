package com.xnotes.ailasso.core

/** An axis-aligned rectangle in the host's content coordinates (own type: xnotes types never enter this module). */
data class Box(val x: Double, val y: Double, val w: Double, val h: Double) {
    val centerX: Double get() = x + w / 2.0
    val centerY: Double get() = y + h / 2.0
}

/** One entry of the recogniser's ranked candidate list (beam search top-k; empty until step 2 fills it). */
data class FormulaAlternative(val latex: String, val score: Double)

/**
 * What a "Replace" keeps about a formula besides the picture: the metadata half of the link between a formula object
 * and the handwriting it replaced (the hidden strokes themselves are host types and travel next to it, see S7).
 *
 * - [latex]: the LaTeX the formula shows now (equals [recognizedLatex] until the user edits it, step c);
 * - [recognizedLatex] and [confidence]: the recogniser's original answer, never overwritten;
 * - [alternatives]: beam top-k, best first, room for step b;
 * - [placed]: where the formula was put when it replaced the ink; "Restore ink" maps this box onto the formula's
 *   current box so ink follows a formula that was moved or scaled meanwhile;
 * - [version]: schema version of the JSON form, see [CURRENT_VERSION].
 */
data class FormulaReplacement(
    val latex: String,
    val recognizedLatex: String = latex,
    val confidence: Double = 0.0,
    val alternatives: List<FormulaAlternative> = emptyList(),
    val placed: Box,
    val version: Int = CURRENT_VERSION,
) {
    /** True once the shown LaTeX differs from what the recogniser said. */
    val edited: Boolean get() = latex != recognizedLatex

    /** Compact JSON text; always written with [CURRENT_VERSION]. */
    fun toJson(): String {
        val sb = StringBuilder("{")
        sb.append("\"v\":").append(CURRENT_VERSION)
        sb.append(",\"latex\":").append(quote(latex))
        sb.append(",\"orig\":").append(quote(recognizedLatex))
        sb.append(",\"conf\":").append(num(confidence))
        sb.append(",\"placed\":[").append(listOf(placed.x, placed.y, placed.w, placed.h).joinToString(",") { num(it) }).append(']')
        if (alternatives.isNotEmpty()) {
            sb.append(",\"alts\":[")
            sb.append(alternatives.joinToString(",") { "{\"latex\":${quote(it.latex)},\"score\":${num(it.score)}}" })
            sb.append(']')
        }
        return sb.append('}').toString()
    }

    companion object {
        /**
         * Schema version of [toJson]. Reading is forgiving: unknown fields are ignored, missing ones default, a newer
         * version is read best-effort (known fields only) and rewritten as this version.
         */
        const val CURRENT_VERSION = 1

        /** Parses [text]; null when it is not a JSON object or carries no usable `latex` or `placed` box. */
        fun fromJson(text: String): FormulaReplacement? {
            val root = runCatching { MiniJson.parse(text) }.getOrNull() as? Map<*, *> ?: return null
            val latex = root["latex"] as? String ?: return null
            val placed = (root["placed"] as? List<*>)?.mapNotNull { (it as? Double)?.takeIf(Double::isFinite) }
                ?.takeIf { it.size == BOX_VALUES }?.let { Box(it[0], it[1], it[2], it[3]) } ?: return null
            val alts = (root["alts"] as? List<*>).orEmpty().mapNotNull { entry ->
                val m = entry as? Map<*, *> ?: return@mapNotNull null
                val l = m["latex"] as? String ?: return@mapNotNull null
                FormulaAlternative(l, (m["score"] as? Double)?.takeIf(Double::isFinite) ?: 0.0)
            }
            return FormulaReplacement(
                latex = latex,
                recognizedLatex = root["orig"] as? String ?: latex,
                confidence = (root["conf"] as? Double)?.takeIf(Double::isFinite) ?: 0.0,
                alternatives = alts,
                placed = placed,
            )
        }

        private const val BOX_VALUES = 4

        private fun num(v: Double): String = if (v.isFinite()) v.toString() else "0.0"

        private fun quote(s: String): String {
            val sb = StringBuilder("\"")
            for (c in s) {
                when {
                    c == '"' -> sb.append("\\\"")
                    c == '\\' -> sb.append("\\\\")
                    c < ' ' -> sb.append("\\u%04x".format(c.code))
                    else -> sb.append(c)
                }
            }
            return sb.append('"').toString()
        }
    }
}
