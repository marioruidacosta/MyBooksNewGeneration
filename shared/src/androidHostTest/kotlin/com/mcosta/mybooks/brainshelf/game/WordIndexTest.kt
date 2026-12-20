package com.mcosta.mybooks.brainshelf.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WordIndexTest {
    @Test fun `suggest ranks common words first`() {
        val idx = WordIndex(listOf("oboe", "ocean", "oceanic", "ocelot"), setOf("ocean"))
        assertEquals(listOf("ocean", "oceanic", "ocelot"), idx.suggest(" OCE"))
    }

    @Test fun `empty prefix gives nothing`() {
        val idx = WordIndex(listOf("a", "b"), emptySet())
        assertEquals(emptyList(), idx.suggest("  "))
    }

    @Test fun `suggest respects the limit`() {
        val idx = WordIndex(listOf("aa", "ab", "ac", "ad"), setOf("ad"))
        assertEquals(listOf("ad", "aa"), idx.suggest("a", limit = 2))
    }

    @Test fun `contains trims and lowercases`() {
        val idx = WordIndex(listOf("ocean"), emptySet())
        assertTrue(" Ocean " in idx)
        assertFalse("oce" in idx)
    }
}
