package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaPlacementTest {
    @Test fun wideFormulaInTallerBoxIsWidthLimitedAndCentred() {
        val r = FormulaPlacement.fit(Box(100.0, 100.0, 200.0, 100.0), naturalW = 40.0, naturalH = 10.0)
        assertEquals(200.0, r.w, 1e-9)
        assertEquals(50.0, r.h, 1e-9)
        assertEquals(200.0, r.centerX, 1e-9)
        assertEquals(150.0, r.centerY, 1e-9)
    }

    @Test fun tallFormulaInWideBoxIsHeightLimited() {
        val r = FormulaPlacement.fit(Box(0.0, 0.0, 400.0, 30.0), naturalW = 20.0, naturalH = 20.0)
        assertEquals(30.0, r.h, 1e-9)
        assertEquals(30.0, r.w, 1e-9)
    }

    @Test fun aspectIsKept() {
        val r = FormulaPlacement.fit(Box(5.0, 5.0, 77.0, 31.0), naturalW = 90.0, naturalH = 25.0)
        assertEquals(90.0 / 25.0, r.w / r.h, 1e-9)
        assertTrue(r.w <= 77.0 + 1e-9 && r.h <= 31.0 + 1e-9)
    }

    @Test fun flatInkBoxIsLimitedByItsWidthOnly() {
        val r = FormulaPlacement.fit(Box(0.0, 50.0, 80.0, 0.0), naturalW = 40.0, naturalH = 20.0)
        assertEquals(80.0, r.w, 1e-9)
        assertEquals(40.0, r.h, 1e-9)
        assertEquals(50.0, r.centerY, 1e-9)
    }

    @Test fun aSingleDotUsesTheNaturalSize() {
        val r = FormulaPlacement.fit(Box(10.0, 10.0, 0.0, 0.0), naturalW = 40.0, naturalH = 20.0)
        assertEquals(40.0, r.w, 1e-9)
        assertEquals(20.0, r.h, 1e-9)
    }

    @Test fun unusableNaturalSizeKeepsTheInkBox() {
        val ink = Box(1.0, 2.0, 3.0, 4.0)
        assertEquals(ink, FormulaPlacement.fit(ink, 0.0, 5.0))
    }

    @Test fun mappingCarriesAMovedAndScaledFormulaBack() {
        val m = FormulaPlacement.mapping(Box(10.0, 10.0, 100.0, 50.0), Box(210.0, 40.0, 200.0, 100.0))
        assertEquals(2.0, m.sx, 1e-9)
        assertEquals(2.0, m.sy, 1e-9)
        assertEquals(10.0 * m.sx + m.tx, 210.0, 1e-9)
        assertEquals(10.0 * m.sy + m.ty, 40.0, 1e-9)
    }

    @Test fun mappingToTheSameBoxIsIdentity() {
        val b = Box(3.0, 4.0, 50.0, 20.0)
        assertTrue(FormulaPlacement.mapping(b, b).isIdentity)
    }

    @Test fun mappingFromAZeroSizedBoxOnlyTranslates() {
        val m = FormulaPlacement.mapping(Box(0.0, 0.0, 0.0, 0.0), Box(5.0, 6.0, 10.0, 10.0))
        assertEquals(1.0, m.sx, 0.0)
        assertEquals(5.0, m.tx, 0.0)
        assertEquals(6.0, m.ty, 0.0)
    }
}
