package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class LatexTokenizerTest {
    private fun tokenizer(): LatexTokenizer? =
        GoldenFixtures.modelDir()?.let { LatexTokenizer.parse(File(it, "tokenizer.json").readText()) }

    @Test fun decodeMatchesPythonFromTexo() {
        // Needs tokenizer.json (vocab only, not weights); skipped like the e2e test when the model dir is absent.
        val tok = tokenizer()
        org.junit.Assume.assumeTrue("no model dir", tok != null)
        val cases = GoldenFixtures.tokenizerCases()
        assertEquals(true, cases.length() > 20)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val ids = c.getJSONArray("ids").let { a -> (0 until a.length()).map { a.getInt(it) } }
            assertEquals("texo #$i", c.getString("texo"), tok!!.decodeTexo(ids))
            assertEquals("latex #$i ${c.getString("texo")}", c.getString("latex"), tok.decode(ids))
        }
    }

    @Test fun fromTexoMatchesPythonOnTheTexoStrings() {
        // The texo -> latex step needs no vocabulary at all, so it always runs.
        val cases = GoldenFixtures.tokenizerCases()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            assertEquals("latex #$i ${c.getString("texo")}", c.getString("latex"), LatexNormalizer.fromTexo(c.getString("texo")))
        }
    }

    @Test fun spotChecks() {
        assertEquals("\\infty", LatexNormalizer.fromTexo("\\infin"))
        assertEquals("x_{i}^{2}", LatexNormalizer.fromTexo("x _ i ^ 2"))
        assertEquals("\\sin x", LatexNormalizer.fromTexo("s i n x"))
        assertEquals("(\\begin{matrix}1&0\\end{matrix})", LatexNormalizer.normalize("\\begin{pmatrix}1&0\\end{pmatrix}"))
        assertEquals("\\tanh x", LatexNormalizer.fromTexo("\\operatorname { t a n h } x"))
        assertEquals("f^{\\prime}", LatexNormalizer.fromTexo("f '"))
    }
}
