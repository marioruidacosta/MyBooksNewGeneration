package com.mcosta.mybooks.physical

import com.mcosta.mybooks.domain.Book
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals

class ShelfGroupsTest {
    private val zone = TimeZone.UTC
    private fun at(y: Int, m: Int, d: Int = 10) = LocalDate(y, m, d).atStartOfDayIn(zone).toEpochMilliseconds()
    private fun book(title: String, authors: String, dateAdded: Long = 0, dateRead: Long? = null) =
        Book(id = title.hashCode().toLong(), title = title, authors = authors, dateAdded = dateAdded, dateRead = dateRead)

    /** Dividers as "[X]", books by title. */
    private fun show(items: List<ShelfItem>) = items.map { if (it is ShelfItem.Divider) "[${it.label}]" else (it as ShelfItem.Shelved).book.title }

    @Test
    fun keepsTheShelfOrderWithoutDividers() {
        val books = listOf(book("b", "Eça de Queirós"), book("a", "José Saramago"))
        assertEquals(listOf("b", "a"), show(shelfItems(books, ShelfDivider.NONE, zone)))
    }

    @Test
    fun byLetterSortsByTheFirstAuthorsSurnameWithAccentsAside() {
        val books = listOf(
            book("saramago", "José Saramago"),
            book("tavares", "Miguel Sousa Tavares"),
            book("queiros", "Eça de Queirós"),
            book("anon", ""),
            book("both", "Ágata Silva, Rui Zink"),
        )
        assertEquals(
            listOf("[Q]", "queiros", "[S]", "saramago", "both", "[T]", "tavares", "[#]", "anon"),
            show(shelfItems(books, ShelfDivider.LETTER, zone)),
        )
    }

    @Test
    fun byYearPutsTheNewestYearReadFirstAndUnreadLast() {
        val books = listOf(
            book("old", "A", dateRead = at(2019, 5)),
            book("none", "B"),
            book("new", "C", dateRead = at(2026, 2)),
            book("new2", "D", dateRead = at(2026, 11)),
        )
        assertEquals(listOf("[2026]", "new", "new2", "[2019]", "old", "[Not read]", "none"), show(shelfItems(books, ShelfDivider.YEAR, zone)))
    }

    @Test
    fun byMonthPutsTheNewestMonthAddedFirst() {
        val books = listOf(
            book("nov", "A", dateAdded = at(2026, 11)),
            book("dec", "B", dateAdded = at(2026, 12, 3)),
            book("dec2", "C", dateAdded = at(2026, 12, 20)),
        )
        assertEquals(listOf("[December 2026]", "dec", "dec2", "[November 2026]", "nov"), show(shelfItems(books, ShelfDivider.MONTH, zone)))
    }
}
