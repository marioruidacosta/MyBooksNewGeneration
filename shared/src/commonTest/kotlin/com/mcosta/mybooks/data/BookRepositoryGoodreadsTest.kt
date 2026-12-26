package com.mcosta.mybooks.data

import com.mcosta.mybooks.data.goodreads.Csv
import com.mcosta.mybooks.data.goodreads.GoodreadsCsv
import com.mcosta.mybooks.data.goodreads.GoodreadsFormatException
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.testing.fixture
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookRepositoryGoodreadsTest {
    private val dao = FakeBookDao()
    /** Covers the lookup "finds", by ISBN. */
    private val covers = mutableMapOf<String, String>()
    private val repo = BookRepository(dao, object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult =
            covers[isbn]?.let { LookupResult.Found(Book(title = "x", isbn = isbn, coverUrl = it, description = "From lookup.")) }
                ?: LookupResult.NotFound
    }, clock = { 1000L })
    private val export = fixture("goodreads_export.csv")

    private suspend fun saved(book: Book) = (repo.save(book) as SaveResult.Saved).id

    @Test
    fun importAddsNewBooksAndSkipsUntitledRows() = runTest {
        val summary = repo.importGoodreads(export)
        assertEquals(ImportSummary(added = 4, updated = 0, failed = 1), summary)
        val dune = repo.findByIsbn("9780441013593")!!
        assertEquals(ReadingStatus.READ, dune.status)
        assertNull(dune.coverUrl)                       // covers come from the lookup afterwards
    }

    @Test
    fun importUpdatesReadingButKeepsMyBooksDetails() = runTest {
        val id = saved(
            Book(
                title = "Dune", isbn = "9780441013593", authors = "Frank Herbert", coverUrl = "file://cover.jpg",
                description = "Desert planet.", notes = "mine", rating = 3, publisher = "Gollancz", status = ReadingStatus.TO_READ,
            ),
        )
        val summary = repo.importGoodreads(export)
        assertEquals(ImportSummary(added = 3, updated = 1, failed = 1), summary)
        val dune = repo.getBook(id)!!
        assertEquals(ReadingStatus.READ, dune.status)
        assertEquals(5, dune.rating)
        assertEquals("Loved it.\n\nSpice & \"sand\".", dune.review)
        assertEquals("file://cover.jpg", dune.coverUrl)
        assertEquals("Desert planet.", dune.description)
        assertEquals("mine", dune.notes)
        assertEquals("Gollancz", dune.publisher)          // only empty details are filled in
        assertEquals(688, dune.pageCount)
        assertEquals("Dune", dune.title)
    }

    @Test
    fun unratedInGoodreadsKeepsMyRating() = runTest {
        val id = saved(Book(title = "Good Omens", authors = "Terry Pratchett, Neil Gaiman", rating = 4, review = "Funny."))
        repo.importGoodreads(export)
        val omens = repo.getBook(id)!!
        assertEquals(4, omens.rating)
        assertEquals("Funny.", omens.review)
        assertEquals(ReadingStatus.READING, omens.status)
    }

    @Test
    fun aToReadShelfDoesNotUndoDidNotFinish() = runTest {
        val id = saved(Book(title = "Emma", authors = "Jane Austen", status = ReadingStatus.DID_NOT_FINISH, currentPage = 10))
        repo.importGoodreads("Title,Author,Exclusive Shelf\nEmma,Jane Austen,to-read\n")
        assertEquals(ReadingStatus.DID_NOT_FINISH to 10, repo.getBook(id)!!.let { it.status to it.currentPage })
        repo.importGoodreads("Title,Author,Exclusive Shelf\nEmma,Jane Austen,read\n")
        assertEquals(ReadingStatus.READ, repo.getBook(id)!!.status)
    }

    @Test
    fun readWithoutDateReadGetsNoInventedDate() = runTest {
        val csv = Csv.write(
            listOf(
                listOf("Title", "Author", "Exclusive Shelf", "Date Read", "Date Added"),
                listOf("Undated", "A", "read", "", "2019/05/04"),
                listOf("Now", "B", "currently-reading", "", "2019/05/04"),
            ),
        )
        repo.importGoodreads(csv)
        val undated = repo.findByTitleAndAuthors("Undated", "A")!!
        assertEquals(ReadingStatus.READ, undated.status)
        assertNull(undated.dateRead)
        assertNull(repo.findByTitleAndAuthors("Now", "B")!!.dateStarted)
        // Editing it later doesn't stamp today either.
        repo.save(undated.copy(rating = 4))
        assertNull(repo.getBook(undated.id)!!.dateRead)
    }

    @Test
    fun startDateAfterGoodreadsReadDateIsDropped() = runTest {
        val id = saved(Book(title = "Late", authors = "A", status = ReadingStatus.READING, dateStarted = 5000L))
        val csv = Csv.write(
            listOf(listOf("Title", "Author", "Exclusive Shelf", "Date Read"), listOf("Late", "A", "read", "1970/01/01")),
        )
        repo.importGoodreads(csv)
        val book = repo.getBook(id)!!
        assertTrue(book.dateRead!! < 5000L)
        assertNull(book.dateStarted)
    }

    @Test
    fun findMissingCoversFillsFromTheLookup() = runTest {
        repo.importGoodreads(export)
        covers["9780441013593"] = "https://covers.test/dune.jpg"
        val progress = mutableListOf<Triple<Int, Int, Int>>()
        val found = repo.findMissingCovers { done, total, f -> progress += Triple(done, total, f) }
        assertEquals(1, found)
        val dune = repo.findByIsbn("9780441013593")!!
        assertEquals("https://covers.test/dune.jpg", dune.coverUrl)
        assertEquals("From lookup.", dune.description)
        assertEquals(Triple(1, 1, 1), progress.last())          // only books with an ISBN are looked up
        assertEquals(0, repo.findMissingCovers())               // nothing left to look up
    }

    @Test
    fun findMissingCoversKeepsExistingCovers() = runTest {
        saved(Book(title = "Mine", isbn = "9780441013593", coverUrl = "file://photo.jpg"))
        covers["9780441013593"] = "https://covers.test/dune.jpg"
        assertEquals(0, repo.findMissingCovers())
        assertEquals("file://photo.jpg", repo.findByIsbn("9780441013593")!!.coverUrl)
    }

    @Test
    fun importingTwiceDoesNotDuplicate() = runTest {
        repo.importGoodreads(export)
        assertEquals(ImportSummary(added = 0, updated = 4, failed = 1), repo.importGoodreads(export))
        assertEquals(4, repo.bookCount())
    }

    @Test
    fun notAGoodreadsFileChangesNothing() = runTest {
        assertFailsWith<GoodreadsFormatException> { repo.importGoodreads("{\"version\":1}") }
        assertEquals(0, repo.bookCount())
    }

    @Test
    fun exportListsTheLibrary() = runTest {
        saved(Book(title = "Emma", authors = "Jane Austen", status = ReadingStatus.WISHLIST))
        saved(Book(title = "Dune", isbn = "9780441013593", rating = 5, status = ReadingStatus.READ))
        val back = GoodreadsCsv.read(repo.exportGoodreads())
        assertEquals(setOf("Emma", "Dune"), back.map { it.title }.toSet())
        assertEquals(ReadingStatus.WISHLIST, back.first { it.title == "Emma" }.status)
        assertEquals(5, back.first { it.title == "Dune" }.rating)
    }

    @Test
    fun findMissingCoversLooksUpSeveralBooksAtOnce() = runTest {
        var running = 0
        var most = 0
        val slow = BookRepository(FakeBookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult {
                running++
                most = maxOf(most, running)
                delay(1000)
                running--
                return LookupResult.Found(Book(title = "x", coverUrl = "https://covers.test/$isbn.jpg"))
            }
        })
        val isbns = listOf(
            "9780441013593", "9789895682799", "9789722378482", "9789722020770", "9789726083962", "9789895894475",
            "9789726084884", "9789896410193", "9789726627821", "9789725648506",
        )
        for (isbn in isbns) slow.save(Book(title = isbn, isbn = isbn))
        assertEquals(10, slow.findMissingCovers())
        assertEquals(8, most)
        assertEquals("https://covers.test/9789726083962.jpg", slow.findByIsbn("9789726083962")!!.coverUrl)
    }
}
