package com.mcosta.mybooks.data

import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.library.MemoryPreferences
import com.mcosta.mybooks.sync.SyncRecorder
import com.mcosta.mybooks.sync.SyncingBookDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every reading of a book is kept: what each change does to the book's own dates and to its earlier readings. */
class KeptReadingsTest {
    private val day = 86_400_000L
    private var now = 100 * day
    private val dao = FakeBookDao()
    private val prefs = MemoryPreferences()
    private val store = BookReadings(prefs, { prefs.values.keys }, {})
    private val events = ReadingEvents()
    private val repo = BookRepository(
        // As the app wires it: a book keeps the id it syncs under, which its readings are kept by.
        SyncingBookDao(dao, SyncRecorder(FakeSyncQueueDao(), { now }, { false }, { it() })),
        object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        },
        clock = { now }, events = events, readings = store,
    )

    private suspend fun add(book: Book) = (repo.save(book) as SaveResult.Saved).id
    private suspend fun read(started: Long? = 5 * day, finished: Long? = 20 * day) =
        add(Book(title = "Dune", status = ReadingStatus.READ, pageCount = 300, currentPage = 300, progressPercent = 100, dateStarted = started, dateRead = finished))
    private suspend fun get(id: Long) = repo.getBook(id)!!
    private suspend fun earlier(id: Long) = repo.observeReadings(id).first()
    private suspend fun own(id: Long) = get(id).let { Triple(it.status, it.dateStarted, it.dateRead) }

    @Test
    fun readingAgainKeepsTheReadingBefore() = runTest {
        val id = read()
        assertEquals(emptyList(), earlier(id))
        repo.setStatus(id, ReadingStatus.READING)
        assertEquals(Triple(ReadingStatus.READING, 100 * day, null), own(id))
        assertEquals(listOf(Reading(5 * day, 20 * day)), earlier(id))
        now = 130 * day
        repo.setStatus(id, ReadingStatus.READ)
        repo.setStatus(id, ReadingStatus.READING)
        assertEquals(listOf(Reading(100 * day, 130 * day), Reading(5 * day, 20 * day)), earlier(id))
    }

    @Test
    fun everyWayOutOfReadKeepsIt() = runTest {
        for (status in ReadingStatus.entries - ReadingStatus.READ) {
            val id = add(Book(title = "To $status", status = ReadingStatus.READ, dateRead = 20 * day))
            repo.setStatus(id, status)
            assertEquals(listOf(Reading(null, 20 * day)), earlier(id), "$status")
        }
        val form = read()
        val base = get(form)
        repo.save(base.copy(status = ReadingStatus.TO_READ), base = base)
        assertEquals(listOf(Reading(5 * day, 20 * day)), earlier(form))
        // Read on a day that isn't known: read all the same.
        val undated = (repo.save(Book(title = "Emma", status = ReadingStatus.READ), readUndated = true) as SaveResult.Saved).id
        repo.setStatus(undated, ReadingStatus.READING)
        assertEquals(listOf(Reading(null, null)), earlier(undated))
        // Any other change keeps nothing.
        repo.setRating(form, 4)
        repo.setStatus(form, ReadingStatus.WISHLIST)
        assertEquals(1, earlier(form).size)
    }

    @Test
    fun undoTakesTheKeptReadingBack() = runTest {
        val id = read()
        val before = get(id)
        repo.setStatus(id, ReadingStatus.TO_READ)
        repo.putBack(before)
        assertEquals(before, get(id))
        assertEquals(emptyList(), earlier(id))
        // Undoing "Read" keeps no reading that never was.
        val reading = add(Book(title = "Emma", status = ReadingStatus.READING, dateStarted = 90 * day))
        val was = get(reading)
        repo.setStatus(reading, ReadingStatus.READ)
        repo.putBack(was)
        assertEquals(was, get(reading))
        assertEquals(emptyList(), earlier(reading))
    }

    /** Undo puts a Read book without a date back without one (it got today's), and celebrates nothing. */
    @Test
    fun undoInventsNoDate() = runTest {
        val heard = mutableListOf<Long>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.finished.toList(heard) }
        val id = (repo.save(Book(title = "Emma", status = ReadingStatus.READ), readUndated = true) as SaveResult.Saved).id
        val before = get(id)
        repo.setStatus(id, ReadingStatus.READING)
        repo.putBack(before)
        assertEquals(before, get(id))
        assertEquals(emptyList(), heard)
    }

    @Test
    fun undoKeepsTheScoreAndTheNotesGivenMeanwhile() = runTest {
        val id = read()
        val before = get(id)
        repo.setStatus(id, ReadingStatus.READING)
        repo.setRating(id, 5)
        repo.setNotes(id, "Again!")
        repo.putBack(before)
        assertEquals(before.copy(rating = 5, notes = "Again!"), get(id))
    }

    @Test
    fun stopPutsTheBookBackInRead() = runTest {
        val heard = mutableListOf<Long>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.finished.toList(heard) }
        val id = read()
        repo.addReading(id, Reading(null, 10 * day))
        repo.setStatus(id, ReadingStatus.READING)
        repo.setProgressPages(id, 52)
        repo.stopReadingAgain(id)
        assertEquals(Triple(ReadingStatus.READ, 5 * day, 20 * day), own(id))
        assertEquals(listOf(300, 100), get(id).let { listOf(it.currentPage, it.progressPercent) })
        assertEquals(listOf(Reading(null, 10 * day)), earlier(id))
        assertEquals(emptyList(), heard)
        // Nothing to go back to: nothing happens.
        val first = add(Book(title = "Emma", status = ReadingStatus.READING))
        repo.stopReadingAgain(first)
        assertEquals(ReadingStatus.READING, get(first).status)
    }

    @Test
    fun theBookHoldsItsLatestReadingWhateverIsAddedOrChanged() = runTest {
        val id = read()
        repo.addReading(id, Reading(null, 10 * day))
        assertEquals(Triple(ReadingStatus.READ, 5 * day, 20 * day), own(id))
        assertEquals(listOf(Reading(null, 10 * day)), earlier(id))
        // Later than the book's own: they change places.
        repo.addReading(id, Reading(28 * day, 30 * day))
        assertEquals(Triple(ReadingStatus.READ, 28 * day, 30 * day), own(id))
        assertEquals(listOf(Reading(5 * day, 20 * day), Reading(null, 10 * day)), earlier(id))
        repo.changeReading(id, Reading(28 * day, 30 * day), Reading(null, 15 * day))
        assertEquals(Triple(ReadingStatus.READ, 5 * day, 20 * day), own(id))
        assertEquals(listOf(Reading(null, 15 * day), Reading(null, 10 * day)), earlier(id))
        // Deleted: the one before takes its place.
        repo.changeReading(id, Reading(5 * day, 20 * day), null)
        assertEquals(Triple(ReadingStatus.READ, null, 15 * day), own(id))
        repo.changeReading(id, Reading(null, 10 * day), null)
        assertEquals(emptyList(), earlier(id))
        // The only one stays: the book is Read.
        repo.changeReading(id, Reading(null, 15 * day), null)
        assertEquals(Triple(ReadingStatus.READ, null, 15 * day), own(id))
    }

    @Test
    fun aBookBeingReadKeepsItsOwnStart() = runTest {
        val id = add(Book(title = "Emma", status = ReadingStatus.READING, dateStarted = 90 * day, currentPage = 52))
        repo.addReading(id, Reading(null, 10 * day))
        assertEquals(Triple(ReadingStatus.READING, 90 * day, null), own(id))
        assertEquals(52, get(id).currentPage)
        repo.changeReading(id, Reading(null, 10 * day), null)
        assertEquals(emptyList(), earlier(id))
    }

    @Test
    fun everyReadingCountsForTheNumbers() = runTest {
        val id = read()
        repo.addReading(id, Reading(null, 10 * day))
        add(Book(title = "Emma"))
        assertEquals(listOf(20 * day, 10 * day, null), repo.observeEveryReading().first().map { it.dateRead })
        assertEquals(2, repo.observeBooks(null, "").first().size)
    }

    @Test
    fun theyGoWithTheBook() = runTest {
        val id = read()
        repo.addReading(id, Reading(null, 10 * day))
        repo.delete(id)
        assertTrue(store.all.value.isEmpty())
    }

    @Test
    fun aBackupCarriesThem() = runTest {
        val id = read()
        repo.addReading(id, Reading(null, 10 * day))
        val backup = repo.exportJson()
        repo.delete(id)
        repo.importJson(backup)
        val restored = repo.allBooks().single().id
        assertEquals(Triple(ReadingStatus.READ, 5 * day, 20 * day), own(restored))
        assertEquals(listOf(Reading(null, 10 * day)), earlier(restored))
        // Over a book read since: as the backup has it, as everything else in it.
        now = 130 * day
        repo.setStatus(restored, ReadingStatus.READING)
        repo.importJson(backup)
        assertEquals(Triple(ReadingStatus.READ, 5 * day, 20 * day), own(restored))
        assertEquals(listOf(Reading(null, 10 * day)), earlier(restored))
    }

    /** A backup from before readings were kept says nothing about them: the ones here stay. */
    @Test
    fun anOlderBackupLeavesThemAlone() = runTest {
        val id = read()
        repo.addReading(id, Reading(null, 10 * day))
        repo.importJson("""{"version":1,"books":[{"title":"Dune","status":"READ","dateStarted":${5 * day},"dateRead":${20 * day}}]}""")
        assertEquals(listOf(Reading(null, 10 * day)), earlier(id))
        repo.importJson("""{"version":1,"books":[{"title":"Dune","status":"TO_READ"}]}""")
        assertEquals(listOf(Reading(5 * day, 20 * day), Reading(null, 10 * day)), earlier(id))
        // Back to a reading that is among them: it isn't there twice.
        repo.importJson("""{"version":1,"books":[{"title":"Dune","status":"READ","dateStarted":${5 * day},"dateRead":${20 * day}}]}""")
        assertEquals(listOf(Reading(null, 10 * day)), earlier(id))
    }

    /** Goodreads knows one date per book, often an older one: it must not end or replace a later reading. */
    @Test
    fun goodreadsOlderDateLeavesALaterReadingAlone() = runTest {
        val csv = "Title,Author,Date Read,Date Added,Exclusive Shelf\nDune,Frank Herbert,1970/01/21,1970/01/01,read\n"
        val id = add(Book(title = "Dune", authors = "Frank Herbert", status = ReadingStatus.READ, dateRead = 20 * day + day / 2))
        repo.setStatus(id, ReadingStatus.READING)
        repo.importGoodreads(csv)
        assertEquals(ReadingStatus.READING, get(id).status)
        repo.setStatus(id, ReadingStatus.READ)
        repo.importGoodreads(csv)
        assertEquals(Triple(ReadingStatus.READ, 100 * day, 100 * day), own(id))
        assertEquals(1, earlier(id).size)
        // Taken off Goodreads' Read shelf: the reading is kept.
        repo.importGoodreads(csv.replace(",read\n", ",to-read\n").replace("1970/01/21", ""))
        assertEquals(ReadingStatus.TO_READ, get(id).status)
        assertEquals(2, earlier(id).size)
        // A book put back on the list stays there: the file only knows a reading that is kept already.
        repo.importGoodreads(csv)
        assertEquals(ReadingStatus.TO_READ, get(id).status)
        assertEquals(2, earlier(id).size)
    }
}
