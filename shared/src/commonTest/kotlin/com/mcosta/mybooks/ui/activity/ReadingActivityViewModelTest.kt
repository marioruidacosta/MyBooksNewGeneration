package com.mcosta.mybooks.ui.activity

import com.mcosta.mybooks.library.MemoryPreferences
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.challenges.DatedChallenges
import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.FakeChallengeDao
import com.mcosta.mybooks.data.backup.BackupSerializer
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Challenge
import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadingActivityViewModelTest : MainDispatcherTest() {
    private val utc = TimeZone.UTC
    private fun day(text: String) = LocalDate.parse(text).atStartOfDayIn(utc).toEpochMilliseconds()
    private val challenges = ChallengeRepository(FakeChallengeDao())
    private val repo = BookRepository(FakeBookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })

    /** Restored from a backup: adding a book as Read in the app would date it today. */
    private suspend fun read(title: String, date: String?) =
        repo.importJson(BackupSerializer.encode(listOf(Book(title = title, status = ReadingStatus.READ, dateRead = date?.let(::day))), 0))

    private fun vm() = ReadingActivityViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc)

    @Test
    fun currentYearPastYearsAndBooksWithoutDate() = runTest {
        read("Oct", "2026-10-24")
        read("Jan", "2026-01-10")
        read("Old", "2025-06-01")
        read("No date", null)
        challenges.setGoal(2026, 30)
        challenges.setGoal(2025, 1)
        challenges.setGoal(2027, 40)
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val s = vm.state.value
        assertEquals(YearChallenge(ChallengeProgress(2026, 30, 2), Pace.Behind(23)), s.current)
        assertEquals(listOf("Oct", "Jan"), s.readThisYear.map { it.title })
        assertEquals(listOf(YearChallenge(ChallengeProgress(2027, 40, 0), Pace.Upcoming)), s.others)
        assertEquals(listOf(ArchivedChallenge.Year(YearChallenge(ChallengeProgress(2025, 1, 1), Pace.Complete))), s.archived)
        assertEquals(1, s.withoutDate)
    }

    @Test
    fun aRemovedChallengeComesBackWithUndo() = runTest {
        val values = mutableMapOf<String, String>()
        val prefs = object : Preferences {
            override fun get(key: String) = values[key]
            override fun set(key: String, value: String) { values[key] = value }
        }
        val dates = DatedChallenges(prefs, { values.keys }, {})
        val winter = DatedChallenge("c1", "Winter", 5, LocalDate.parse("2026-12-01"), LocalDate.parse("2027-02-28"))
        dates.save(winter)
        challenges.setGoal(2025, 10)
        val vm = ReadingActivityViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc, dated = dates)
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        vm.removeGoal(2025)
        vm.removeDated("c1")
        assertEquals(emptyList(), challenges.all())
        assertEquals(emptyList(), vm.state.value.dated)
        vm.restoreGoal(2025, 10)
        vm.restoreDated(winter)
        assertEquals(listOf(Challenge(2025, 10)), challenges.all())
        assertEquals(listOf(winter), vm.state.value.dated.map { it.challenge })
    }

    @Test
    fun setEditAndRemoveGoals() = runTest {
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertNull(vm.state.value.current)
        assertNull(vm.setGoal("2026", "30"))
        assertEquals(30, vm.state.value.current?.progress?.goal)
        assertNull(vm.setGoal(" 2026 ", "35 "))                       // editing replaces the goal
        assertEquals(listOf(Challenge(2026, 35)), challenges.all())
        vm.removeGoal(2026)
        assertNull(vm.state.value.current)
    }

    @Test
    fun invalidGoalsExplainWhy() = runTest {
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals("Enter a number of books from 1 to 999", vm.setGoal("2026", "0"))
        assertEquals("Enter a number of books from 1 to 999", vm.setGoal("2026", "lots"))
        assertEquals("Enter a year up to 2027", vm.setGoal("2028", "10"))
        assertEquals("Enter a year up to 2027", vm.setGoal("abc", "10"))
        assertNull(vm.setGoal("2027", "10"))
        assertEquals(listOf(Challenge(2027, 10)), challenges.all())
    }

    @Test
    fun yearListsAndBooksWithoutDate() = runTest {
        read("Oct", "2026-10-24")
        read("Old", "2025-06-01")
        read("No date", null)
        val year = ReadYearViewModel(repo, 2025, utc)
        val undated = ReadYearViewModel(repo, null, utc)
        backgroundScope.launch(mainDispatcher) { year.books.collect {} }
        backgroundScope.launch(mainDispatcher) { undated.books.collect {} }
        assertEquals(listOf("Old"), year.books.value?.map { it.title })
        assertEquals(listOf("No date"), undated.books.value?.map { it.title })
    }

    @Test
    fun texts() {
        assertEquals("2 books ahead of schedule", Pace.Ahead(2).text())
        assertEquals("1 book behind schedule", Pace.Behind(1).text())
        assertEquals("On track", Pace.OnTrack.text())
        assertEquals("Ended 3 books short", Pace.Ended(3).text())
        assertEquals("Challenge complete!", Pace.Complete.text())
        assertEquals("Starts on 1 January", Pace.Upcoming.text())
        assertEquals("18 of 30 books", ChallengeProgress(2026, 30, 18).countText())
    }

    @Test
    fun statisticsForThisYearOrAChosenOne() = runTest {
        read("Oct", "2026-10-24")
        read("Old", "2025-06-01")
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(listOf(2026, 2025), vm.state.value.statsYears)
        assertEquals(2026, vm.state.value.stats?.year)
        assertEquals(1, vm.state.value.stats?.books)
        assertEquals(1, vm.state.value.stats?.previousYearBooks)
        vm.showStats(2025)
        assertEquals(2025, vm.state.value.stats?.year)
        assertEquals(1, vm.state.value.stats?.perMonth?.get(5))
    }

    @Test
    fun challengesWithDatesCountTheirBooksAndCanBeSavedAndRemoved() = runTest {
        read("Oct", "2026-10-20")
        read("Sep", "2026-09-30")
        val prefs = MemoryPreferences()
        val dated = DatedChallenges(prefs, { prefs.values.keys }, {})
        val vm = ReadingActivityViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc, dated = dated)
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val from = LocalDate.parse("2026-10-01")
        val to = LocalDate.parse("2026-11-30")
        assertEquals("Give the challenge a name", vm.saveDated(null, " ", "4", from, to))
        assertEquals("Choose the first and the last day", vm.saveDated(null, "Autumn", "4", from, null))
        assertNull(vm.saveDated(null, " Autumn ", "4", from, to))
        val autumn = vm.state.value.dated.single()
        // 3 November is day 34 of 61: 2 books by now, 1 read.
        assertEquals(DatedProgress(DatedChallenge(autumn.challenge.id, "Autumn", 4, from, to), 1, Pace.Behind(1)), autumn)

        assertNull(vm.saveDated(autumn.challenge.id, "Autumn", "5", from, to))
        assertEquals(5, vm.state.value.dated.single().challenge.goal)
        vm.removeDated(autumn.challenge.id)
        assertEquals(emptyList(), vm.state.value.dated)
    }

    @Test
    fun aYearsChallengeOpensOnThatYear() = runTest {
        read("Oct", "2026-10-24")
        read("Old", "2025-06-01")
        challenges.setGoal(2026, 30)
        challenges.setGoal(2025, 1)
        val vm = ReadingActivityViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc, focus = ActivityFocus.Year(2025))
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val s = vm.state.value
        assertEquals(2025, s.year)
        assertEquals(YearChallenge(ChallengeProgress(2025, 1, 1), Pace.Complete), s.current)
        assertEquals(listOf("Old"), s.readThisYear.map { it.title })
        // The other challenges, this year's among them.
        assertEquals(listOf(2026), s.others.map { it.progress.year })
        assertEquals(2025, s.stats?.year)
        // Goals are still checked against today's year.
        assertEquals("Enter a year up to 2027", vm.setGoal("2028", "5"))
    }

    @Test
    fun aDatedChallengeOpensOnItsBooks() = runTest {
        read("Oct", "2026-10-20")
        read("Sep", "2026-09-30")
        val prefs = MemoryPreferences()
        val dated = DatedChallenges(prefs, { prefs.values.keys }, {})
        val autumn = DatedChallenge("a", "Autumn", 4, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-30"))
        val summer = DatedChallenge("s", "Summer", 2, LocalDate.parse("2026-06-01"), LocalDate.parse("2026-09-30"))
        dated.save(autumn)
        dated.save(summer)
        challenges.setGoal(2026, 10)
        challenges.setGoal(2027, 30)
        val vm = ReadingActivityViewModel(
            repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc, dated = dated, focus = ActivityFocus.Dated("a"),
        )
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val s = vm.state.value
        assertEquals(DatedProgress(autumn, 1, Pace.Behind(1)), s.focusedDated)
        assertEquals(listOf("Oct"), s.readInChallenge.map { it.title })
        // Summer ended on 30 September: archived.
        assertEquals(emptyList(), s.dated)
        assertEquals(listOf("Summer"), s.archived.map { (it as ArchivedChallenge.Dated).progress.challenge.name })
        // Every year's challenge is another one here, this year's too; and no year statistics.
        assertEquals(setOf(2026, 2027), s.others.map { it.progress.year }.toSet())
        assertNull(s.stats)
        // Gone (removed on another device): the reading activity as usual.
        dated.remove("a")
        assertNull(vm.state.value.focusedDated)
        assertEquals(2026, vm.state.value.year)
    }

    private fun names(archived: List<ArchivedChallenge>) = archived.map {
        when (it) {
            is ArchivedChallenge.Year -> it.challenge.progress.year.toString()
            is ArchivedChallenge.Dated -> it.progress.challenge.name
        }
    }

    @Test
    fun archivedHoldsPastYearsAndFinishedChallengesNewestFirst() = runTest {
        val prefs = MemoryPreferences()
        val dated = DatedChallenges(prefs, { prefs.values.keys }, {})
        suspend fun save(name: String, start: String, end: String) = dated.save(DatedChallenge(name, name, 3, LocalDate.parse(start), LocalDate.parse(end)))
        save("E", "2026-01-01", "2026-06-30")
        save("F", "2025-10-01", "2025-12-31")
        save("L", "2026-10-01", "2026-11-03")
        for (y in listOf(2024, 2025, 2026, 2027)) challenges.setGoal(y, 10)
        val vm = ReadingActivityViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc, dated = dated)
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val s = vm.state.value
        assertEquals(listOf(2027), s.others.map { it.progress.year })
        assertEquals(listOf("L"), s.dated.map { it.challenge.name })
        // F ends on 31 December 2025, like the 2025 challenge: the one with dates comes first.
        assertEquals(listOf("E", "F", "2025", "2024"), names(s.archived))
    }

    @Test
    fun openingAnArchivedYearShowsItOnTopAndThisYearInTheList() = runTest {
        for (y in listOf(2025, 2026)) challenges.setGoal(y, 10)
        val vm = ReadingActivityViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc, focus = ActivityFocus.Year(2025))
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val s = vm.state.value
        assertEquals(2025, s.current?.progress?.year)
        assertEquals(listOf(2026), s.others.map { it.progress.year })
        assertEquals(emptyList(), s.archived)
    }
}
