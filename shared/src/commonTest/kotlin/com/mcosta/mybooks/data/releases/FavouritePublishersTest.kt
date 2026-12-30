package com.mcosta.mybooks.data.releases

import com.mcosta.mybooks.domain.Book
import kotlin.test.Test
import kotlin.test.assertEquals

class FavouritePublishersTest {
    private var id = 1L
    private fun by(publisher: String?) = Book(id = id, title = "Book ${id++}", authors = "Someone", publisher = publisher)

    @Test
    fun publishersWithAtLeastThreeBooks() {
        val books = listOf("Antígona", "antigona", "Antígona", "Asa", "Asa", "[s.n.]", "[s.n.]", "[s.n.]", null).map(::by)
        assertEquals(listOf(FavouritePublisher("Antígona", 3)), favouritePublishers(books))
        assertEquals(emptyList(), favouritePublishers(emptyList()))
    }
}
