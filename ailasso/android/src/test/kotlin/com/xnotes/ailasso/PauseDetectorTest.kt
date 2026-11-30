package com.xnotes.ailasso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Continuous-mode debounce, driven by a fake clock (plain longs): no sleeping. */
class PauseDetectorTest {
    @Test fun nothingIsDueWithoutStrokes() {
        val d = PauseDetector(800)
        assertEquals(0, d.takeDue(10_000))
        assertNull(d.delayUntilDue(10_000))
    }

    @Test fun dueOnlyAfterTheFullPause() {
        val d = PauseDetector(800)
        d.strokeCommitted(1_000)
        assertEquals(0, d.takeDue(1_799))
        assertEquals(1, d.delayUntilDue(1_799)?.toInt())
        assertEquals(1, d.takeDue(1_800))
        assertEquals(0, d.takeDue(5_000)) // consumed
    }

    @Test fun newStrokesRestartThePauseAndAreBatched() {
        val d = PauseDetector(800)
        d.strokeCommitted(0)
        d.strokeCommitted(500)
        d.strokeCommitted(1_000)
        assertEquals(0, d.takeDue(1_700))
        assertEquals(3, d.takeDue(1_800))
    }

    @Test fun penDownDelaysADuePauseButOnlyWhenSomethingWaits() {
        val d = PauseDetector(800)
        d.penDown(100) // nothing pending: ignored
        assertNull(d.delayUntilDue(100))
        d.strokeCommitted(1_000)
        d.penDown(1_700)
        assertEquals(0, d.takeDue(1_800))
        assertEquals(1, d.takeDue(2_500))
    }
}
