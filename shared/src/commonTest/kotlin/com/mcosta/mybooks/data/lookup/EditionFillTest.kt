package com.mcosta.mybooks.data.lookup

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.domain.Book
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EditionFillTest {
    private class MapPrefs : Preferences {
        val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun set(key: String, value: String) { values[key] = value }
    }

    private val prefs = MapPrefs()
    private val saved = mutableListOf<Pair<Book, Book>>()
    private val asked = mutableListOf<String>()
    private var library = listOf<Book>()
    private var answer: (String) -> BnpEdition? = { BnpEdition("1ª ed", "Tânia Ganho") }

    private val fill = EditionFill(
        books = { library },
        lookup = { isbn -> asked += isbn; answer(isbn) },
        save = { book, base -> saved += book to base },
        prefs = prefs,
    )

    @Test
    fun fillsOnlyEmptyFieldsOfBooksWithAnIsbn() = runTest {
        val empty = Book(id = 1, isbn = "9789722370769", title = "O olhar mais azul")
        val half = Book(id = 2, isbn = "9789726084884", title = "A violência e o escárnio", translator = "Mine")
        val full = Book(id = 3, isbn = "9789896412630", title = "Middlemarch", edition = "2ª ed", translator = "Ana")
        val noIsbn = Book(id = 4, title = "Poemas")
        library = listOf(empty, half, full, noIsbn)
        fill.run()
        assertEquals(listOf("9789722370769", "9789726084884"), asked)
        assertEquals(
            listOf(
                empty.copy(edition = "1ª ed", translator = "Tânia Ganho") to empty,
                half.copy(edition = "1ª ed") to half,
            ),
            saved,
        )
    }

    @Test
    fun aBookPorbaseDoesNotKnowIsLeftAlone() = runTest {
        library = listOf(Book(id = 1, isbn = "9789722370769", title = "X"))
        answer = { null }
        fill.run()
        assertEquals(emptyList(), saved)
        assertEquals("done", prefs.get(EditionFill.DONE))
    }

    @Test
    fun marksTheLibraryDoneOnlyWhenEveryRequestWasAnswered() = runTest {
        library = listOf(Book(id = 1, isbn = "9789722370769", title = "X"), Book(id = 2, isbn = "9789726084884", title = "Y"))
        answer = { throw HttpStatusException(503) }
        fill.run()
        assertNull(prefs.get(EditionFill.DONE))
        // PORBASE down: the run stops at the first failure and the next start tries again.
        assertEquals(1, asked.size)
        answer = { BnpEdition("1ª ed", null) }
        fill.run()
        assertEquals("done", prefs.get(EditionFill.DONE))
    }

    @Test
    fun doesNotRunAgainOnceDone() = runTest {
        library = listOf(Book(id = 1, isbn = "9789722370769", title = "X"))
        fill.run()
        asked.clear()
        fill.run()
        assertEquals(emptyList(), asked)
    }
}
