package com.xnotes.ailasso

import com.xnotes.ailasso.core.FakeRecognizer
import com.xnotes.ailasso.core.InkStroke
import com.xnotes.ailasso.core.RecognitionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultPresenterTest {
    private val stroke = InkStroke.of(floatArrayOf(0f, 10f), floatArrayOf(0f, 10f))

    private fun presenter(fake: FakeRecognizer, clock: LongArray = longArrayOf(0, 42)): ResultPresenter {
        var i = 0
        return ResultPresenter({ fake }, Dispatchers.Unconfined) { clock[minOf(i++, clock.size - 1)] }
    }

    @Test fun startsIdle() {
        assertEquals(ResultState.Idle, presenter(FakeRecognizer()).state.value)
    }

    @Test fun recognisesStrokesAndReportsConfidenceAndTiming() {
        val fake = FakeRecognizer(RecognitionResult("\\frac{a}{b}", 0.93, -0.1, listOf(1)))
        val p = presenter(fake)
        runBlocking { p.recognize(listOf(stroke, stroke)) }
        assertEquals(ResultState.Done("\\frac{a}{b}", 0.93, 42, 2), p.state.value)
        assertEquals(2, fake.inputs.single().strokes.size)
    }

    @Test fun noStrokesIsEmptyAndNeverCallsTheRecogniser() {
        val fake = FakeRecognizer()
        val p = presenter(fake)
        runBlocking { p.recognize(emptyList()) }
        assertEquals(ResultState.Empty(0), p.state.value)
        assertTrue(fake.inputs.isEmpty())
    }

    @Test fun blankLatexIsEmpty() {
        val p = presenter(FakeRecognizer(RecognitionResult("  ", 0.5, 0.0, emptyList())))
        runBlocking { p.recognize(listOf(stroke)) }
        assertEquals(ResultState.Empty(1), p.state.value)
    }

    @Test fun failureBecomesFailedState() {
        val fake = FakeRecognizer().also { it.failure = IllegalStateException("boom") }
        val p = presenter(fake)
        runBlocking { p.recognize(listOf(stroke)) }
        assertEquals(ResultState.Failed("boom"), p.state.value)
    }

    @Test fun recogniserProviderFailureIsReportedToo() {
        val p = ResultPresenter({ error("model not loadable") }, Dispatchers.Unconfined)
        runBlocking { p.recognize(listOf(stroke)) }
        assertEquals(ResultState.Failed("model not loadable"), p.state.value)
    }

    @Test fun dismissReturnsToIdle() {
        val p = presenter(FakeRecognizer())
        runBlocking { p.recognize(listOf(stroke)) }
        p.dismiss()
        assertEquals(ResultState.Idle, p.state.value)
    }
}
