package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExchangeTest {
    /** Distinct identities even for equal text, as xnotes items are. */
    private class Item(val name: String) {
        override fun toString() = name
    }

    private fun names(l: List<Item>) = l.joinToString(",") { it.name }

    private val bg = Item("bg")
    private val a = Item("a")
    private val b = Item("b")
    private val other = Item("other")
    private val c = Item("c")
    private val formula = Item("F")

    private fun page() = mutableListOf(bg, a, other, b, c)

    @Test fun replaceHidesTheInkAndPutsTheFormulaWhereTheTopStrokeWas() {
        val list = page()
        assertTrue(Exchange(ListSpace(list), listOf(a, b), listOf(formula)).forward())
        assertEquals("bg,other,F,c", names(list))
        assertTrue(list.none { it === a || it === b })
    }

    @Test fun backwardRestoresTheExactOriginalOrder() {
        val list = page()
        val x = Exchange(ListSpace(list), listOf(a, b), listOf(formula))
        x.forward()
        assertTrue(x.backward())
        assertEquals("bg,a,other,b,c", names(list))
    }

    @Test fun forwardAndBackwardAreIdempotent() {
        val list = page()
        val x = Exchange(ListSpace(list), listOf(a, b), listOf(formula))
        x.forward()
        assertTrue(x.forward())
        assertEquals("bg,other,F,c", names(list))
        x.backward()
        assertFalse(x.backward())
        assertEquals("bg,a,other,b,c", names(list))
    }

    @Test fun undoRedoCycleKeepsLinkIntegrity() {
        val list = page()
        val x = Exchange(ListSpace(list), listOf(a, b), listOf(formula))
        repeat(3) {
            x.forward()
            assertEquals(1, list.count { it === formula })
            assertEquals(0, list.count { it === a || it === b })
            x.backward()
            assertEquals(0, list.count { it === formula })
            assertEquals(2, list.count { it === a || it === b })
        }
    }

    @Test fun restoreReplacesTheFormulaAtItsCurrentPositionInOrder() {
        val list = mutableListOf(bg, other, formula, c)
        val x = Exchange(ListSpace(list), listOf(formula), listOf(a, b))
        x.forward()
        assertEquals("bg,other,a,b,c", names(list))
        x.backward()
        assertEquals("bg,other,F,c", names(list))
    }

    @Test fun restoreFollowsAFormulaThatWasReorderedMeanwhile() {
        val list = mutableListOf(formula, bg, other)
        Exchange(ListSpace(list), listOf(formula), listOf(a, b)).forward()
        assertEquals("a,b,bg,other", names(list))
    }

    @Test fun missingInkIsSkippedAndNothingPresentMeansNoChange() {
        val list = mutableListOf(bg, a)
        val x = Exchange(ListSpace(list), listOf(a, b), listOf(formula))
        assertTrue(x.forward())
        assertEquals("bg,F", names(list))
        val none = mutableListOf(bg)
        assertFalse(Exchange(ListSpace(none), listOf(a), listOf(formula)).forward())
        assertEquals("bg", names(none))
    }

    @Test fun identityNotEqualityDecidesMembership() {
        val twin = Item("a")
        val list = mutableListOf(a, twin)
        Exchange(ListSpace(list), listOf(a), listOf(formula)).forward()
        assertEquals(2, list.size)
        assertSame(twin, list[1])
    }

    @Test fun strokesAtTheEndGiveAFormulaAtTheEnd() {
        val list = mutableListOf(bg, a, b)
        Exchange(ListSpace(list), listOf(a, b), listOf(formula)).forward()
        assertEquals("bg,F", names(list))
    }
}
