package com.mcosta.mybooks.data.ebooks

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.EbookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PaperSweepTest {
    private val files = EbookFiles(FakeFileSystem(), "/ebooks".toPath(), io = Dispatchers.Unconfined)
    private val books = MutableStateFlow<List<Book>>(emptyList())
    private val forgotten = mutableListOf<Long>()

    private fun TestScope.sweep(forget: suspend (Long) -> Unit = { forgotten += it }) {
        backgroundScope.launch { PaperSweep(books, files, forget).run() }
        runCurrent()
    }

    private fun book(id: Long, medium: BookMedium?) = Book(id = id, title = "Book $id", medium = medium)
    private suspend fun file(id: Long, format: EbookFormat = EbookFormat.EPUB) = files.store(id, format, Buffer().write(ByteArray(3)))

    @Test
    fun aPaperChoiceFromElsewhereRemovesTheFile() = runTest {
        // Whether or not sync already took its record away: the files are what is looked at.
        file(1)
        file(2, EbookFormat.PDF)
        books.value = listOf(book(1, BookMedium.EBOOK), book(2, BookMedium.EBOOK))
        sweep()
        assertEquals(emptyList(), forgotten)
        books.value = listOf(book(1, BookMedium.PAPER), book(2, BookMedium.PAPER))
        runCurrent()
        assertEquals(listOf(1L, 2L), forgotten)
    }

    @Test
    fun aBookNeverChosenKeepsItsFile() = runTest {
        file(1)
        books.value = listOf(book(1, null))
        sweep()
        assertEquals(emptyList(), forgotten)
    }

    @Test
    fun aLaterEbookKeepsItsFile() = runTest {
        books.value = listOf(book(1, BookMedium.PAPER))
        sweep()
        books.value = listOf(book(1, BookMedium.EBOOK))
        runCurrent()
        file(1)
        books.value = listOf(book(1, BookMedium.EBOOK).copy(rating = 3))
        runCurrent()
        assertEquals(emptyList(), forgotten)
        // Paper again: its file goes.
        books.value = listOf(book(1, BookMedium.PAPER))
        runCurrent()
        assertEquals(listOf(1L), forgotten)
    }

    @Test
    fun aPaperBookIsLookedAtOnce() = runTest {
        books.value = listOf(book(1, BookMedium.PAPER))
        sweep()
        // A file being added right now (the choice follows it): not taken away under it.
        file(1)
        books.value = listOf(book(1, BookMedium.PAPER).copy(rating = 5))
        runCurrent()
        assertEquals(emptyList(), forgotten)
    }

    @Test
    fun aFailureDoesNotStopTheOthers() = runTest {
        file(1)
        file(2)
        sweep { if (it == 1L) error("disk") else forgotten += it }
        books.value = listOf(book(1, BookMedium.PAPER), book(2, BookMedium.PAPER))
        runCurrent()
        assertEquals(listOf(2L), forgotten)
        assertTrue(files.exists(1, EbookFormat.EPUB))
    }
}
