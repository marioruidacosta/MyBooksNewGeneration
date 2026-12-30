package com.mcosta.mybooks.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadingsTest {
    private val utc = TimeZone.UTC
    private fun day(text: String) = LocalDate.parse(text).atStartOfDayIn(utc).toEpochMilliseconds()
    private val first = Reading(null, day("2024-03-12"))
    private val second = Reading(day("2026-12-05"), day("2026-12-27"))

    @Test
    fun areStoredAsTheWebStoresThem() {
        assertEquals("""[{"started":5,"finished":9},{"started":null,"finished":3}]""", listOf(Reading(5, 9), Reading(null, 3)).stored())
        assertEquals(listOf(Reading(5, 9), Reading(null, 3)), parseReadings("""[{"started":5,"finished":9},{"started":null,"finished":3}]"""))
        assertEquals("", emptyList<Reading>().stored())
        assertEquals(emptyList(), parseReadings(""))
        assertEquals(emptyList(), parseReadings(null))
        assertEquals(emptyList(), parseReadings("nonsense"))
        // A field left out, or one added by a later version.
        assertEquals(listOf(Reading(null, 3)), parseReadings("""[{"finished":3,"format":"audio"}]"""))
    }

    @Test
    fun theLatestComesFirstAndTheOnesWithoutADateLast() {
        val undated = Reading(null, null)
        val startedOnly = Reading(7, null)
        assertEquals(listOf(second, first, startedOnly, undated), listOf(undated, first, startedOnly, second).latestFirst())
    }

    @Test
    fun saysHowOftenAndWhen() {
        assertEquals("Read once", readTimes(1))
        assertEquals("Read twice", readTimes(2))
        assertEquals("Read 3 times", readTimes(3))
        assertEquals("Reading for the 2nd time", readingForThe(2))
        assertEquals("Reading for the 3rd time", readingForThe(3))
        assertEquals("Reading for the 4th time", readingForThe(4))
        assertEquals("Reading for the 11th time", readingForThe(11))
        assertEquals("Reading for the 22nd time", readingForThe(22))
        assertEquals("March 2024, December 2026", listOf(second, first).monthsRead(utc))
        // Twice in one month is that month once; a reading without a date says nothing.
        assertEquals("December 2026", listOf(second, Reading(null, day("2026-12-01")), Reading(null, null)).monthsRead(utc))
        assertNull(listOf(Reading(null, null)).monthsRead(utc))
    }

    @Test
    fun countsTheDaysFromTheFirstToTheLast() {
        assertEquals(22, second.days(utc))
        assertEquals(1, Reading(day("2026-12-05"), day("2026-12-05")).days(utc))
        assertNull(first.days(utc))
    }

    @Test
    fun aReadingCantEndBeforeItStarts() {
        assertEquals("It can't be finished before it was started", readingProblem(day("2026-12-05"), day("2026-12-04"), utc))
        assertNull(readingProblem(day("2026-12-05") + 50_000, day("2026-12-05"), utc))
        assertNull(readingProblem(null, day("2026-12-05"), utc))
        assertNull(readingProblem(day("2026-12-05"), null, utc))
    }

    @Test
    fun eachDatedReadingCountsInItsOwnYear() {
        val dune = Book(id = 1, title = "Dune", status = ReadingStatus.READ, dateRead = day("2026-12-27"), dateStarted = day("2026-12-05"), rating = 5, pageCount = 600)
        val again = Book(id = 2, title = "Emma", status = ReadingStatus.READING, currentPage = 52)
        val all = listOf(dune, again, Book(id = 3, title = "Caim"))
            .withReadings(mapOf(1L to listOf(first, Reading(null, null)), 2L to listOf(Reading(null, day("2024-05-01")))))
        assertEquals(listOf("Dune"), all.readIn(2026, utc).map { it.title })
        assertEquals(listOf("Emma", "Dune"), all.readIn(2024, utc).map { it.title })
        assertEquals(1, all.count { it.status == ReadingStatus.READING })
        // The reading without a date is no "read without a date" of its own.
        assertEquals(0, all.readWithoutDate().size)
    }

    /** Read twice in a year: two of the year's books, but one score, one favourite, one longest. */
    @Test
    fun aBookReadTwiceInAYearHasOneScore() {
        val dune = Book(id = 1, title = "Dune", authors = "Frank Herbert", status = ReadingStatus.READ, dateRead = day("2026-12-27"), rating = 5, pageCount = 600)
        val emma = Book(id = 2, title = "Emma", authors = "Jane Austen", status = ReadingStatus.READ, dateRead = day("2026-06-01"), rating = 2, pageCount = 400)
        val all = listOf(dune, emma).withReadings(mapOf(1L to listOf(Reading(null, day("2026-01-10")))))
        val review = yearReview(all, 2026, utc)
        assertEquals(3, review.stats.books)
        assertEquals(1600, review.stats.pages)
        assertEquals(3.5, review.stats.averageScore)
        assertEquals(2, review.stats.rated)
        assertEquals(listOf("Dune"), review.favourites.map { it.title })
        assertEquals("Dune", review.longest?.title)
        assertEquals("Emma", review.shortest?.title)
        // Alone in its year, a book read twice is the longest and there is no shortest.
        val alone = yearReview(listOf(dune).withReadings(mapOf(1L to listOf(Reading(null, day("2026-01-10"))))), 2026, utc)
        assertNull(alone.shortest)
    }
}
