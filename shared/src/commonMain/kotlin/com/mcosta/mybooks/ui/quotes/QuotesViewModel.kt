package com.mcosta.mybooks.ui.quotes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.QuoteRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Quote
import com.mcosta.mybooks.domain.searchKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** A quote with the book it is from. */
data class QuoteItem(val quote: Quote, val book: Book)

/** The quotes holding every word of [query] in their text, title or authors, case and accents aside; all for a blank one. */
fun matchQuotes(items: List<QuoteItem>, query: String): List<QuoteItem> {
    val words = searchKey(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return items
    return items.filter { (quote, book) ->
        val hay = searchKey("${quote.text} ${book.title} ${book.authors}")
        words.all { it in hay }
    }
}

/** [total] quotes in the library, of which [shown] match the search. */
data class QuotesState(val total: Int, val shown: List<QuoteItem>)

/** Every quote of the library with its book, newest first, and the search over them; null until loaded. */
class QuotesViewModel(quotes: QuoteRepository, books: BookRepository) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    fun setQuery(q: String) {
        _query.value = q
    }

    val state: StateFlow<QuotesState?> = combine(quotes.observeAll(), books.observeBooks(null, ""), _query) { all, library, q ->
        val byId = library.associateBy { it.id }
        // A quote whose book is gone (deleted, here or on another device) is not shown.
        val items = all.mapNotNull { quote -> byId[quote.bookId]?.let { QuoteItem(quote, it) } }
        QuotesState(items.size, matchQuotes(items, q))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
