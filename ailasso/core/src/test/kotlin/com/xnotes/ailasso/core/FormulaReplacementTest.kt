package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaReplacementTest {
    private val box = Box(10.0, 20.5, 300.25, 40.0)

    private fun sample() = FormulaReplacement(
        latex = "x^{2}+1",
        recognizedLatex = "X^{2}+1",
        confidence = 0.93,
        alternatives = listOf(FormulaAlternative("x^{2}+1", -0.1), FormulaAlternative("x^2+l", -2.5)),
        placed = box,
    )

    @Test fun roundTripKeepsEveryField() {
        val back = FormulaReplacement.fromJson(sample().toJson())
        assertEquals(sample(), back)
        assertTrue(back!!.edited)
    }

    @Test fun roundTripEscapesAwkwardLatex() {
        val tricky = FormulaReplacement(latex = "a\\\\b \"q\" \n\t\u0001 é \\frac{1}{2}", placed = box)
        assertEquals(tricky, FormulaReplacement.fromJson(tricky.toJson()))
    }

    @Test fun noAlternativesWritesNoKeyAndReadsEmpty() {
        val json = FormulaReplacement(latex = "y", placed = box).toJson()
        assertFalse(json.contains("alts"))
        assertEquals(emptyList<FormulaAlternative>(), FormulaReplacement.fromJson(json)!!.alternatives)
    }

    @Test fun unknownFieldsAreIgnored() {
        val json = """{"v":1,"latex":"z","placed":[0,0,1,1],"future":{"a":[1,2]},"alts":[{"latex":"q","score":1,"extra":true}]}"""
        val r = FormulaReplacement.fromJson(json)!!
        assertEquals("z", r.latex)
        assertEquals(listOf(FormulaAlternative("q", 1.0)), r.alternatives)
    }

    @Test fun missingOptionalFieldsDefault() {
        val r = FormulaReplacement.fromJson("""{"latex":"z","placed":[1,2,3,4]}""")!!
        assertEquals("z", r.recognizedLatex)
        assertEquals(0.0, r.confidence, 0.0)
        assertFalse(r.edited)
        assertEquals(FormulaReplacement.CURRENT_VERSION, r.version)
    }

    @Test fun newerVersionIsReadBestEffortAndNormalised() {
        val r = FormulaReplacement.fromJson("""{"v":99,"latex":"z","placed":[1,2,3,4],"conf":0.5}""")!!
        assertEquals(0.5, r.confidence, 0.0)
        assertTrue(r.toJson().startsWith("{\"v\":${FormulaReplacement.CURRENT_VERSION},"))
    }

    @Test fun malformedAndIncompleteInputIsNull() {
        assertNull(FormulaReplacement.fromJson(""))
        assertNull(FormulaReplacement.fromJson("[1]"))
        assertNull(FormulaReplacement.fromJson("""{"latex":"z"}"""))
        assertNull(FormulaReplacement.fromJson("""{"placed":[1,2,3,4]}"""))
        assertNull(FormulaReplacement.fromJson("""{"latex":"z","placed":[1,2,3]}"""))
        assertNull(FormulaReplacement.fromJson("""{"latex":"z","placed":[1,2,"a",4]}"""))
    }

    @Test fun badAlternativeEntriesAreSkipped() {
        val r = FormulaReplacement.fromJson("""{"latex":"z","placed":[0,0,1,1],"alts":[3,{"score":1},{"latex":"ok","score":"x"}]}""")!!
        assertEquals(listOf(FormulaAlternative("ok", 0.0)), r.alternatives)
    }

    @Test fun nonFiniteNumbersAreWrittenAsZero() {
        val r = FormulaReplacement(latex = "z", confidence = Double.NaN, placed = box)
        assertEquals(0.0, FormulaReplacement.fromJson(r.toJson())!!.confidence, 0.0)
    }
}
