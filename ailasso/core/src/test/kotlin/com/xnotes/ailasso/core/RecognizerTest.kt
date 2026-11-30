package com.xnotes.ailasso.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognizerTest {
    private val tokenizer =
        LatexTokenizer.parse(
            """{"model":{"vocab":{"<s>":0,"<pad>":1,"</s>":2,"x":3,"^":4}},"added_tokens":[{"id":0,"content":"<s>","special":true},{"id":1,"content":"<pad>","special":true},{"id":2,"content":"</s>","special":true}]}""",
        )

    @Test fun pipelineRendersDecodesAndDetokenises() {
        val winners = listOf(3, 4, LatexTokenizer.EOS)
        val rec =
            PipelineRecognizer(
                { FloatArray(4) },
                { _, prefix -> FloatArray(5).also { it[winners[prefix.size - 1]] = 10f } },
                tokenizer,
            )
        val ink = GoldenFixtures.ink("formula_x2_plus_1")
        val r = runBlocking { rec.recognize(RecognitionInput(ink)) }
        assertEquals(listOf(0, 3, 4, 2), r.ids)
        assertEquals(tokenizer.decode(r.ids), r.latex)
        assertTrue(r.confidence > 0.99)
    }

    @Test fun emptyInkGivesEmptyResult() {
        val rec = PipelineRecognizer({ error("unused") }, { _, _ -> error("unused") }, tokenizer)
        assertSame(RecognitionResult.EMPTY, runBlocking { rec.recognize(RecognitionInput(emptyList())) })
    }

    @Test fun fakeRecognizerRecordsInputsAndCanFail() {
        val fake = FakeRecognizer(RecognitionResult("a", 0.5, -1.0, listOf(1)))
        val input = RecognitionInput(GoldenFixtures.ink("dot"))
        assertEquals("a", runBlocking { fake.recognize(input) }.latex)
        assertSame(input, fake.inputs.single())
        fake.failure = IllegalStateException("boom")
        val failed = runCatching { runBlocking { fake.recognize(input) } }
        assertEquals("boom", failed.exceptionOrNull()?.message)
    }
}
