package com.mcosta.mybooks.data

import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class BookRepositoryTest {
    private val dao = FakeBookDao()
    private var now = 1000L
    private val lookup = object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    }
    private val repo = BookRepository(dao, lookup, clock = { now })

    private suspend fun saveOk(book: Book): Long = (repo.save(book) as SaveResult.Saved).id
    private suspend fun get(id: Long) = repo.observeBook(id).first()!!

    @Test
    fun saveSetsDateAdded() = runTest {
        val id = saveOk(Book(title = "Dune"))
        assertEquals(1000L, get(id).dateAdded)
    }

    @Test
    fun updateKeepsDateAdded() = runTest {
        val id = saveOk(Book(title = "Dune"))
        now = 5000L
        saveOk(get(id).copy(title = "Dune Messiah"))
        assertEquals(1000L, get(id).dateAdded)
        assertEquals("Dune Messiah", get(id).title)
    }

    /** "Han, Kang" in the National Library becomes "Kang Han"; the library already knows her as "Han Kang". */
    @Test
    fun aNewBookTakesTheLibrarysSpellingOfItsAuthors() = runTest {
        saveOk(Book(title = "Lições de Grego", authors = "Han Kang"))
        val id = saveOk(Book(title = "Tinta e sangue", authors = "Kang Han, Luísa Benvinda Álvares"))
        assertEquals("Han Kang, Luísa Benvinda Álvares", get(id).authors)
    }

    /** The National Library lists "Dostoievski" alone; the library's only writer with that surname is Fyodor Dostoevsky. */
    @Test
    fun aLoneSurnameTakesTheLibrarysName() = runTest {
        saveOk(Book(title = "O Jogador", authors = "Fyodor Dostoevsky, Nina Guerra"))
        val id = saveOk(Book(title = "Noites brancas", authors = "Dostoievski, Larissa Shotropa"))
        assertEquals("Fyodor Dostoevsky, Larissa Shotropa", get(id).authors)
    }

    @Test
    fun editingABookKeepsTheAuthorsAsTyped() = runTest {
        saveOk(Book(title = "Lições de Grego", authors = "Han Kang"))
        val id = saveOk(Book(title = "Tinta e sangue", authors = "Someone"))
        saveOk(get(id).copy(authors = "Kang Han"))
        assertEquals("Kang Han", get(id).authors)
    }

    @Test
    fun didNotFinishKeepsTheStartAndThePageReached() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING, pageCount = 300))
        repo.setProgressPages(id, 120)
        val started = get(id).dateStarted
        repo.setStatus(id, ReadingStatus.DID_NOT_FINISH)
        val stopped = get(id)
        assertEquals(listOf<Any?>(started, 120, 40, null), listOf(stopped.dateStarted, stopped.currentPage, stopped.progressPercent, stopped.dateRead))
        // Taken up again: it goes on from there.
        repo.setStatus(id, ReadingStatus.READING)
        assertEquals(listOf<Any?>(started, 120), get(id).let { listOf(it.dateStarted, it.currentPage) })
        // A book that was Read ended on its last page: where it really stopped isn't known.
        repo.setStatus(id, ReadingStatus.READ)
        repo.setStatus(id, ReadingStatus.DID_NOT_FINISH)
        assertEquals(listOf(null, null, null), get(id).let { listOf(it.dateRead, it.currentPage, it.progressPercent) })
    }

    @Test
    fun titleIsTrimmed() = runTest {
        val id = saveOk(Book(title = "  Dune  "))
        assertEquals("Dune", get(id).title)
    }

    @Test
    fun blankTitleRejected() = runTest {
        assertEquals(SaveResult.InvalidTitle, repo.save(Book(title = "   ")))
    }

    @Test
    fun reviewOver2000Rejected() = runTest {
        assertEquals(SaveResult.InvalidReview, repo.save(Book(title = "Dune", review = "x".repeat(2001))))
        val id = saveOk(Book(title = "Dune", review = "x".repeat(2000)))
        assertFailsWith<IllegalArgumentException> { repo.setReview(id, "x".repeat(2001)) }
    }

    @Test
    fun setReviewStoresText() = runTest {
        val id = saveOk(Book(title = "Dune"))
        repo.setReview(id, "Worth it")
        assertEquals("Worth it", get(id).review)
    }

    @Test
    fun ratingSixRejected() = runTest {
        assertEquals(SaveResult.InvalidRating, repo.save(Book(title = "Dune", rating = 6)))
        assertEquals(SaveResult.InvalidRating, repo.save(Book(title = "Dune", rating = 0)))
    }

    @Test
    fun invalidIsbnRejected() = runTest {
        assertEquals(SaveResult.InvalidIsbn, repo.save(Book(title = "Dune", isbn = "12345")))
    }

    @Test
    fun blankIsbnStoredAsNull() = runTest {
        val id = saveOk(Book(title = "Dune", isbn = "  "))
        assertNull(get(id).isbn)
    }

    @Test
    fun duplicateIsbnRejected() = runTest {
        saveOk(Book(title = "Dune", isbn = "9780441013593"))
        assertEquals(SaveResult.DuplicateIsbn, repo.save(Book(title = "Other", isbn = "9780441013593")))
    }

    @Test
    fun sameBookResaveKeepsIsbnOk() = runTest {
        val id = saveOk(Book(title = "Dune", isbn = "9780441013593"))
        assertTrue(repo.save(get(id).copy(notes = "x")) is SaveResult.Saved)
    }

    @Test
    fun hyphenatedIsbnNormalizedOnSave() = runTest {
        val id = saveOk(Book(title = "X", isbn = "978-0-306-40615-7"))
        assertEquals("9780306406157", get(id).isbn)
        assertEquals(id, repo.findByIsbn("0306406152")?.id)
    }

    @Test
    fun markReadSetsDateRead() = runTest {
        val id = saveOk(Book(title = "Dune"))
        now = 2000L
        repo.setStatus(id, ReadingStatus.READ)
        assertEquals(2000L, get(id).dateRead)
    }

    @Test
    fun markReadFillsTheProgressToTheLastPage() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING, pageCount = 300, currentPage = 120, progressPercent = 40))
        repo.setStatus(id, ReadingStatus.READ)
        assertEquals(300, get(id).currentPage)
        assertEquals(100, get(id).progressPercent)
    }

    @Test
    fun markReadWithoutAPageCountIsAHundredPercent() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING, progressPercent = 60))
        repo.setStatus(id, ReadingStatus.READ)
        assertNull(get(id).currentPage)
        assertEquals(100, get(id).progressPercent)
    }

    @Test
    fun savingAsReadSetsDateRead() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READ))
        assertEquals(1000L, get(id).dateRead)
    }

    /** Added as Read (read long ago, most likely): no date, so it doesn't count in this year. */
    @Test
    fun addingAsReadUndatedLeavesNoDateRead() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READ), readUndated = true) as SaveResult.Saved).id
        assertNull(get(id).dateRead)
        assertEquals(ReadingStatus.READ, get(id).status)
    }

    @Test
    fun markReadKeepsExistingDateRead() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READ, dateRead = 42L))
        now = 2000L
        repo.setStatus(id, ReadingStatus.READ)
        assertEquals(42L, get(id).dateRead)
    }

    @Test
    fun leavingReadClearsDateRead() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READ))
        repo.setStatus(id, ReadingStatus.WISHLIST)
        assertNull(get(id).dateRead)
    }

    @Test
    fun markReadingSetsDateStarted() = runTest {
        val id = saveOk(Book(title = "Dune"))
        now = 3000L
        repo.setStatus(id, ReadingStatus.READING)
        assertEquals(3000L, get(id).dateStarted)
    }

    @Test
    fun aBookReadAgainStartsFromTheBeginningToday() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READ, pageCount = 300, currentPage = 300, progressPercent = 100, dateStarted = 5, dateRead = 42))
        now = 3000L
        repo.setStatus(id, ReadingStatus.READING)
        val again = get(id)
        assertEquals(listOf<Any?>(3000L, null, null, 0), listOf(again.dateStarted, again.dateRead, again.currentPage, again.progressPercent))
    }

    @Test
    fun aBookReadAgainFromTheFormStartsFromTheBeginningToo() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READ, currentPage = 300, progressPercent = 100, dateStarted = 5, dateRead = 42))
        val base = get(id)
        now = 3000L
        repo.save(base.copy(status = ReadingStatus.READING), base = base)
        val again = get(id)
        assertEquals(listOf<Any?>(3000L, null, null, 0), listOf(again.dateStarted, again.dateRead, again.currentPage, again.progressPercent))
    }

    @Test
    fun whatIsRememberedGoesBelowTheNotes() = runTest {
        val id = saveOk(Book(title = "Dune", notes = "Lent by Ana."))
        repo.addToNotes(id, "  ")
        assertEquals("Lent by Ana.", get(id).notes)
        repo.addToNotes(id, " The worms. ")
        assertEquals("Lent by Ana.\n\nThe worms.", get(id).notes)
        repo.setNotes(id, "")
        repo.addToNotes(id, "The worms.")
        assertEquals("The worms.", get(id).notes)
        // The account keeps 20 000 characters of notes: a longer text would set the whole book aside.
        repo.setNotes(id, "a".repeat(19_995))
        repo.addToNotes(id, "The worms.")
        assertEquals("a".repeat(19_995) + "\n\nThe", get(id).notes)
    }

    @Test
    fun savingAsReadingSetsDateStarted() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING))
        assertEquals(1000L, get(id).dateStarted)
    }

    @Test
    fun markReadingKeepsExistingDateStarted() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING, dateStarted = 42L))
        now = 3000L
        repo.setStatus(id, ReadingStatus.READING)
        assertEquals(42L, get(id).dateStarted)
    }

    @Test
    fun finishingKeepsDateStartedAndGoesToTheLastPage() = runTest {
        val id = saveOk(Book(title = "Dune", pageCount = 200, status = ReadingStatus.READING))
        repo.setProgressPages(id, 50)
        now = 9000L
        repo.setStatus(id, ReadingStatus.READ)
        assertEquals(1000L, get(id).dateStarted)
        assertEquals(9000L, get(id).dateRead)
        assertEquals(200, get(id).currentPage)
    }

    @Test
    fun backToToReadOrToBuyClearsStartAndProgress() = runTest {
        val id = saveOk(Book(title = "Dune", pageCount = 200, status = ReadingStatus.READING))
        repo.setProgressPages(id, 50)
        repo.setStatus(id, ReadingStatus.TO_READ)
        assertNull(get(id).dateStarted)
        assertNull(get(id).currentPage)
        assertNull(get(id).progressPercent)
    }

    @Test
    fun progressByPageComputesPercent() = runTest {
        val id = saveOk(Book(title = "Dune", pageCount = 200, status = ReadingStatus.READING))
        repo.setProgressPages(id, 50)
        assertEquals(50, get(id).currentPage)
        assertEquals(25, get(id).progressPercent)
    }

    @Test
    fun progressByPageWithoutPageCountHasNoPercent() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING))
        repo.setProgressPages(id, 50)
        assertEquals(50, get(id).currentPage)
        assertNull(get(id).progressPercent)
    }

    @Test
    fun progressPastLastPageCapsAt100Percent() = runTest {
        val id = saveOk(Book(title = "Dune", pageCount = 200, status = ReadingStatus.READING))
        repo.setProgressPages(id, 230)
        assertEquals(100, get(id).progressPercent)
    }

    @Test
    fun progressByPercentClearsPage() = runTest {
        val id = saveOk(Book(title = "Dune", pageCount = 200, status = ReadingStatus.READING))
        repo.setProgressPages(id, 50)
        repo.setProgressPercent(id, 60)
        assertEquals(60, get(id).progressPercent)
        assertNull(get(id).currentPage)
    }

    @Test
    fun progressPercentOver100Throws() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING))
        assertFailsWith<IllegalArgumentException> { repo.setProgressPercent(id, 101) }
    }

    @Test
    fun negativePageThrows() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING))
        assertFailsWith<IllegalArgumentException> { repo.setProgressPages(id, -1) }
    }

    @Test
    fun setDateStarted() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING))
        repo.setDateStarted(id, 77L)
        assertEquals(77L, get(id).dateStarted)
    }

    @Test
    fun saveCoercesOutOfRangeProgress() = runTest {
        val id = saveOk(Book(title = "Dune", status = ReadingStatus.READING, progressPercent = 140, currentPage = -3))
        assertEquals(100, get(id).progressPercent)
        assertNull(get(id).currentPage)
    }

    @Test
    fun setRatingAndClear() = runTest {
        val id = saveOk(Book(title = "Dune"))
        repo.setRating(id, 4)
        assertEquals(4, get(id).rating)
        repo.setRating(id, null)
        assertNull(get(id).rating)
    }

    @Test
    fun setRatingOutOfRangeThrows() = runTest {
        val id = saveOk(Book(title = "Dune"))
        assertFailsWith<IllegalArgumentException> { repo.setRating(id, 7) }
    }

    @Test
    fun setNotes() = runTest {
        val id = saveOk(Book(title = "Dune"))
        repo.setNotes(id, "loved it")
        assertEquals("loved it", get(id).notes)
    }

    @Test
    fun deleteRemoves() = runTest {
        val id = saveOk(Book(title = "Dune"))
        repo.delete(id)
        assertNull(repo.observeBook(id).first())
    }

    @Test
    fun observeBooksEscapesQuery() = runTest {
        saveOk(Book(title = "100% Wolf"))
        saveOk(Book(title = "Dune", status = ReadingStatus.READ))
        assertEquals(listOf("100% Wolf"), repo.observeBooks(null, "100%").first().map { it.title })
        assertEquals(listOf("Dune"), repo.observeBooks(ReadingStatus.READ, "").first().map { it.title })
    }

    @Test
    fun searchFindsABookByIsbn() = runTest {
        saveOk(Book(title = "A Cidade e as Serras", authors = "Eça de Queirós", isbn = "9789722036504"))
        saveOk(Book(title = "Os Maias", authors = "Eça de Queirós"))
        assertEquals(listOf("A Cidade e as Serras"), repo.observeBooks(null, "972-20-3650-5").first().map { it.title })
        assertEquals(listOf("A Cidade e as Serras"), repo.observeBooks(null, "978-972-20-3650-4").first().map { it.title })
    }

    /** A shelf searched by ISBN: only that shelf's copy. */
    @Test
    fun shelfSearchByIsbn() = runTest {
        saveOk(Book(title = "A Cidade e as Serras", authors = "Eça de Queirós", isbn = "9789722036504", status = ReadingStatus.READ))
        assertEquals(1, repo.observeBooks(ReadingStatus.READ, "972-20-3650-5").first().size)
        assertEquals(0, repo.observeBooks(ReadingStatus.WISHLIST, "972-20-3650-5").first().size)
    }

    @Test
    fun saveWithBaseAppliesOnlyTheChangedFieldsToTheStoredBook() = runTest {
        val id = saveOk(Book(title = "Dune", authors = "Frank Herbert", rating = 3, status = ReadingStatus.TO_READ))
        val base = get(id)
        // Meanwhile (another device): rating, notes and a tag.
        repo.setRating(id, 5)
        repo.setNotes(id, "x")
        repo.setTags(id, listOf("sf"))
        // The form was loaded before that; the user changed the title and the status only.
        repo.save(base.copy(title = "Dune Messiah", status = ReadingStatus.READING), base = base)
        val saved = get(id)
        assertEquals("Dune Messiah", saved.title)
        assertEquals(ReadingStatus.READING, saved.status)
        assertEquals(5, saved.rating)
        assertEquals("x", saved.notes)
        assertEquals(listOf("sf"), saved.tags)
        assertEquals("Frank Herbert", saved.authors)
    }

    @Test
    fun saveWithBaseCanClearAField() = runTest {
        val id = saveOk(Book(title = "Dune", rating = 3, notes = "old"))
        val base = get(id)
        repo.save(base.copy(rating = null), base = base)
        assertNull(get(id).rating)
        assertEquals("old", get(id).notes)
    }

    @Test
    fun saveWithoutBaseStillWritesTheWholeBook() = runTest {
        val id = saveOk(Book(title = "Dune", rating = 3))
        val base = get(id)
        repo.setRating(id, 5)
        saveOk(base.copy(title = "Dune Messiah"))
        assertEquals(3, get(id).rating)
    }
}
