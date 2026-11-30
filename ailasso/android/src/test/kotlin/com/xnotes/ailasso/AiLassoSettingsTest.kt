package com.xnotes.ailasso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiLassoSettingsTest {
    private class MapStore(val map: MutableMap<String, String> = mutableMapOf()) : KeyValueStore {
        override fun getString(key: String) = map[key]

        override fun putString(key: String, value: String) {
            map[key] = value
        }
    }

    @Test fun defaultsToLassoInkOnly() {
        assertEquals(AiMode.LASSO_INK, AiLassoSettings(MapStore()).mode)
    }

    @Test fun modeSurvivesANewSettingsObjectOverTheSameStore() {
        val store = MapStore()
        AiLassoSettings(store).mode = AiMode.LASSO_INK
        assertEquals(AiMode.LASSO_INK, AiLassoSettings(store).mode)
        assertEquals("lasso_ink", store.map["mode"])
    }

    @Test fun unknownOrUnimplementedStoredModeFallsBackToTheDefault() {
        assertEquals(AiMode.DEFAULT, AiLassoSettings(MapStore(mutableMapOf("mode" to "nonsense"))).mode)
        // Continuous and background are stubs: a stored value (e.g. from a later build) must not arm them.
        assertEquals(AiMode.DEFAULT, AiLassoSettings(MapStore(mutableMapOf("mode" to "continuous"))).mode)
    }

    @Test fun onlyLassoInkIsImplementedForNow() {
        assertEquals(listOf(AiMode.LASSO_INK), AiMode.entries.filter { it.implemented })
    }

    @Test fun fakeRecognizerFlagPersists() {
        val store = MapStore()
        assertFalse(AiLassoSettings(store).useFake)
        AiLassoSettings(store).useFake = true
        assertTrue(AiLassoSettings(store).useFake)
    }
}
