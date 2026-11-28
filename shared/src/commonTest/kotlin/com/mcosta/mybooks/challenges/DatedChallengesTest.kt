package com.mcosta.mybooks.challenges

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.datedProblem
import com.mcosta.mybooks.domain.datesText
import com.mcosta.mybooks.domain.pace
import com.mcosta.mybooks.domain.parseDatedChallenge
import com.mcosta.mybooks.domain.readBetween
import com.mcosta.mybooks.domain.stored
import com.mcosta.mybooks.library.MemoryPreferences
import com.mcosta.mybooks.data.PinnedTags
import com.mcosta.mybooks.data.suggestions.HiddenSuggestions
import com.mcosta.mybooks.sync.LibraryPrefs
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatedChallengesTest {
    private val summer = DatedChallenge("c1", "Summer", 10, LocalDate.parse("2027-06-01"), LocalDate.parse("2027-08-31"))
    private val utc = TimeZone.UTC
    private fun read(day: String, status: ReadingStatus = ReadingStatus.READ) =
        Book(title = day, status = status, dateRead = LocalDate.parse(day).atStartOfDayIn(utc).toEpochMilliseconds() + 43_200_000)

    @Test
    fun isStoredAsTheWebStoresIt() {
        assertEquals("""{"name":"Summer","goal":10,"start":"2027-06-01","end":"2027-08-31"}""", summer.stored())
        assertEquals(summer, parseDatedChallenge("c1", summer.stored()))
        assertNull(parseDatedChallenge("c1", ""))
        assertNull(parseDatedChallenge("c1", """{"name":"x","goal":3,"start":"2027-09-01","end":"2027-08-01"}"""))
        assertNull(parseDatedChallenge("c1", """{"name":"x","goal":0,"start":"2027-06-01","end":"2027-08-01"}"""))
    }

    @Test
    fun countsTheBooksFinishedFromTheFirstToTheLastDay() {
        val books = listOf(read("2027-05-31"), read("2027-06-01"), read("2027-08-31"), read("2027-09-01"), read("2027-07-01", ReadingStatus.READING))
        assertEquals(listOf("2027-08-31", "2027-06-01"), books.readBetween(summer, utc).map { it.title })
    }

    @Test
    fun paceIsEvenFromStartToEnd() {
        val july16 = LocalDate.parse("2027-07-16")
        assertEquals(Pace.OnTrack, summer.pace(5, july16))
        assertEquals(Pace.Ahead(2), summer.pace(7, july16))
        assertEquals(Pace.Behind(2), summer.pace(3, july16))
        assertEquals(Pace.Upcoming, summer.pace(0, LocalDate.parse("2027-05-01")))
        assertEquals(Pace.Ended(6), summer.pace(4, LocalDate.parse("2027-09-01")))
        assertEquals(Pace.Complete, summer.pace(10, LocalDate.parse("2027-07-01")))
    }

    @Test
    fun saysWhatIsWrongWithWhatWasTyped() {
        assertEquals("Give the challenge a name", datedProblem("", "10", summer.start, summer.end))
        assertEquals("Enter a number of books from 1 to 999", datedProblem("Summer", "0", summer.start, summer.end))
        assertEquals("Choose the first and the last day", datedProblem("Summer", "10", null, summer.end))
        assertEquals("The last day comes after the first", datedProblem("Summer", "10", summer.end, summer.start))
        assertNull(datedProblem("Summer", "10", summer.start, summer.end))
    }

    @Test
    fun showsItsDates() {
        assertEquals("1 Jun – 31 Aug 2027", summer.datesText())
        assertEquals("1 Jun 2027 – 15 Jan 2028", summer.copy(end = LocalDate.parse("2028-01-15")).datesText())
    }

    @Test
    fun theStoreSavesRemovesAndSyncsEachChallengeAsAPreference() = runTest {
        val prefs = MemoryPreferences()
        val changed = mutableListOf<String>()
        val store = DatedChallenges(prefs, { prefs.values.keys }, { changed += it })
        store.save(summer)
        assertEquals(summer.stored(), prefs.values["challenge.c1"])
        assertEquals(listOf(summer), store.challenges.value)
        assertEquals(listOf("challenge.c1"), changed)

        // As synced: the library's preferences read and write it through the store.
        val synced = LibraryPrefs(PinnedTags(prefs, {}, backgroundScope), HiddenSuggestions(prefs, {}, backgroundScope), challenges = store)
        assertTrue("challenge.c1" in synced.keys)
        assertEquals(summer.stored(), synced.get("challenge.c1"))
        synced.set("challenge.c2", summer.copy(id = "c2", name = "Autumn").stored())
        assertEquals(listOf("Autumn", "Summer"), store.challenges.value.map { it.name }.sorted())

        store.remove("c1")
        assertNull(store.value("challenge.c1"))
        assertEquals(listOf("Autumn"), store.challenges.value.map { it.name })
        synced.set("challenge.c2", null)
        assertTrue(store.challenges.value.isEmpty())
    }
}
