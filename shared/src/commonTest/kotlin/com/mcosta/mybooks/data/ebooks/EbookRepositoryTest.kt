package com.mcosta.mybooks.data.ebooks

import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.FakeBookmarkDao
import com.mcosta.mybooks.data.FakeEbookDao
import com.mcosta.mybooks.data.FakeQuoteDao
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.db.QuoteEntity
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.EbookFormat
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class EbookRepositoryTest {
    private val fs = FakeFileSystem()
    private val files = EbookFiles(fs, "/files/ebooks".toPath())
    private val ebookDao = FakeEbookDao()
    private val bookmarkDao = FakeBookmarkDao()
    private val quoteDao = FakeQuoteDao()
    private var now = 1000L
    private val bookDao = FakeBookDao()
    private val books = BookRepository(
        bookDao, object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        },
        clock = { now }, quotes = quoteDao, ebooks = ebookDao, bookmarks = bookmarkDao, ebookFiles = files,
    )
    private val repo = EbookRepository(ebookDao, bookmarkDao, files, books, clock = { now })

    private suspend fun book(status: ReadingStatus = ReadingStatus.TO_READ) =
        (books.save(Book(title = "Os Maias", authors = "Eça de Queirós", status = status)) as SaveResult.Saved).id

    private fun bytes(size: Int) = ByteArray(size) { (it % 251).toByte() }
    private fun source(data: ByteArray) = Buffer().write(data)

    @Test
    fun addingStreamsTheFileAndRecordsIt() = runTest {
        val id = book()
        val data = bytes(5 * 1024 * 1024)
        repo.add(id, EbookFormat.PDF, "os maias.pdf", source(data))
        val state = repo.observe(id).first()!!
        assertEquals(5_242_880L, state.ebook.size)
        assertEquals("os maias.pdf", state.ebook.fileName)
        assertTrue(state.fileOnPhone)
        assertTrue(data.contentEquals(fs.read(files.path(id, EbookFormat.PDF)) { readByteArray() }))
    }

    @Test
    fun aSecondFileReplacesTheFirst() = runTest {
        val id = book()
        repo.add(id, EbookFormat.PDF, "a.pdf", source(bytes(10)))
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        val state = repo.observe(id).first()!!
        assertEquals(EbookFormat.EPUB to 20L, state.ebook.format to state.ebook.size)
        assertFalse(files.exists(id, EbookFormat.PDF))
        assertEquals(1, ebookDao.getAll().size)
    }

    @Test
    fun removeKeepsThePlaceBookmarksAndQuotes() = runTest {
        // "Your place, bookmarks and highlights stay, for if you add it again."
        val id = book()
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        repo.savePosition(id, "{\"p\":5}", 0.5)
        repo.addBookmark(id, "{}", "Chapter 1")
        quoteDao.insert(QuoteEntity(bookId = id, text = "x", page = null, dateAdded = 1, position = "{}"))
        repo.remove(id)
        val state = repo.observe(id).first()!!
        assertFalse(state.fileOnPhone)
        assertFalse(files.exists(id, EbookFormat.EPUB))
        assertEquals(1, repo.observeBookmarks(id).first().size)
        assertEquals(1, quoteDao.forBook(id).size)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        assertEquals("{\"p\":5}", ebookDao.get(id)!!.position)
    }

    @Test
    fun aFailedSaveLeavesNoFileBehind() = runTest {
        val id = book()
        ebookDao.failUpsert = true
        assertFailsWith<IllegalStateException> { repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20))) }
        assertFalse(files.exists(id, EbookFormat.EPUB))
    }

    @Test
    fun deletingTheBookDeletesEverything() = runTest {
        val id = book()
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        repo.addBookmark(id, "{}", "Chapter 1")
        books.delete(id)
        assertNull(ebookDao.get(id))
        assertFalse(files.exists(id, EbookFormat.EPUB))
        assertTrue(bookmarkDao.getAll().isEmpty())
    }

    @Test
    fun openingMovesToReadAndToBuyToReading() = runTest {
        for (status in listOf(ReadingStatus.TO_READ, ReadingStatus.WISHLIST)) {
            val id = book(status)
            repo.opened(id)
            val b = books.getBook(id)!!
            assertEquals(ReadingStatus.READING, b.status)
            assertNotNull(b.dateStarted)
        }
    }

    @Test
    fun openingAReadBookChangesNothing() = runTest {
        val id = book(ReadingStatus.READ)
        val before = books.getBook(id)!!
        repo.opened(id)
        assertEquals(before, books.getBook(id))
    }

    @Test
    fun positionBecomesProgress() = runTest {
        val id = book(ReadingStatus.READING)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        now = 2000
        assertFalse(repo.savePosition(id, "{\"p\":1}", 0.424))
        assertEquals(42, books.getBook(id)!!.progressPercent)
        assertEquals("{\"p\":1}" to 2000L, ebookDao.get(id)!!.let { it.position to it.lastOpened })
    }

    /** Reaching the end as the reader closed: nobody saw "Finished?", so the next opening asks, once. */
    @Test
    fun finishedIsAskedOnOpeningWhenTheReaderClosedAtTheEnd() = runTest {
        val id = book(ReadingStatus.READING)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        assertTrue(repo.savePosition(id, "{}", 0.995))
        repo.forgetFinishPrompt(id)
        assertTrue(repo.finishPromptOnOpen(id))
        assertFalse(repo.finishPromptOnOpen(id))
        assertFalse(repo.savePosition(id, "{}", 1.0))
    }

    @Test
    fun notAskedOnOpeningBeforeTheEndOrWhenNotReading() = runTest {
        val reading = book(ReadingStatus.READING)
        repo.add(reading, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        repo.savePosition(reading, "{}", 0.5)
        assertFalse(repo.finishPromptOnOpen(reading))
        val read = book(ReadingStatus.READ)
        assertFalse(repo.finishPromptOnOpen(read))
    }

    @Test
    fun finishPromptAt99OnceUntilBelowAgain() = runTest {
        val id = book(ReadingStatus.READING)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        assertFalse(repo.savePosition(id, "{}", 0.98))
        assertTrue(repo.savePosition(id, "{}", 0.99))
        assertFalse(repo.savePosition(id, "{}", 1.0))
        assertFalse(repo.savePosition(id, "{}", 0.5))
        assertTrue(repo.savePosition(id, "{}", 0.995))
    }

    /** Review focus: rereading a finished book keeps it Read, with its progress, and never asks again. */
    @Test
    fun aReadBookKeepsItsProgress() = runTest {
        val id = book(ReadingStatus.READ)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        val before = books.getBook(id)!!
        assertFalse(repo.savePosition(id, "{\"p\":9}", 1.0))
        assertEquals(before, books.getBook(id))
        assertEquals("{\"p\":9}", ebookDao.get(id)!!.position)
    }

    @Test
    fun missingFileIsReported() = runTest {
        val id = book()
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        fs.delete(files.path(id, EbookFormat.EPUB))
        assertFalse(repo.observe(id).first()!!.fileOnPhone)
    }

    /** After a backup is restored, adding the file again keeps the reading position. */
    @Test
    fun addingAMissingFileAgainKeepsThePosition() = runTest {
        val id = book(ReadingStatus.READING)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        repo.savePosition(id, "{\"p\":5}", 0.5)
        fs.delete(files.path(id, EbookFormat.EPUB))
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        assertEquals("{\"p\":5}", ebookDao.get(id)!!.position)
    }

    @Test
    fun bookmarksAreAddedAndDeleted() = runTest {
        val id = book()
        val first = repo.addBookmark(id, "{\"p\":1}", "Chapter 1")
        repo.addBookmark(id, "{\"p\":2}", "Chapter 2")
        repo.deleteBookmark(first)
        assertEquals(listOf("Chapter 2"), repo.observeBookmarks(id).first().map { it.label })
    }

    private suspend fun shelved(medium: BookMedium?) =
        (books.save(Book(title = "Emma", authors = "Jane Austen", medium = medium, shelfId = "s1", shelfPosition = 2.0)) as SaveResult.Saved).id

    @Test
    fun addingAFileMakesItAnEbookOffItsShelf() = runTest {
        for (medium in listOf(BookMedium.PAPER, null)) {
            val id = (books.save(Book(title = "Emma $medium", medium = medium, shelfId = "s1", shelfPosition = 2.0)) as SaveResult.Saved).id
            repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
            val book = books.getBook(id)!!
            assertEquals(BookMedium.EBOOK, book.medium)
            assertNull(book.shelfId)
            assertNull(book.shelfPosition)
        }
    }

    @Test
    fun addingToAnEbookKeepsItsFormerShelf() = runTest {
        // Kept, in case it is changed to Paper.
        val id = shelved(BookMedium.EBOOK)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        assertEquals("s1", books.getBook(id)!!.shelfId)
    }

    @Test
    fun aFileThatCantBeStoredChangesNothing() = runTest {
        val id = shelved(BookMedium.PAPER)
        val broken = object : okio.Source {
            override fun read(sink: Buffer, byteCount: Long): Long = throw okio.IOException("gone")
            override fun timeout() = okio.Timeout.NONE
            override fun close() = Unit
        }
        assertFailsWith<okio.IOException> { repo.add(id, EbookFormat.EPUB, "b.epub", broken) }
        assertEquals(BookMedium.PAPER to "s1", books.getBook(id)!!.let { it.medium to it.shelfId })
        ebookDao.failUpsert = true
        assertFailsWith<IllegalStateException> { repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20))) }
        assertEquals("s1", books.getBook(id)!!.shelfId)
    }

    @Test
    fun choosingPaperForgetsTheEbookAndKeepsTheQuotes() = runTest {
        val id = shelved(BookMedium.EBOOK)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        repo.addBookmark(id, "{}", "Chapter 1")
        quoteDao.insert(QuoteEntity(bookId = id, text = "x", page = null, dateAdded = 1, position = "{}"))
        repo.choosePaper(id)
        assertEquals(BookMedium.PAPER, books.getBook(id)!!.medium)
        assertEquals("s1", books.getBook(id)!!.shelfId, "its former shelf shows again")
        assertFalse(files.exists(id, EbookFormat.EPUB))
        assertNull(ebookDao.get(id))
        assertTrue(bookmarkDao.getAll().isEmpty())
        assertEquals(1, quoteDao.forBook(id).size)
    }

    @Test
    fun choosingEbookTakesItOffTheShelfAndUndoPutsBothBack() = runTest {
        val id = shelved(BookMedium.PAPER)
        val undo = repo.chooseEbook(id)
        assertEquals(BookMedium.EBOOK, books.getBook(id)!!.medium)
        assertNull(books.getBook(id)!!.shelfId)
        undo()
        val back = books.getBook(id)!!
        assertEquals(Triple(BookMedium.PAPER, "s1", 2.0), Triple(back.medium, back.shelfId, back.shelfPosition))
    }

    @Test
    fun undoLeavesABookThatHasAFileByNow() = runTest {
        val id = shelved(BookMedium.PAPER)
        val undo = repo.chooseEbook(id)
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        undo()
        assertEquals(BookMedium.EBOOK, books.getBook(id)!!.medium)
        assertTrue(files.exists(id, EbookFormat.EPUB))
    }

    /** The book with its medium chosen at [time], as another device's choice synced here. */
    private suspend fun paperFromElsewhere(time: Long): Long {
        val id = book()
        val dao = bookDao
        dao.update(dao.getById(id)!!.copy(medium = BookMedium.PAPER, fieldTimes = """{"medium":$time}"""))
        return id
    }

    private suspend fun recordedAt(id: Long, time: Long) {
        files.store(id, EbookFormat.EPUB, source(bytes(3)))
        ebookDao.upsert(com.mcosta.mybooks.data.db.EbookEntity(id, EbookFormat.EPUB, "b.epub", 3, time))
    }

    @Test
    fun anEbookFromBeforeAPaperChoiceIsLetGo() = runTest {
        val id = paperFromElsewhere(time = 500)
        recordedAt(id, time = 400)
        repo.letGoAsPaper(id)
        assertFalse(files.exists(id, EbookFormat.EPUB))
        assertNull(ebookDao.get(id))
    }

    @Test
    fun anEbookAddedAfterAPaperChoiceIsTheNewerChoice() = runTest {
        // Added by an older version of the app, which couldn't choose Ebook for it.
        val id = paperFromElsewhere(time = 500)
        recordedAt(id, time = 600)
        repo.letGoAsPaper(id)
        assertTrue(files.exists(id, EbookFormat.EPUB))
        assertEquals(BookMedium.EBOOK, books.getBook(id)!!.medium)
    }

    @Test
    fun aFileWithNoRecordOrNoTimeIsLetGo() = runTest {
        val id = paperFromElsewhere(time = 500)
        files.store(id, EbookFormat.EPUB, source(bytes(3)))
        repo.letGoAsPaper(id)
        assertFalse(files.exists(id, EbookFormat.EPUB))
    }

    @Test
    fun choosingPaperKeepsTheQuotesWithoutTheirPlaces() = runTest {
        // Another ebook added later would draw them at places of this one.
        val id = book()
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        quoteDao.insert(QuoteEntity(bookId = id, text = "from the ebook", page = 3, dateAdded = 1, position = "{}"))
        quoteDao.insert(QuoteEntity(bookId = id, text = "typed", page = null, dateAdded = 2))
        repo.choosePaper(id)
        assertEquals(listOf("from the ebook" to null, "typed" to null), quoteDao.forBook(id).map { it.text to it.position })
        assertEquals(3, quoteDao.forBook(id).first().page)
    }

    @Test
    fun aPaperBookTakesNoBookmark() = runTest {
        // From a reader still open when the book became Paper.
        val id = book()
        repo.add(id, EbookFormat.EPUB, "b.epub", source(bytes(20)))
        repo.choosePaper(id)
        repo.addBookmark(id, "{}", "Chapter 1")
        assertTrue(bookmarkDao.getAll().isEmpty())
    }

    @Test
    fun aBookThatIsNoLongerPaperKeepsItsFile() = runTest {
        // Made an ebook again between the sweep finding it and letting it go.
        val id = paperFromElsewhere(time = 500)
        files.store(id, EbookFormat.EPUB, source(bytes(3)))
        books.setMedium(id, BookMedium.EBOOK)
        repo.letGoAsPaper(id)
        assertTrue(files.exists(id, EbookFormat.EPUB))
    }
}
