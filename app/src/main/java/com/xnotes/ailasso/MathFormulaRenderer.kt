package com.xnotes.ailasso

import android.graphics.Bitmap
import com.xnotes.ailasso.core.Box
import com.xnotes.core.model.Rgba
import com.xnotes.platform.MathRendering
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max

/**
 * [FormulaRenderer] over xnotes' own LaTeX engine ([MathRendering], the `io.github.huarangmeng:latex-*` libraries, MIT).
 * Formulas are set in display style and rasterised to PNG: the infinite canvas draws pictures through its image
 * path, and one picture format serves both document modes.
 */
class MathFormulaRenderer : FormulaRenderer {
    override fun measure(latex: String): Box? {
        val box = MathRendering.measure(latex, REF_PT, DISPLAY) ?: return null
        return if (box.width > 0.0 && box.height > 0.0) Box(0.0, 0.0, box.width, box.height) else null
    }

    override fun render(latex: String, color: Rgba, placedW: Double, placedH: Double, dir: File): RenderedFormula? {
        val ref = measure(latex) ?: return null
        // Oversample the target on screen, within bounds that keep memory flat; the item's rect scales the picture.
        val wantPx = (max(placedW, placedH) * OVERSAMPLE).coerceIn(MIN_PX, MAX_PX)
        val sizePt = REF_PT * (wantPx / BITMAP_SCALE) / max(ref.w, ref.h)
        val (bitmap, _) = MathRendering.formulaBitmap(latex, sizePt, color, DISPLAY) ?: return null
        return try {
            purgeOnce(dir)
            dir.mkdirs()
            val file = File.createTempFile("formula", ".png", dir)
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            RenderedFormula(file, ceil(bitmap.width.toDouble()).toInt(), ceil(bitmap.height.toDouble()).toInt())
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val REF_PT = 24.0
        const val DISPLAY = true

        /** [MathRendering]'s export raster is three pixels per content px. */
        const val BITMAP_SCALE = 3.0
        const val OVERSAMPLE = 3.0
        const val MIN_PX = 256.0
        const val MAX_PX = 2048.0
        const val PNG_QUALITY = 100

        @Volatile private var purged = false

        /** Pictures of an earlier process are never in use (the open note is reloaded into its own temp dir). */
        fun purgeOnce(dir: File) {
            if (purged) return
            purged = true
            dir.listFiles()?.forEach { it.delete() }
        }
    }
}
