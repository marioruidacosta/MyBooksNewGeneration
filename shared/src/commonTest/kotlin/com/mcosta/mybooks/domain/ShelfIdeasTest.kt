package com.mcosta.mybooks.domain

import com.mcosta.mybooks.domain.ReadingStatus.DID_NOT_FINISH
import com.mcosta.mybooks.domain.ReadingStatus.READ
import com.mcosta.mybooks.domain.ReadingStatus.READING
import com.mcosta.mybooks.domain.ReadingStatus.WISHLIST
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals

/** The same cases as the website's upnext/ideas.test.ts. */
class ShelfIdeasTest {
    private val day = 86_400_000L
    private val zone = TimeZone.UTC
    private fun on(year: Int, month: Int, day: Int) = LocalDate(year, month, day).atStartOfDayIn(zone).toEpochMilliseconds()
    private val now = on(2026, 12, 29) + day / 2

    private var ids = 0L
    private fun book(title: String, series: String? = null, number: String? = null, authors: String = "", added: Long = now - day) =
        Book(id = ++ids, title = title, series = series, seriesNumber = number, authors = authors, dateAdded = added)
    private fun read(title: String, series: String? = null, number: String? = null, authors: String = "", rating: Int? = null, at: Long = now - 10 * day) =
        book(title, series, number, authors).copy(status = READ, dateRead = at, rating = rating)
    private fun said(vararg books: Book, chosen: List<Long> = emptyList()) =
        ideasFromShelves(books.toList(), chosen, now, zone).map { "${it.book.title}: ${it.reason}" }

    @Test
    fun theNextBookOfASeriesBeingRead() {
        assertEquals(listOf("Messiah: Next in dune"), said(read("Dune", "Dune", "1"), book("Messiah", "dune", "2"), book("Children", "Dune", "3")))
    }

    @Test
    fun theBookBeingReadNowCountsAsReached() {
        assertEquals(listOf("Two: Next in Saga"), said(book("One", "Saga", "1").copy(status = READING, dateStarted = now), book("Two", "Saga", "2")))
    }

    @Test
    fun aBookOfSeveralNumbersReachesItsLast() {
        assertEquals(listOf("Four: Next in Saga"), said(read("Box", "Saga", "1-3"), book("Four", "Saga", "4")))
        assertEquals(listOf("Half: Next in Saga"), said(read("Two", "Saga", "2"), book("Half", "Saga", "2.5"), book("Three", "Saga", "3")))
    }

    @Test
    fun aLaterBookOfASeriesIsNoIdeaBeforeTheOnesInBetween() {
        val old = now - 900 * day
        assertEquals(emptyList(), said(read("One", "Saga", "1", "Ana", rating = 5), book("Three", "Saga", "3", "Ana", old)))
        assertEquals(emptyList(), said(book("Second", "Other", "2", "Ana", old)))
    }

    @Test
    fun anUnreadBookByAnAuthorGivenFiveStars() {
        assertEquals(
            listOf("Persuasion: You gave Austen Jane 5 stars"),
            said(
                read("Emma", authors = "Jane Austen", rating = 5), read("Solaris", authors = "Stanisław Lem", rating = 4),
                book("Persuasion", authors = "Austen Jane, A Translator"), book("Eden", authors = "Stanisław Lem"),
            ),
        )
    }

    @Test
    fun theBookWaitingLongestWhenItIsThreeMonthsOrMore() {
        assertEquals(
            listOf("Os Maias: Waiting since March 2023", "Later: Waiting since January 2024"),
            said(book("Later", added = on(2024, 1, 5)), book("Os Maias", added = on(2023, 3, 14)), book("New", added = now - 89 * day)),
        )
    }

    @Test
    fun oneOfEachKindFirstAndThreeAtMost() {
        val series = arrayOf(
            read("A1", "A", "1", at = now - day), book("A2", "A", "2"), read("B1", "B", "1", at = now - 5 * day), book("B2", "B", "2"),
        )
        assertEquals(
            listOf("A2: Next in A", "Persuasion: You gave Jane Austen 5 stars", "Older: Waiting since June 2019"),
            said(
                *series, read("Emma", authors = "Jane Austen", rating = 5), book("Persuasion", authors = "Jane Austen"),
                book("Old", authors = "X", added = on(2020, 6, 1)), book("Older", authors = "Y", added = on(2019, 6, 1)),
            ),
        )
        // Without the other kinds, the series read last comes first.
        assertEquals(listOf("A2: Next in A", "B2: Next in B"), said(*series))
    }

    @Test
    fun oneBookOfEachAuthor() {
        val old = now - 400 * day
        assertEquals(1, said(read("Emma", authors = "Jane Austen", rating = 5), book("Persuasion", authors = "Jane Austen", added = old), book("Sanditon", authors = "Jane Austen", added = old)).size)
        // Books without an author aren't by the same one.
        assertEquals(2, said(book("P", added = old), book("Q", added = old)).size)
    }

    @Test
    fun notWhatIsChosenLentOrNotToRead() {
        val old = now - 400 * day
        val chosen = book("Chosen", added = old)
        assertEquals(
            emptyList(),
            said(
                chosen, book("Lent", added = old).copy(lentTo = "Ana"), book("Wish", added = old).copy(status = WISHLIST),
                book("Stopped", added = old).copy(status = DID_NOT_FINISH), chosen = listOf(chosen.id),
            ),
        )
    }
}
