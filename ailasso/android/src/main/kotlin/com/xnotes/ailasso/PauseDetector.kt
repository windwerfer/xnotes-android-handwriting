package com.xnotes.ailasso

/**
 * Debounce for continuous mode (not wired to the canvas yet, see HANDOFF.md): the owner calls [strokeCommitted]
 * on each pen-up and polls [takeDue]; a recognition is due once [pauseMs] passed without a new stroke. Time is
 * passed in, so tests use a fake clock instead of sleeping.
 */
class PauseDetector(private val pauseMs: Long = DEFAULT_PAUSE_MS) {
    private var lastStrokeAt = NONE
    private var pending = 0

    /** Strokes committed since the last [takeDue]. */
    val pendingStrokes: Int get() = pending

    fun strokeCommitted(nowMs: Long) {
        lastStrokeAt = nowMs
        pending++
    }

    /** A new pen-down: whatever was waiting is not final yet. */
    fun penDown(nowMs: Long) {
        if (pending > 0) lastStrokeAt = nowMs
    }

    /** Milliseconds until a recognition is due, or null when nothing waits. */
    fun delayUntilDue(nowMs: Long): Long? = if (pending == 0) null else (lastStrokeAt + pauseMs - nowMs).coerceAtLeast(0)

    /** The number of strokes to recognise now (and resets), or 0 when the pause has not elapsed. */
    fun takeDue(nowMs: Long): Int {
        if (pending == 0 || nowMs - lastStrokeAt < pauseMs) return 0
        return pending.also { pending = 0 }
    }

    companion object {
        const val DEFAULT_PAUSE_MS = 800L
        private const val NONE = Long.MIN_VALUE
    }
}
