package com.mcosta.mybooks.ui.home

import kotlin.test.Test
import kotlin.test.assertEquals

class ActivityCarouselTest {
    @Test
    fun theShownCardStaysShownWhenTheListChanges() {
        // A dated challenge synced in before the one being looked at.
        assertEquals(2, pageAfter(listOf("year-2026", "year-2025"), 1, listOf("year-2026", "dated-a", "year-2025")))
        // Gone: the nearest page that is left.
        assertEquals(1, pageAfter(listOf("year-2026", "dated-a", "year-2025"), 2, listOf("year-2026", "dated-b")))
        assertEquals(0, pageAfter(listOf("year-2026"), 0, listOf("year-2026")))
    }
}
