package com.xnotes.ailasso

import com.xnotes.ailasso.core.Box
import com.xnotes.ailasso.core.FormulaAlternative
import com.xnotes.ailasso.core.FormulaPlacement
import com.xnotes.ailasso.core.FormulaReplacement
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.Stroke
import java.io.File

/** A formula rendered to a transparent PNG at [pxW] x [pxH] pixels. */
class RenderedFormula(val file: File, val pxW: Int, val pxH: Int)

/** Draws LaTeX. The Android implementation wraps xnotes' own math renderer; tests use a fake that writes a file. */
interface FormulaRenderer {
    /** The formula's natural size (any consistent unit; only the ratio matters), or null when the LaTeX will not set. */
    fun measure(latex: String): Box?

    /** A picture of [latex] in [color] for a target box of [placedW] x [placedH] content px, saved in [dir]. */
    fun render(latex: String, color: Rgba, placedW: Double, placedH: Double, dir: File): RenderedFormula?
}

/** Builds the formula object that stands in for lassoed ink. No Android types, so it is unit-tested on the JVM. */
object FormulaReplacer {
    /** Fallback ink colour when no stroke has one (should not happen: highlighter strokes are never picked). */
    private val DEFAULT_COLOR = Rgba(0, 0, 0, 255)

    /** Union of the strokes' bounds: the box the formula is fitted into. */
    fun inkBox(strokes: List<Stroke>): Box? {
        val r = strokes.map { it.bounds() }.reduceOrNull { a, b -> a.union(b) } ?: return null
        return Box(r.x, r.y, r.w, r.h)
    }

    /**
     * The picture item for [strokes] recognised as [latex]: rendered in the ink's colour into the ink box (rule in
     * [FormulaPlacement.fit]), carrying the link to the strokes. Null when there is no ink or the LaTeX will not draw.
     * The strokes are not touched here; hiding them is the command's job.
     */
    fun build(
        strokes: List<Stroke>,
        latex: String,
        confidence: Double,
        alternatives: List<FormulaAlternative>,
        renderer: FormulaRenderer,
        dir: File,
    ): ImageItem? {
        val ink = inkBox(strokes) ?: return null
        val natural = renderer.measure(latex) ?: return null
        val placed = FormulaPlacement.fit(ink, natural.w, natural.h)
        val color = strokes.first().renderColor.let { if (it.a == 0) DEFAULT_COLOR else it.withAlpha(OPAQUE) }
        val picture = renderer.render(latex, color, placed.w, placed.h, dir) ?: return null
        val item = ImageItem(ImageData(picture.file, picture.pxW, picture.pxH), Rect(placed.x, placed.y, placed.w, placed.h))
        item.formula = FormulaLink(
            FormulaReplacement(latex = latex, recognizedLatex = latex, confidence = confidence, alternatives = alternatives, placed = placed),
            strokes.toList(),
        )
        return item
    }

    private const val OPAQUE = 255
}
