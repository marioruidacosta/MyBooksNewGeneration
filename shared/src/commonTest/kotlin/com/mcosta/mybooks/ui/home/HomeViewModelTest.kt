package com.mcosta.mybooks.ui.home

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookReadings
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.FakeChallengeDao
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.UpNext
import com.mcosta.mybooks.data.backup.BackupSerializer
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.ui.activity.ActivityCard
import com.mcosta.mybooks.ui.activity.YearChallenge
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.library.MemoryPreferences
import com.mcosta.mybooks.ui.components.CoverRef
import com.mcosta.mybooks.data.FakeSyncQueueDao
import com.mcosta.mybooks.sync.SyncRecorder
import com.mcosta.mybooks.sync.SyncStatus
import com.mcosta.mybooks.sync.SyncingBookDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeViewModelTest : MainDispatcherTest() {
    private val utc = TimeZone.UTC
    private fun day(text: String) = LocalDate.parse(text).atStartOfDayIn(utc).toEpochMilliseconds()
    private val challenges = ChallengeRepository(FakeChallengeDao())
    private val dao = FakeBookDao()
    private val repo = BookRepository(SyncingBookDao(dao, SyncRecorder(FakeSyncQueueDao(), { 1 }, { false }, { it() })), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })

    private fun vm() = HomeViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc)

    @Test
    fun readingMostRecentlyStartedFirst() = runTest {
        repo.save(Book(title = "Old", status = ReadingStatus.READING, dateStarted = day("2026-01-01")))
        repo.save(Book(title = "Undated", status = ReadingStatus.READING))
        repo.save(Book(title = "New", status = ReadingStatus.READING, dateStarted = day("2026-10-30")))
        repo.save(Book(title = "Done", status = ReadingStatus.READ, dateRead = day("2026-10-01")))
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        // "Undated" got today's (real) start date when saved as Reading, so it's the newest.
        assertEquals(listOf("Undated", "New", "Old"), vm.state.value.reading.map { it.title })
    }

    @Test
    fun shelvesCountBooksAndFanTheNewestCovers() = runTest {
        for (i in 1..7) repo.save(Book(title = "T$i", status = ReadingStatus.TO_READ, coverUrl = "c$i".takeIf { i != 6 }))
        repo.save(Book(title = "Buy", status = ReadingStatus.WISHLIST))
        repo.save(Book(title = "R", status = ReadingStatus.READ, coverUrl = "r", dateRead = day("2026-02-02")))
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val shelves = vm.state.value.shelves
        assertEquals(listOf(ReadingStatus.TO_READ, ReadingStatus.WISHLIST, ReadingStatus.READ, null), shelves.map { it.status })
        assertEquals(listOf(7, 1, 1, 9), shelves.map { it.count })
        // The newest books, with or without a cover picture (those get a generated cover).
        assertEquals(SHELF_COVERS, shelves[0].covers.size)
        assertEquals(listOf(CoverRef(null, "Buy", "")), shelves[1].covers)
        assertEquals(CoverRef("r", "R", ""), shelves[2].covers.single())
    }

    /** Read twice this year: two of the challenge, one book on the shelves. */
    @Test
    fun theChallengeCountsEveryReadingAndTheShelvesEachBook() = runTest {
        val stored = MemoryPreferences()
        val dao = SyncingBookDao(FakeBookDao(), SyncRecorder(FakeSyncQueueDao(), { 1 }, { false }, { it() }))
        val repo = BookRepository(dao, object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        }, readings = BookReadings(stored, { stored.values.keys }, {}))
        val id = (repo.save(Book(title = "Emma", status = ReadingStatus.READ, dateRead = day("2026-10-01"))) as SaveResult.Saved).id
        repo.addReading(id, Reading(null, day("2026-02-01")))
        challenges.setGoal(2026, 10)
        val vm = HomeViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc)
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        val state = vm.state.value
        assertEquals(2, state.cards.filterIsInstance<ActivityCard.Year>().single().challenge.progress.read)
        assertEquals(1, state.shelves.single { it.status == ReadingStatus.READ }.count)
        assertEquals(1, state.shelves.single { it.status == null }.covers.size)
    }

    @Test
    fun didNotFinishIsAShelfOnlyWhileItHasBooks() = runTest {
        repo.save(Book(title = "Dune", status = ReadingStatus.DID_NOT_FINISH))
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(
            listOf(ReadingStatus.TO_READ, ReadingStatus.WISHLIST, ReadingStatus.READ, ReadingStatus.DID_NOT_FINISH, null),
            vm.state.value.shelves.map { it.status },
        )
    }

    @Test
    fun aLibraryWithNoBooksIsEmptyAndOneWithoutABookBeingReadIsNot() = runTest {
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(true, vm.state.value.empty)
        repo.save(Book(title = "Dune", status = ReadingStatus.TO_READ))
        assertEquals(false, vm.state.value.empty)
    }

    private fun upNextVm(): HomeViewModel {
        val upNext = UpNext(null, dao.observeToRead().map { all -> all.associate { it.uuid to it.id } })
        return HomeViewModel(repo, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc, upNext = upNext)
    }

    private suspend fun toRead(title: String, author: String = title) =
        (repo.save(Book(title = title, authors = author, status = ReadingStatus.TO_READ)) as SaveResult.Saved).id

    @Test
    fun upNextKeepsTheOrderChosenAndTheIdeasLeaveItsBooksOut() = runTest {
        repo.save(Book(title = "Persuasion", authors = "Jane Austen", status = ReadingStatus.READ, rating = 5, dateRead = day("2026-03-01")))
        val emma = toRead("Emma", "Jane Austen")
        val dune = toRead("Dune", "Frank Herbert")
        val vm = upNextVm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(listOf(emma to "You gave Jane Austen 5 stars"), vm.state.value.ideas.map { it.book.id to it.reason })
        assertTrue(vm.state.value.canChoose)
        vm.addToUpNext(dune)
        assertEquals(listOf(emma), vm.toChoose().map { it.id })
        vm.addToUpNext(emma)
        assertEquals(listOf(dune, emma), vm.state.value.upNext.map { it.id })
        assertTrue(vm.state.value.ideas.isEmpty())
        assertFalse(vm.state.value.canChoose)      // nothing left in To read
        vm.moveInUpNext(emma, -1)
        assertEquals(listOf(emma, dune), vm.state.value.upNext.map { it.id })
        vm.removeFromUpNext(dune)
        assertEquals(listOf(emma), vm.state.value.upNext.map { it.id })
        assertTrue(vm.state.value.canChoose)
    }

    @Test
    fun withFiveBooksChosenThereAreNoIdeas() = runTest {
        repo.save(Book(title = "Persuasion", authors = "Jane Austen", status = ReadingStatus.READ, rating = 5, dateRead = day("2026-03-01")))
        toRead("Emma", "Jane Austen")
        val vm = upNextVm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        for (n in 1..5) vm.addToUpNext(toRead("Book $n"))
        assertEquals(5, vm.state.value.upNext.size)
        assertTrue(vm.state.value.ideas.isEmpty())
        assertFalse(vm.state.value.canChoose)
    }

    @Test
    fun aBookStartedFromUpNextIsBeingReadAndUndoGivesItsPlaceBack() = runTest {
        val emma = toRead("Emma")
        val dune = toRead("Dune")
        val vm = upNextVm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        vm.addToUpNext(emma)
        vm.addToUpNext(dune)
        val before = vm.startReading(vm.state.value.upNext.first())
        assertEquals(listOf(dune), vm.state.value.upNext.map { it.id })
        assertEquals(listOf(emma), vm.state.value.reading.map { it.id })
        vm.undo(before)
        assertEquals(listOf(emma, dune), vm.state.value.upNext.map { it.id })
        assertNull(repo.getBook(emma)!!.dateStarted)
    }

    @Test
    fun withoutUpNextNothingOfItShows() = runTest {
        toRead("Emma")
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertFalse(vm.state.value.canChoose)
        assertTrue(vm.state.value.upNext.isEmpty())
    }

    @Test
    fun thisYearsChallenge() = runTest {
        repo.save(Book(title = "A", status = ReadingStatus.READ, dateRead = day("2026-03-01")))
        repo.save(Book(title = "B", status = ReadingStatus.READ, dateRead = day("2025-12-31")))
        // Restored without a read date (adding it as Read in the app would date it today): counts toward no year.
        repo.importJson(BackupSerializer.encode(listOf(Book(title = "C", status = ReadingStatus.READ)), 0))
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(listOf<ActivityCard>(ActivityCard.Invite(2026)), vm.state.value.cards)
        assertEquals(2026, vm.state.value.year)
        challenges.setGoal(2026, 30)
        assertEquals(
            ActivityCard.Year(YearChallenge(ChallengeProgress(2026, 30, 1), Pace.Behind(24))),
            vm.state.value.cards.first(),
        )
    }

    @Test
    fun quickUpdateToTheLastPageAsksIfFinished() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READING, pageCount = 688)) as SaveResult.Saved).id
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(true, vm.updateProgress(id, "300", byPages = true))
        assertEquals(43, repo.getBook(id)!!.progressPercent)
        assertNull(vm.finishPrompt.value)
        assertEquals(true, vm.updateProgress(id, "688", byPages = true))
        assertEquals("Dune", vm.finishPrompt.value?.title)
        vm.markFinished()
        assertNull(vm.finishPrompt.value)
        assertEquals(ReadingStatus.READ, repo.getBook(id)!!.status)
    }

    @Test
    fun quickUpdateByPercentAndNotYetFinished() = runTest {
        val id = (repo.save(Book(title = "Emma", status = ReadingStatus.READING)) as SaveResult.Saved).id
        val vm = vm()
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(false, vm.updateProgress(id, "half", byPages = false))
        assertEquals("Enter a percentage", vm.progressError.value)
        assertEquals(true, vm.updateProgress(id, "110", byPages = false))
        assertEquals(100, repo.getBook(id)!!.progressPercent)
        assertNull(vm.progressError.value)
        assertEquals("Emma", vm.finishPrompt.value?.title)
        vm.dismissFinish()
        assertNull(vm.finishPrompt.value)
        assertEquals(ReadingStatus.READING, repo.getBook(id)!!.status)
    }

    // ---- after a break ----

    private val dayMs = 24L * 60 * 60 * 1000
    private var clock = 1_000 * dayMs
    private val away = MutableStateFlow(true)
    private val cloud = MutableStateFlow<SyncStatus>(SyncStatus.Synced(0))
    private var settled = 0
    private val timed = BookRepository(
        SyncingBookDao(FakeBookDao(), SyncRecorder(FakeSyncQueueDao(), { clock }, { true }, { it() })),
        object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        },
        clock = { clock },
    )

    private fun afterABreak() = HomeViewModel(
        timed, challenges, today = { LocalDate.parse("2026-11-03") }, timeZone = utc,
        welcome = WelcomeBack(away, cloud, { clock }) { settled++; away.value = false },
    )

    private suspend fun ulysses(): Long {
        val id = (timed.save(Book(title = "Ulysses", status = ReadingStatus.READING, pageCount = 780)) as SaveResult.Saved).id
        timed.setProgressPages(id, 412)
        return id
    }

    @Test
    fun afterABreakItAsksAboutTheBookLastBeingRead() = runTest {
        ulysses()
        clock += 20 * dayMs
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        assertEquals("Ulysses", vm.asking.value?.book?.title)
        assertTrue(vm.asking.value!!.text.startsWith("Page 412 of 780, last updated on "))
        assertEquals(0, settled)
    }

    @Test
    fun withoutABreakItAsksNothing() = runTest {
        ulysses()
        clock += 20 * dayMs
        away.value = false
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        assertNull(vm.asking.value)
    }

    @Test
    fun aBookThatMovedOnElsewhereSettlesIt() = runTest {
        ulysses()
        clock += 3 * dayMs
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        assertNull(vm.asking.value)
        assertEquals(1, settled)
    }

    @Test
    fun itWaitsToHearWhatTheOtherDevicesDid() = runTest {
        ulysses()
        clock += 20 * dayMs
        cloud.value = SyncStatus.Off
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        assertNull(vm.asking.value)
        cloud.value = SyncStatus.Syncing
        assertNull(vm.asking.value)
        cloud.value = SyncStatus.Synced(1)
        assertEquals("Ulysses", vm.asking.value?.book?.title)
        // The next sync doesn't take it away again.
        cloud.value = SyncStatus.Syncing
        assertEquals("Ulysses", vm.asking.value?.book?.title)
    }

    @Test
    fun offlineItAsksWithWhatIsHereButSettlesNothing() = runTest {
        cloud.value = SyncStatus.Offline(0)
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        assertEquals(0, settled)
        ulysses()
        clock += 20 * dayMs
        val later = afterABreak()
        backgroundScope.launch(mainDispatcher) { later.asking.collect {} }
        assertEquals("Ulysses", later.asking.value?.book?.title)
    }

    @Test
    fun theThreeAnswersCloseIt() = runTest {
        val id = ulysses()
        clock += 20 * dayMs
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        assertFalse(vm.stillReading("", byPages = true))
        assertEquals("Ulysses", vm.asking.value?.book?.title)
        assertTrue(vm.stillReading("430", byPages = true))
        assertNull(vm.asking.value)
        assertEquals(430, timed.getBook(id)!!.currentPage)
        assertEquals(1, settled)
    }

    @Test
    fun noChangeClosesItAndLeavesTheBook() = runTest {
        val id = ulysses()
        clock += 20 * dayMs
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        vm.noChange()
        assertNull(vm.asking.value)
        assertEquals(412, timed.getBook(id)!!.currentPage)
    }

    @Test
    fun finishedOnTheDayTold() = runTest {
        val id = ulysses()
        clock += 20 * dayMs
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        vm.finished(clock - dayMs)
        assertNull(vm.asking.value)
        val book = timed.getBook(id)!!
        assertEquals(ReadingStatus.READ, book.status)
        assertEquals(clock - dayMs, book.dateRead)
        assertEquals(780, book.currentPage)
        assertEquals(100, book.progressPercent)
    }

    @Test
    fun finishedOnADayThatIsNotKnown() = runTest {
        val id = ulysses()
        clock += 20 * dayMs
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        vm.finished(null)
        val book = timed.getBook(id)!!
        assertEquals(ReadingStatus.READ, book.status)
        assertNull(book.dateRead)
    }

    @Test
    fun stoppedCanBeUndone() = runTest {
        val id = ulysses()
        clock += 20 * dayMs
        val vm = afterABreak()
        backgroundScope.launch(mainDispatcher) { vm.asking.collect {} }
        val before = vm.stopped()!!
        assertNull(vm.asking.value)
        assertEquals(ReadingStatus.DID_NOT_FINISH, timed.getBook(id)!!.status)
        vm.undo(before)
        assertEquals(before, timed.getBook(id))
    }
}
