package com.mcosta.mybooks.brainshelf.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BridgeDraftTest {
    @Test fun `bridge draft stops at four links`() {
        var d = BridgeDraft("start", "target")
        assertEquals(0, d.links)
        for (w in listOf("a", "b", "c", "d")) {
            assertTrue(d.canAdd)
            d = d.add(w)
        }
        assertEquals(4, d.links)
        assertFalse(d.canAdd)
        assertFailsWith<IllegalStateException> { d.add("e") }
    }

    @Test fun `bridge draft is complete at target and undo keeps start`() {
        var d = BridgeDraft("start", "target").add("a")
        assertFalse(d.isComplete)
        d = d.add("target")
        assertTrue(d.isComplete)
        assertFalse(d.canAdd)
        assertEquals("target", d.last)
        d = d.undo().undo()
        assertEquals(listOf("start"), d.words)
        assertEquals(listOf("start"), d.undo().words)
    }

    @Test fun `bridge draft rejects a repeated word`() {
        val d = BridgeDraft("start", "target").add("a")
        assertFailsWith<IllegalArgumentException> { d.add("a") }
        assertFailsWith<IllegalArgumentException> { d.add("start") }
    }
}
