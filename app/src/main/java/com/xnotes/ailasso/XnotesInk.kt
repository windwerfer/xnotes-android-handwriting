package com.xnotes.ailasso

import com.xnotes.canvas.Selected
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.tools.Tool

/**
 * The one adapter between xnotes strokes and the recogniser's own [InkStroke]; xnotes types never enter
 * `:ailasso:core`. Page-local coordinates (content-space on the infinite canvas), z-order (index in the page's items) as drawing order (decision D2).
 */
object XnotesInk {
    /** One stroke's samples, or null for what is not handwriting: highlighter ink and empty strokes. */
    fun toInk(stroke: Stroke): com.xnotes.ailasso.core.InkStroke? {
        if (stroke.tool == Tool.HIGHLIGHTER || stroke.sampleCount == 0) return null
        return com.xnotes.ailasso.core.InkStroke(
            List(stroke.sampleCount) { com.xnotes.ailasso.core.InkPoint(stroke.xAt(it).toFloat(), stroke.yAt(it).toFloat()) },
        )
    }

    /** The strokes of a paged lasso that were recognised (z-order) and the page they sit on. */
    class PagedPick(val page: Page, val strokes: List<Stroke>)

    /**
     * The handwriting in a lasso selection. Coordinates are page-local, so a selection that spans pages keeps the
     * page with the most strokes (the formula sits on one page).
     */
    fun fromSelection(members: List<Selected>, pages: List<Page>): List<com.xnotes.ailasso.core.InkStroke> =
        pagedPick(members, pages)?.strokes?.mapNotNull { toInk(it) } ?: emptyList()

    /** Same pick as [fromSelection] but as xnotes strokes (what Replace hides), without highlighter and empty strokes. */
    fun pagedPick(members: List<Selected>, pages: List<Page>): PagedPick? {
        val strokes = members.filter { it.item is Stroke }
        val pageIndex = strokes.groupBy { it.pageIndex }.maxByOrNull { it.value.size }?.key ?: return null
        val picked = java.util.IdentityHashMap<Any, Boolean>().also { m -> strokes.filter { it.pageIndex == pageIndex }.forEach { m[it.item] = true } }
        val page = pages.getOrNull(pageIndex) ?: return null
        return PagedPick(page, page.items.filter { picked.containsKey(it) }.map { it as Stroke }.filter { toInk(it) != null })
    }

    /**
     * The handwriting in an infinite-canvas lasso. Content-space coordinates (one flat plane, no pages; the renderer
     * normalises scale). [zOrdered] is the candidate list back to front, so the drawing order is the z-order as on a page.
     */
    fun fromCanvasItems(members: List<CanvasItem>, zOrdered: List<CanvasItem>): List<com.xnotes.ailasso.core.InkStroke> =
        canvasStrokes(members, zOrdered).mapNotNull { toInk(it) }

    /** Same pick as [fromCanvasItems] but as xnotes strokes, without highlighter and empty strokes. */
    fun canvasStrokes(members: List<CanvasItem>, zOrdered: List<CanvasItem>): List<Stroke> {
        val picked = java.util.IdentityHashMap<Any, Boolean>().also { m -> members.filterIsInstance<Stroke>().forEach { m[it] = true } }
        return zOrdered.filter { picked.containsKey(it) }.map { it as Stroke }.filter { toInk(it) != null }
    }
}
