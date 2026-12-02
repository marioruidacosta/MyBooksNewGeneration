package com.mcosta.mybooks.ui.quotes

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.FakeQuoteDao
import com.mcosta.mybooks.data.QuoteRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class QuotesViewModelTest : MainDispatcherTest() {
    private var now = 0L
    private val quotes = QuoteRepository(FakeQuoteDao(), clock = { now })
    // Without the quotes: a book deleted on another device leaves its quotes' rows behind for a while.
    private val books = BookRepository(FakeBookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })

    private suspend fun saved(book: Book) = (books.save(book) as SaveResult.Saved).id

    private suspend fun quote(bookId: Long, text: String, at: Long) {
        now = at
        quotes.add(bookId, text, null)
    }

    private suspend fun library(): Pair<Long, Long> {
        val eca = saved(Book(title = "A Relíquia", authors = "Eça de Queirós"))
        val dickens = saved(Book(title = "A Tale of Two Cities", authors = "Charles Dickens"))
        quote(eca, "Sobre a nudez forte da verdade, o manto diáfano da fantasia.", 100)
        quote(dickens, "It is a far, far better thing that I do, than I have ever done.", 200)
        return eca to dickens
    }

    @Test
    fun quotesOfDeletedBooksAreHidden() = runTest {
        val (_, dickens) = library()
        val vm = QuotesViewModel(quotes, books)
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        assertEquals(listOf("A Tale of Two Cities", "A Relíquia"), vm.state.value!!.shown.map { it.book.title })
        books.delete(dickens)
        assertEquals(listOf("A Relíquia"), vm.state.value!!.shown.map { it.book.title })
        assertEquals(1, vm.state.value!!.total)
    }

    @Test
    fun searchMatchesEveryWordIgnoringAccents() = runTest {
        library()
        val vm = QuotesViewModel(quotes, books)
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        vm.setQuery("diafano queiros")
        assertEquals(listOf("A Relíquia"), vm.state.value!!.shown.map { it.book.title })
        assertEquals(2, vm.state.value!!.total)
        assertEquals("diafano queiros", vm.query.value)
    }

    @Test
    fun aMissingWordDropsTheQuote() = runTest {
        library()
        val vm = QuotesViewModel(quotes, books)
        backgroundScope.launch(mainDispatcher) { vm.state.collect {} }
        vm.setQuery("diafano dickens")
        assertEquals(emptyList(), vm.state.value!!.shown)
    }
}
