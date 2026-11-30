package com.xnotes.ailasso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MiniJsonTest {
    @Test fun parsesNestedValues() {
        val v = MiniJson.obj(MiniJson.parse("""{"a":[1,-2.5e1,{"b":null}],"s":"q\"\\\u0041\n","t":true,"e":{}}"""))
        val a = MiniJson.list(v["a"])
        assertEquals(1.0, a[0])
        assertEquals(-25.0, a[1])
        assertNull(MiniJson.obj(a[2])["b"])
        assertEquals("q\"\\A\n", v["s"])
        assertEquals(true, v["t"])
        assertEquals(emptyMap<String, Any?>(), v["e"])
    }

    @Test fun readsTheFixtureInkLikeOrgJson() {
        val ink = GoldenFixtures.ink("scribble")
        val viaMini = MiniJson.list(MiniJson.parse(String(GoldenFixtures.bytes("scribble.ink.json"))))
        assertEquals(ink.size, viaMini.size)
        assertEquals(ink[0].size, MiniJson.list(viaMini[0]).size)
    }
}
