package com.xnotes.ailasso

import com.xnotes.ailasso.FormulaTestKit.FakeRenderer
import com.xnotes.ailasso.FormulaTestKit.stroke
import com.xnotes.ailasso.FormulaTestKit.tempDir
import com.xnotes.ailasso.core.FormulaAlternative
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.deepCopy
import com.xnotes.core.tools.Tool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaReplacerTest {
    private val dir = tempDir()
    private val a = stroke(100.0 to 100.0, 300.0 to 140.0)
    private val b = stroke(150.0 to 90.0, 250.0 to 160.0)

    @Test fun formulaIsFittedIntoTheInkBoxAndKeepsAspect() {
        val ink = FormulaReplacer.inkBox(listOf(a, b))!!
        val item = FormulaReplacer.build(listOf(a, b), "x^{2}", 0.9, emptyList(), FakeRenderer(), dir)!!
        val r = item.rect
        assertEquals(4.0, r.w / r.h, 1e-9)
        assertTrue(r.w <= ink.w + 1e-9 && r.h <= ink.h + 1e-9)
        assertEquals(ink.centerX, r.centerX, 1e-9)
        assertEquals(ink.centerY, r.centerY, 1e-9)
    }

    @Test fun linkKeepsInkLatexConfidenceAndPlacedBox() {
        val alts = listOf(FormulaAlternative("x^{3}", -1.0))
        val item = FormulaReplacer.build(listOf(a, b), "x^{2}", 0.9, alts, FakeRenderer(), dir)!!
        val link = item.formula!!
        assertEquals(listOf(a, b), link.ink)
        assertSame(a, link.ink[0])
        assertEquals("x^{2}", link.data.latex)
        assertEquals("x^{2}", link.data.recognizedLatex)
        assertEquals(0.9, link.data.confidence, 0.0)
        assertEquals(alts, link.data.alternatives)
        assertEquals(item.rect.x, link.data.placed.x, 0.0)
        assertEquals(item.rect.w, link.data.placed.w, 0.0)
    }

    @Test fun rendersInTheInkColourOpaque() {
        val red = Rgba(200, 10, 10, 255)
        val s = stroke(0.0 to 0.0, 50.0 to 10.0).also { it.config = it.config.copy(rgba = red.withAlpha(128)) }
        val renderer = FakeRenderer()
        FormulaReplacer.build(listOf(s), "y", 1.0, emptyList(), renderer, dir)
        assertEquals(red, renderer.asked.single().second)
    }

    @Test fun nothingIsBuiltWithoutInkOrWhenTheLatexWillNotSetOrDraw() {
        assertNull(FormulaReplacer.build(emptyList(), "x", 1.0, emptyList(), FakeRenderer(), dir))
        assertNull(FormulaReplacer.build(listOf(a), "\\bad", 1.0, emptyList(), FakeRenderer(natural = null), dir))
        assertNull(FormulaReplacer.build(listOf(a), "x", 1.0, emptyList(), FakeRenderer(draws = false), dir))
    }

    @Test fun builderDoesNotTouchTheStrokes() {
        val before = a.bounds()
        FormulaReplacer.build(listOf(a), "x", 1.0, emptyList(), FakeRenderer(), dir)
        assertEquals(before, a.bounds())
    }

    @Test fun copyingAFormulaCopiesItsHiddenInk() {
        val item = FormulaReplacer.build(listOf(a, b), "x", 1.0, emptyList(), FakeRenderer(), dir)!!
        val twin = item.deepCopy(com.xnotes.core.FakeTextMeasurer()) as com.xnotes.core.model.ImageItem
        assertNotNull(twin.formula)
        assertNotSame(item.formula, twin.formula)
        assertNotSame(item.formula!!.ink[0], twin.formula!!.ink[0])
        assertEquals(item.formula!!.ink[0].sampleCount, twin.formula!!.ink[0].sampleCount)
        assertEquals(item.formula!!.data, twin.formula!!.data)
    }

    @Test fun highlighterStrokesAreNeverPickedForHiding() {
        val h = stroke(0.0 to 0.0, 10.0 to 10.0, tool = Tool.HIGHLIGHTER)
        val picked = XnotesInk.canvasStrokes(listOf(a, h), listOf(h, a))
        assertEquals(listOf(a), picked)
    }
}
