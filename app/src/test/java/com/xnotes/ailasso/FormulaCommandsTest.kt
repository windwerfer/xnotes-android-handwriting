package com.xnotes.ailasso

import com.xnotes.ailasso.FormulaTestKit.FakeRenderer
import com.xnotes.ailasso.FormulaTestKit.stroke
import com.xnotes.ailasso.FormulaTestKit.tempDir
import com.xnotes.ailasso.core.Exchange
import com.xnotes.ailasso.core.ListSpace
import com.xnotes.core.geometry.Rect
import com.xnotes.core.history.History
import com.xnotes.core.infinite.InfiniteDocument
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replace / Restore as xnotes commands on a real [Page], through the real [History] (undo/redo of both). */
class FormulaCommandsTest {
    private val background = stroke(0.0 to 0.0, 5.0 to 5.0)
    private val a = stroke(100.0 to 100.0, 300.0 to 140.0)
    private val between = stroke(400.0 to 400.0, 410.0 to 410.0)
    private val b = stroke(150.0 to 90.0, 250.0 to 160.0)
    private val page = Page(1000.0, 1000.0, mutableListOf<CanvasItem>(background, a, between, b))
    private val history = History()

    private fun formula(): ImageItem = FormulaReplacer.build(listOf(a, b), "x^{2}", 0.9, emptyList(), FakeRenderer(), tempDir())!!

    private fun replace(): ImageItem {
        val item = formula()
        val swap = Exchange(ListSpace(page.items), listOf<CanvasItem>(a, b), listOf<CanvasItem>(item))
        assertTrue(swap.forward())
        history.push(ReplaceInk(swap, page, listOf(a, b, item)))
        return item
    }

    private fun restore(item: ImageItem): Boolean {
        val link = item.formula!!
        val swap = Exchange(ListSpace(page.items), listOf<CanvasItem>(item), link.ink)
        val c = RestoreInk(swap, page, item, link.ink)
        c.redo()
        if (!swap.applied) return false
        history.push(c)
        return true
    }

    private fun ids() = page.items.map {
        when {
            it === background -> "bg"
            it === a -> "a"
            it === b -> "b"
            it === between -> "between"
            else -> "F"
        }
    }

    @Test fun replaceHidesInkBehindTheFormula() {
        val item = replace()
        assertEquals(listOf("bg", "between", "F"), ids())
        assertTrue(page.items.none { it === a || it === b })
        assertSame(a, item.formula!!.ink[0])
        assertEquals(1, page.items.count { it === item })
    }

    @Test fun undoAndRedoReplace() {
        val item = replace()
        history.undo()
        assertEquals(listOf("bg", "a", "between", "b"), ids())
        assertNotNull(item.formula)
        history.redo()
        assertEquals(listOf("bg", "between", "F"), ids())
        history.undo()
        history.undo()
        assertFalse(history.canUndo)
        assertEquals(listOf("bg", "a", "between", "b"), ids())
    }

    @Test fun restoreBringsTheInkBackAtTheFormulasPlace() {
        val item = replace()
        assertTrue(restore(item))
        assertEquals(listOf("bg", "between", "a", "b"), ids())
        assertTrue(page.items.none { it === item })
    }

    @Test fun undoRestoreHidesTheInkAgainAndKeepsTheLink() {
        val item = replace()
        restore(item)
        history.undo()
        assertEquals(listOf("bg", "between", "F"), ids())
        assertEquals(2, item.formula!!.ink.size)
        history.redo()
        assertEquals(listOf("bg", "between", "a", "b"), ids())
        history.undo()
        history.undo()
        assertEquals(listOf("bg", "a", "between", "b"), ids())
    }

    @Test fun restoreFollowsAFormulaThatWasMovedAndScaled() {
        val item = replace()
        val inkBefore = a.bounds()
        val placed = item.formula!!.data.placed
        // The user moved the picture 500 right, 200 down and doubled it.
        item.rect = Rect(placed.x * 2 + 500.0, placed.y * 2 + 200.0, placed.w * 2, placed.h * 2)
        restore(item)
        val after = a.bounds()
        assertEquals(inkBefore.w * 2, after.w, 1e-6)
        assertEquals(inkBefore.x * 2 + 500.0, after.x, 1e-6)
        assertEquals(inkBefore.y * 2 + 200.0, after.y, 1e-6)
        // Undoing the restore puts the strokes back where the link remembers them.
        history.undo()
        assertEquals(inkBefore, a.bounds())
    }

    @Test fun restoreOfAnUnmovedFormulaLeavesTheInkExactlyWhereItWas() {
        val before = listOf(a, b).map { it.bounds() }
        val item = replace()
        restore(item)
        assertEquals(before, listOf(a, b).map { it.bounds() })
    }

    @Test fun restoreWithoutTheFormulaOnThePageDoesNothing() {
        val item = formula()
        assertFalse(restore(item))
        assertEquals(listOf("bg", "a", "between", "b"), ids())
        assertFalse(history.canUndo)
    }

    @Test fun commandsReportTheirPageRegionsForRepair() {
        val item = replace()
        val touched = history.nextUndo!!.touched { null }!!
        assertTrue(touched.all { it.first === page })
        assertTrue(touched.any { it.second === item })
        assertTrue(touched.any { it.second === a })
    }

    @Test fun theCanvasSpaceReplacesAndRestoresThroughTheDocument() {
        val doc = InfiniteDocument()
        listOf<CanvasItem>(background, a, between, b).forEach { doc.add(it) }
        val item = formula()
        val swap = Exchange(CanvasSpace(doc), listOf<CanvasItem>(a, b), listOf<CanvasItem>(item))
        assertTrue(swap.forward())
        assertEquals(3, doc.itemCount)
        assertEquals(2, doc.indexOfRef(item))
        assertEquals(-1, doc.indexOfRef(a))
        assertNull(doc.itemsIn(Rect(95.0, 85.0, 5.0, 5.0)).firstOrNull { it === a })
        swap.backward()
        assertEquals(listOf<CanvasItem>(background, a, between, b), doc.items)
    }

    @Test fun selectedFormulaIsOnlyAReplacedPictureOnItsOwn() {
        val item = formula()
        assertSame(item, AiHooks.selectedFormula(listOf(item)))
        assertNull(AiHooks.selectedFormula(listOf(item, a)))
        assertNull(AiHooks.selectedFormula(listOf(a)))
        assertNull(AiHooks.selectedFormula(emptyList()))
        val plain = ImageItem(item.image, item.rect)
        assertNull(AiHooks.selectedFormula(listOf(plain)))
    }
}
