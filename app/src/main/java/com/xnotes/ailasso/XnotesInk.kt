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

    /**
     * The handwriting in a lasso selection. Coordinates are page-local, so a selection that spans pages keeps the
     * page with the most strokes (the formula sits on one page).
     */
    fun fromSelection(members: List<Selected>, pages: List<Page>): List<com.xnotes.ailasso.core.InkStroke> {
        val strokes = members.filter { it.item is Stroke }
        val pageIndex = strokes.groupBy { it.pageIndex }.maxByOrNull { it.value.size }?.key ?: return emptyList()
        val picked = java.util.IdentityHashMap<Any, Boolean>().also { m -> strokes.filter { it.pageIndex == pageIndex }.forEach { m[it.item] = true } }
        val items = pages.getOrNull(pageIndex)?.items ?: return emptyList()
        return items.filter { picked.containsKey(it) }.mapNotNull { toInk(it as Stroke) }
    }

    /**
     * The handwriting in an infinite-canvas lasso. Content-space coordinates (one flat plane, no pages; the renderer
     * normalises scale). [zOrdered] is the candidate list back to front, so the drawing order is the z-order as on a page.
     */
    fun fromCanvasItems(members: List<CanvasItem>, zOrdered: List<CanvasItem>): List<com.xnotes.ailasso.core.InkStroke> {
        val picked = java.util.IdentityHashMap<Any, Boolean>().also { m -> members.filterIsInstance<Stroke>().forEach { m[it] = true } }
        return zOrdered.filter { picked.containsKey(it) }.mapNotNull { toInk(it as Stroke) }
    }
}
