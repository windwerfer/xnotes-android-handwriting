package com.xnotes.ailasso

import com.xnotes.ailasso.core.Exchange
import com.xnotes.ailasso.core.FormulaPlacement
import com.xnotes.ailasso.core.ItemSpace
import com.xnotes.core.geometry.Affine
import com.xnotes.core.history.Command
import com.xnotes.core.infinite.InfiniteDocument
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.GeometrySnapshot
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke

/** The infinite canvas as an [ItemSpace]: every change goes through the document so the index and the GPU buffers follow. */
class CanvasSpace(private val doc: InfiniteDocument) : ItemSpace<CanvasItem> {
    override fun indexOf(item: CanvasItem): Int = doc.indexOfRef(item)

    override fun insert(at: Int, item: CanvasItem) = doc.add(at.coerceIn(0, doc.itemCount), item)

    override fun removeAll(items: List<CanvasItem>) = doc.removeAll(items)

    override val size: Int get() = doc.itemCount
}

/**
 * Replace: the lassoed strokes leave the item list and the formula picture takes their place. The strokes stay alive in
 * the formula's [FormulaLink], so undo is the exact inverse. [page] is the paged page (so the view repairs just those
 * regions), null on the canvas.
 */
class ReplaceInk(private val swap: Exchange<CanvasItem>, private val page: Page?, private val items: List<CanvasItem>) : Command {
    override fun redo() {
        swap.forward()
    }

    override fun undo() {
        swap.backward()
    }

    override fun touched(locate: (CanvasItem) -> Page?) = page?.let { p -> items.map { p to it } }
}

/**
 * Restore ink: the formula picture leaves and its strokes come back where it stood, carried by the map from where the
 * formula was placed to where it is now, so ink follows a formula that was moved or resized. Geometry is snapshotted
 * so undo returns the strokes to the hidden position the link remembers.
 */
class RestoreInk(
    private val swap: Exchange<CanvasItem>,
    private val page: Page?,
    private val formula: ImageItem,
    private val ink: List<Stroke>,
) : Command {
    private var snapshots: List<GeometrySnapshot> = emptyList()

    override fun redo() {
        if (swap.applied) return
        val placed = formula.formula?.data?.placed
        snapshots = ink.map { it.snapshotGeometry() }
        if (placed != null) {
            val r = formula.rect
            val m = FormulaPlacement.mapping(placed, com.xnotes.ailasso.core.Box(r.x, r.y, r.w, r.h))
            if (!m.isIdentity) {
                val t = Affine(m.sx, 0.0, 0.0, m.sy, m.tx, m.ty)
                ink.forEach { it.applyTransform(t) }
            }
        }
        if (!swap.forward()) ink.zip(snapshots).forEach { (s, snap) -> s.restoreGeometry(snap) }
    }

    override fun undo() {
        if (!swap.applied) return
        swap.backward()
        ink.zip(snapshots).forEach { (s, snap) -> s.restoreGeometry(snap) }
    }

    override fun touched(locate: (CanvasItem) -> Page?) = page?.let { p -> (ink + formula).map { p to it } }
}
