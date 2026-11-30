package com.xnotes.ailasso

import com.xnotes.ailasso.core.FakeRecognizer
import com.xnotes.ailasso.core.RecognitionInput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Proves the android module sees the core (and its FakeRecognizer) on its test classpath. */
class AiLassoTest {
    @Test fun stubIsDisabled() = assertFalse(AiLasso.ENABLED)

    @Test fun fakeRecognizerIsUsableFromTheAndroidModule() {
        val fake = FakeRecognizer()
        val r = runBlocking { fake.recognize(RecognitionInput(emptyList())) }
        assertEquals("x^{2}+1", r.latex)
        assertEquals(1, fake.inputs.size)
    }
}
