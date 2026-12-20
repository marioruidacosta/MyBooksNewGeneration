package com.mcosta.mybooks.brainshelf.game

import kotlin.test.Test
import kotlin.test.assertEquals

class ShelfDraftTest {
    private val abcde = listOf("a", "b", "c", "d", "e")

    @Test fun `moves a book`() {
        assertEquals(listOf("b", "c", "a", "d", "e"), ShelfDraft(abcde).move(0, 2).order)
        assertEquals(listOf("e", "a", "b", "c", "d"), ShelfDraft(abcde).move(4, 0).order)
    }

    @Test fun `never moves a locked book`() {
        val d = ShelfDraft(abcde, mapOf(1 to "b"))
        assertEquals(d, d.move(1, 3))
        assertEquals(d, d.move(3, 1))
    }

    @Test fun `skips over a locked slot`() {
        val d = ShelfDraft(abcde, mapOf(1 to "b"))
        assertEquals(listOf("c", "b", "a", "d", "e"), d.move(0, 2).order)
        assertEquals(listOf("a", "b", "d", "e", "c"), d.move(2, 4).order)
        assertEquals(listOf("a", "b", "e", "c", "d"), d.move(4, 2).order)
    }

    @Test fun `ignores out of range moves`() {
        val d = ShelfDraft(abcde)
        assertEquals(d, d.move(-1, 2))
        assertEquals(d, d.move(0, 5))
        assertEquals(d, d.move(2, 2))
    }
}
