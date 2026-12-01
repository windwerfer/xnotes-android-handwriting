package com.xnotes.ailasso

import com.xnotes.canvas.Selected
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XnotesInkTest {
    private fun stroke(tool: Tool = Tool.PEN, vararg pts: Pair<Double, Double>) =
        Stroke(tool, ToolDefaults.configFor(tool), pts.map { Sample(it.first, it.second, 1.0) }.toMutableList())

    @Test fun convertsSamplesToPageCoordinates() {
        val ink = XnotesInk.toInk(stroke(Tool.PEN, 1.0 to 2.0, 3.5 to 4.5))!!
        assertEquals(listOf(1f to 2f, 3.5f to 4.5f), ink.points.map { it.x to it.y })
    }

    @Test fun skipsHighlighterAndEmptyStrokes() {
        assertNull(XnotesInk.toInk(stroke(Tool.HIGHLIGHTER, 0.0 to 0.0, 1.0 to 1.0)))
        assertNull(XnotesInk.toInk(stroke(Tool.PEN)))
    }

    @Test fun keepsPageDrawingOrderNotSelectionOrder() {
        val a = stroke(Tool.PEN, 0.0 to 0.0, 1.0 to 1.0)
        val b = stroke(Tool.PEN, 5.0 to 5.0, 6.0 to 6.0)
        val c = stroke(Tool.PEN, 9.0 to 9.0, 9.5 to 9.5)
        val page = Page(100.0, 100.0, mutableListOf(a, b, c))
        // Selected out of order, and without b.
        val ink = XnotesInk.fromSelection(listOf(Selected(0, c), Selected(0, a)), listOf(page))
        assertEquals(listOf(0f, 9f), ink.map { it.points.first().x })
    }

    @Test fun aMultiPageSelectionKeepsThePageWithMostStrokes() {
        val p0 = Page(100.0, 100.0, mutableListOf(stroke(Tool.PEN, 1.0 to 1.0, 2.0 to 2.0)))
        val s1 = stroke(Tool.PEN, 7.0 to 7.0, 8.0 to 8.0)
        val s2 = stroke(Tool.PEN, 3.0 to 3.0, 4.0 to 4.0)
        val p1 = Page(100.0, 100.0, mutableListOf(s1, s2))
        val ink = XnotesInk.fromSelection(listOf(Selected(0, p0.items[0]), Selected(1, s1), Selected(1, s2)), listOf(p0, p1))
        assertEquals(listOf(7f, 3f), ink.map { it.points.first().x })
    }

    @Test fun canvasItemsKeepZOrderAndSkipNonInk() {
        val a = stroke(Tool.PEN, 0.0 to 0.0, 1.0 to 1.0)
        val b = stroke(Tool.HIGHLIGHTER, 5.0 to 5.0, 6.0 to 6.0)
        val c = stroke(Tool.PEN, 900.0 to -40.0, 905.0 to -41.0)
        val d = stroke(Tool.PEN, 3.0 to 3.0, 4.0 to 4.0)
        // Members come in selection order, d is not lassoed; the result follows the z-ordered list.
        val ink = XnotesInk.fromCanvasItems(listOf(c, b, a), listOf(a, b, c, d))
        assertEquals(listOf(0f to 0f, 900f to -40f), ink.map { it.points.first().x to it.points.first().y })
    }
}
