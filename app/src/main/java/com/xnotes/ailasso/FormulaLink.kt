package com.xnotes.ailasso

import com.xnotes.ailasso.core.FormulaReplacement
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.Stroke
import com.xnotes.format.JsonWrite

/**
 * What an `ImageItem` carries when it is a replaced formula: the metadata ([data], pure JVM in `:ailasso:core`) and the
 * hidden [ink], the very strokes that were lassoed. The strokes are not in any item list while hidden, so nothing
 * that renders, hit-tests, exports or searches items can see them, yet they live exactly as long as the formula.
 */
class FormulaLink(val data: FormulaReplacement, val ink: List<Stroke>) {
    /** An independent copy for copy/paste and the autosave snapshot: pasted twins must never share stroke objects. */
    fun duplicate(): FormulaLink = FormulaLink(data, ink.map { Stroke(it) })

    fun withData(next: FormulaReplacement): FormulaLink = FormulaLink(next, ink)

    companion object {
        /** Item keys added to an image item (D23); both are ignored by builds that do not know them. */
        const val KEY_META = "formula"
        const val KEY_INK = "formula_ink"

        /**
         * The link read back from a file: [meta] is the JSON text of [FormulaReplacement], [items] the parsed
         * `formula_ink` array. Null (a plain picture) when the metadata is unreadable or no stroke survived.
         */
        fun read(meta: String?, items: List<CanvasItem>): FormulaLink? {
            val data = meta?.let { FormulaReplacement.fromJson(it) } ?: return null
            val ink = items.filterIsInstance<Stroke>()
            return if (ink.isEmpty()) null else FormulaLink(data, ink)
        }

        /** Writes the two additive keys of [link] into the image object being written; [stroke] is the codec's own stroke writer. */
        internal fun write(j: JsonWrite, link: FormulaLink?, stroke: (Stroke) -> Unit) {
            if (link == null) return
            j.name(KEY_META).value(link.data.toJson())
            j.name(KEY_INK).beginArray()
            for (s in link.ink) stroke(s)
            j.endArray()
        }
    }
}
