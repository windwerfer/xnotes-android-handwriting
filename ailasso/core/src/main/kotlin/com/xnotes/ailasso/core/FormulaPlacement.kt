package com.xnotes.ailasso.core

/** Scale-and-translate taking one [Box] onto another: `x' = x * sx + tx`, `y' = y * sy + ty`. */
data class BoxMap(val sx: Double, val sy: Double, val tx: Double, val ty: Double) {
    val isIdentity: Boolean get() = sx == 1.0 && sy == 1.0 && tx == 0.0 && ty == 0.0
}

/** Where a recognised formula goes, and how ink follows it back. Pure geometry, no host types. */
object FormulaPlacement {
    /**
     * The rule (D21): the formula is scaled uniformly (aspect kept) to the largest size that fits inside the ink's
     * bounding box and centred on it, so a one-line formula comes out about as tall as the handwriting was and a wide
     * one as wide. A degenerate ink box (a single dot or a flat line has zero width or height) is limited by its
     * other side only; with neither, the natural size is used unscaled. [naturalW]/[naturalH] are the formula's size
     * at any reference font size (only the ratio and the unscaled fallback matter).
     */
    fun fit(ink: Box, naturalW: Double, naturalH: Double): Box {
        if (naturalW <= 0.0 || naturalH <= 0.0) return ink
        val fitW = if (ink.w > EPS) ink.w / naturalW else Double.POSITIVE_INFINITY
        val fitH = if (ink.h > EPS) ink.h / naturalH else Double.POSITIVE_INFINITY
        val s = minOf(fitW, fitH).let { if (it.isInfinite()) 1.0 else it }
        val w = naturalW * s
        val h = naturalH * s
        return Box(ink.centerX - w / 2.0, ink.centerY - h / 2.0, w, h)
    }

    /** The map taking [from] onto [to]; a zero-sized [from] side only translates. */
    fun mapping(from: Box, to: Box): BoxMap {
        val sx = if (from.w > EPS) to.w / from.w else 1.0
        val sy = if (from.h > EPS) to.h / from.h else 1.0
        return BoxMap(sx, sy, to.x - from.x * sx, to.y - from.y * sy)
    }

    private const val EPS = 1e-9
}
