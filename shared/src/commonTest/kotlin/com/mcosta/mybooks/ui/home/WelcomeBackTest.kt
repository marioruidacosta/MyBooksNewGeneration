package com.mcosta.mybooks.ui.home

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The same rules as the website's (askAbout.test.ts). */
class WelcomeBackTest {
    private val day = 24L * 60 * 60 * 1000
    private val zone = TimeZone.UTC
    private fun at(text: String) = LocalDate.parse(text).atStartOfDayIn(zone).toEpochMilliseconds()
    private val now = at("2026-12-27")
    private fun book(id: Long, status: ReadingStatus = ReadingStatus.READING) = Book(id = id, title = "Book $id", status = status)
    private val times = mapOf(1L to now - 30 * day, 2L to now - 20 * day, 3L to now - 3 * day)

    @Test
    fun theBookLastBeingRead() = assertEquals(2, bookToAskAbout(listOf(book(1), book(2)), times, now)?.id)

    @Test
    fun onlyBooksBeingRead() {
        assertEquals(1, bookToAskAbout(listOf(book(1), book(2, ReadingStatus.READ)), times, now)?.id)
        assertNull(bookToAskAbout(listOf(book(2, ReadingStatus.TO_READ)), times, now))
    }

    @Test
    fun nothingWhenAnyOfThemMovedOnElsewhere() = assertNull(bookToAskAbout(listOf(book(1), book(3)), times, now))

    @Test
    fun aBookUpdatedExactlyFourteenDaysAgoCounts() {
        assertEquals(9, bookToAskAbout(listOf(book(9)), mapOf(9L to now - 14 * day), now)?.id)
        assertNull(bookToAskAbout(listOf(book(9)), mapOf(9L to now - 14 * day + 1), now))
    }

    private fun words(book: Book, updated: String = "2026-12-02") = whereItStopped(book, at(updated), now, zone)

    @Test
    fun whereItStoppedSaysThePageAndTheDay() {
        assertEquals("Page 412 of 780, last updated on 2 December.", words(book(1).copy(currentPage = 412, pageCount = 780, progressPercent = 52)))
        assertEquals("Page 412, last updated on 2 December.", words(book(1).copy(currentPage = 412)))
        assertEquals("40%, last updated on 2 December.", words(book(1).copy(progressPercent = 40, pageCount = 300)))
        assertEquals("Page 5, last updated on 2 December 2025.", words(book(1).copy(currentPage = 5), "2025-12-02"))
    }

    @Test
    fun withoutProgressItSaysWhenItWasBegun() {
        assertEquals("No progress yet, started on 2 December.", words(book(1).copy(dateStarted = at("2026-12-02"))))
        assertEquals("No progress yet.", words(book(1)))
    }
}
