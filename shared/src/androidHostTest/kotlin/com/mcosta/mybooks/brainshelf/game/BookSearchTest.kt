package com.mcosta.mybooks.brainshelf.game

import com.mcosta.mybooks.brainshelf.BookChoice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookSearchTest {
    private val pride = BookChoice("Q1", "Pride and Prejudice", "Jane Austen")
    private val eyre = BookChoice("Q2", "Jane Eyre", "Charlotte Brontë")
    private val all = listOf(pride, eyre)

    @Test fun `search ignores case and accents`() {
        assertEquals(listOf(pride), BookSearch.filter(all, "austen"))
        assertEquals(listOf(pride), BookSearch.filter(all, "Austen"))
        assertEquals(listOf(pride), BookSearch.filter(all, "Pride"))
        assertEquals(listOf(eyre), BookSearch.filter(all, "Bronte"))
        assertEquals(listOf(eyre), BookSearch.filter(all, "brontë"))
    }

    @Test fun `every word must prefix a word`() {
        assertEquals(listOf(pride), BookSearch.filter(all, "pri aus"))
        assertTrue(BookSearch.filter(all, "pride eyre").isEmpty())
        assertEquals(all, BookSearch.filter(all, "jane"))
    }

    @Test fun `apostrophes are ignored in titles and queries`() {
        val alice = BookChoice("Q3", "Alice's Adventures in Wonderland", "Lewis Carroll")
        val curly = BookChoice("Q4", "The Pilgrim’s Progress", "John Bunyan")
        val books = listOf(pride, alice, curly)
        assertEquals(listOf(alice), BookSearch.filter(books, "alices"))
        assertEquals(listOf(alice), BookSearch.filter(books, "alice's"))
        assertEquals(listOf(alice), BookSearch.filter(books, "alice’s adv"))
        assertEquals(listOf(curly), BookSearch.filter(books, "pilgrims"))
        assertEquals(listOf(curly), BookSearch.filter(books, "pilgrim's"))
    }

    @Test fun `blank query finds nothing`() {
        assertTrue(BookSearch.filter(all, "").isEmpty())
        assertTrue(BookSearch.filter(all, "   ").isEmpty())
    }

    @Test fun `limit caps the result`() {
        assertEquals(1, BookSearch.filter(all, "jane", limit = 1).size)
    }
}
