package com.mcosta.mybooks.ui.brainshelf.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun `stable ids keep identity when items are added and removed`() {
        val ids = StableIds()
        assertEquals(listOf(0, 1), ids.update(listOf("a", "b")))
        assertEquals(2, ids.initialCount)
        assertEquals(listOf(0, 1, 2), ids.update(listOf("a", "b", "a")))
        assertEquals(listOf(1, 2), ids.update(listOf("b", "a")))
        assertEquals(listOf(1, 3, 2), ids.update(listOf("b", "c", "a")))
        assertEquals(listOf(1, 3, 2), ids.update(listOf("b", "c", "a")))
        assertEquals(listOf(1, 2), ids.update(listOf("b", "a")))
    }
}
