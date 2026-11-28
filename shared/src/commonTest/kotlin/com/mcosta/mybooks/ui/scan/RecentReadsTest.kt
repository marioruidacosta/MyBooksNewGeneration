package com.mcosta.mybooks.ui.scan

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentReadsTest {
    @Test
    fun sameIsbnWithinTheWindowIsNotFresh() {
        var now = 0L
        val reads = RecentReads(windowMs = 4_000, clock = { now })
        assertTrue(reads.fresh("9789720047144"))
        now = 3_000
        // Still in view: the camera reads it on every frame.
        assertFalse(reads.fresh("9789720047144"))
        assertTrue(reads.fresh("9780441013593"))
        now = 8_000
        assertTrue(reads.fresh("9789720047144"))
    }
}
