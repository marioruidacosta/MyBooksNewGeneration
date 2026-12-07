package com.mcosta.mybooks.data.covers

import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoverKeeperTest {
    private val bn = "https://rnod.bnportugal.gov.pt/ImagesBN/w.aspx?doc=1&img=2"
    private val pages = "https://marioruidacosta.github.io/MyBooks/releases/covers/7.jpg"
    private val fs = FakeFileSystem()
    private val store = CoverStore(fs, "/app/files/covers".toPath())
    private val asked = mutableListOf<String>()
    private var answer: ByteArray? = byteArrayOf(1, 2, 3)
    /** What the phone's image cache holds, by the address the cover was shown from. */
    private val shown = mutableMapOf<String, ByteArray>()
    private val dao = FakeBookDao()
    private val repo = BookRepository(
        dao, object : BookLookupService { override suspend fun lookup(isbn: String) = LookupResult.NotFound },
        coverStore = store,
        coverKeeper = CoverKeeper({ asked += it; answer }, store, cached = { shown[it] }),
    )
    private val isbns = listOf("9789722116954", "9789722123457", "9789896721978", "9789723706369", "9789895682799")

    private suspend fun add(cover: String?, isbn: String? = null, title: String = "Livro"): Long =
        (repo.save(Book(title = title, authors = "Autor", isbn = isbn, coverUrl = cover)) as SaveResult.Saved).id

    @Test
    fun unreliableLinksAreBnAndPagesCoversOnly() {
        assertTrue(isUnreliableCover(bn))
        assertTrue(isUnreliableCover(pages))
        assertFalse(isUnreliableCover("https://books.google.com/books/content?id=x"))
        assertFalse(isUnreliableCover("https://covers.openlibrary.org/b/isbn/1-M.jpg"))
        assertFalse(isUnreliableCover("cover:abc.jpg"))
        assertFalse(isUnreliableCover(null))
    }

    @Test
    fun bnGoesThroughWsrv() {
        assertEquals(
            "https://wsrv.nl/?url=http%3A%2F%2Frnod.bnportugal.gov.pt%2FImagesBN%2Fw.aspx%3Fdoc%3D1%26img%3D2&w=1000&output=jpg",
            keeperDownloadUrl(bn),
        )
        assertEquals(pages, keeperDownloadUrl(pages))
    }

    @Test
    fun aKeptCoverBecomesAPhoto() = runTest {
        val id = add(bn, isbn = isbns[0], title = "Ensaio")
        assertEquals(1, repo.keepCovers())
        val book = repo.getBook(id)!!
        assertTrue(book.coverUrl!!.startsWith("cover:"))
        assertTrue(fs.exists(store.fileFor(book.coverUrl)!!))
        assertEquals("Ensaio", book.title)
        assertEquals(isbns[0], book.isbn)
    }

    @Test
    fun aFailedDownloadKeepsTheLink() = runTest {
        answer = null
        val id = add(pages)
        assertEquals(0, repo.keepCovers())
        assertEquals(pages, repo.getBook(id)!!.coverUrl)
    }

    @Test
    fun aFailedDownloadTakesTheImageShownBefore() = runTest {
        // The Library is down, but the phone showed this cover once: that copy becomes the photo (and syncs to the web).
        answer = null
        shown[bn] = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1)
        val id = add(bn)
        assertEquals(1, repo.keepCovers())
        val book = repo.getBook(id)!!
        assertTrue(book.coverUrl!!.startsWith("cover:"))
        assertEquals(4, fs.metadata(store.fileFor(book.coverUrl)!!).size)
    }

    @Test
    fun aCachedFileThatIsNoJpegIsNotKept() = runTest {
        answer = null
        shown[pages] = "<html>".encodeToByteArray()
        val id = add(pages)
        assertEquals(0, repo.keepCovers())
        assertEquals(pages, repo.getBook(id)!!.coverUrl)
    }

    @Test
    fun ownPhotosAndOtherLinksAreLeftAlone() = runTest {
        add("https://books.google.com/books/content?id=x", title = "G")
        add(store.save(byteArrayOf(9)), title = "Photo")
        add(null, title = "None")
        assertEquals(0, repo.keepCovers())
        assertTrue(asked.isEmpty())
    }

    @Test
    fun stopsAtTheLimit() = runTest {
        repeat(5) { add(bn, title = "B$it") }
        assertEquals(3, repo.keepCovers(limit = 3))
        assertEquals(3, asked.size)
    }

    @Test
    fun aBookIsTriedOncePerSession() = runTest {
        answer = null
        add(bn)
        repo.keepCovers()
        repo.keepCovers()
        assertEquals(1, asked.size)
    }

    @Test
    fun everyWaitingCoverGetsItsTurnOverStarts() = runTest {
        // The first by title always fails (the Library is down); the next must still be reached over a few starts.
        add(bn, title = "A")
        val id = add(pages, title = "B")
        val lookup = object : BookLookupService { override suspend fun lookup(isbn: String) = LookupResult.NotFound }
        repeat(50) {
            val start = BookRepository(dao, lookup, coverStore = store, coverKeeper = CoverKeeper({ if (it == pages) answer else null }, store))
            if (start.keepCovers(limit = 1) == 1) return@runTest assertTrue(repo.getBook(id)!!.coverUrl!!.startsWith("cover:"))
        }
        error("the second cover was never tried")
    }

    @Test
    fun onlyAnImageIsDownloaded() = runTest {
        fun client(type: String, status: HttpStatusCode = HttpStatusCode.OK) = HttpClient(MockEngine {
            respond(byteArrayOf(1, 2), status, headersOf(HttpHeaders.ContentType, type))
        })
        assertEquals(2, downloadImage(client("image/jpeg"), pages)?.size)
        assertNull(downloadImage(client("text/html"), pages))
        assertNull(downloadImage(client("image/jpeg", HttpStatusCode.NotFound), pages))
    }
}
