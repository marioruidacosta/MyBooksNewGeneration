package com.mcosta.mybooks.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Isbn
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** How many ISBNs are looked up at once (as the website). */
const val PASTE_CONCURRENCY = 4

enum class PasteState { WAITING, LOOKING, FOUND, IN_LIBRARY, NOT_FOUND, UNREACHED, INVALID, ADDED }

/** A pasted line: as typed, what became of it, and the book once found. */
data class PasteLine(val raw: String, val state: PasteState, val book: Book? = null)

data class PasteIsbnsState(
    val text: String = "",
    val lines: List<PasteLine> = emptyList(),
    val busy: Boolean = false,
    val adding: Boolean = false,
    val message: String? = null,
) {
    /** The books found and not in the library yet. */
    val toAdd: List<PasteLine> get() = lines.filter { it.state == PasteState.FOUND }
}

/** One ISBN per line, each looked up and shown; then the books found are added to To read, To buy or Read. As the website. */
class PasteIsbnsViewModel(private val repo: BookRepository) : ViewModel() {
    private val _state = MutableStateFlow(PasteIsbnsState())
    val state: StateFlow<PasteIsbnsState> = _state.asStateFlow()

    fun textChanged(text: String) = _state.update { it.copy(text = text) }

    fun lookUp() {
        if (_state.value.busy || _state.value.adding) return
        // One line per book: two spellings of one ISBN are the same line.
        val raws = _state.value.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { Isbn.normalize(it) ?: it }
        _state.update { s -> s.copy(lines = raws.map { PasteLine(it, PasteState.WAITING) }, busy = true, message = null) }
        viewModelScope.launch {
            val permits = Semaphore(PASTE_CONCURRENCY)
            raws.mapIndexed { i, raw -> launch { permits.withPermit { set(i, find(raw, onLooking = { set(i, PasteLine(raw, PasteState.LOOKING)) })) } } }
                .forEach { it.join() }
            _state.update { it.copy(busy = false) }
        }
    }

    private suspend fun find(raw: String, onLooking: () -> Unit): PasteLine {
        val isbn = Isbn.normalize(raw) ?: return PasteLine(raw, PasteState.INVALID)
        onLooking()
        repo.findByIsbn(isbn)?.let { return PasteLine(raw, PasteState.IN_LIBRARY, it) }
        return when (val r = repo.lookup(isbn)) {
            is LookupResult.Found -> PasteLine(raw, PasteState.FOUND, r.book.copy(id = 0, isbn = isbn))
            LookupResult.NotFound -> PasteLine(raw, PasteState.NOT_FOUND)
            is LookupResult.NotFoundWithErrors, is LookupResult.Error -> PasteLine(raw, PasteState.UNREACHED)
        }
    }

    private fun set(i: Int, line: PasteLine) = _state.update { s -> s.copy(lines = s.lines.mapIndexed { k, l -> if (k == i) line else l }) }

    /** Adds every book found and new to [status] (as Read, with no read date). */
    fun addAll(status: ReadingStatus) {
        val s = _state.value
        if (s.busy || s.adding || s.toAdd.isEmpty()) return
        _state.update { it.copy(adding = true) }
        viewModelScope.launch {
            var n = 0
            for ((i, line) in _state.value.lines.withIndex()) {
                val book = line.book?.takeIf { line.state == PasteState.FOUND } ?: continue
                when (val r = repo.save(book.copy(status = status), readUndated = true)) {
                    is SaveResult.Saved -> { n += 1; set(i, line.copy(state = PasteState.ADDED, book = book.copy(id = r.id))) }
                    SaveResult.DuplicateIsbn -> set(i, line.copy(state = PasteState.IN_LIBRARY))
                    else -> Unit
                }
            }
            _state.update { it.copy(adding = false, message = if (n == 1) "Added 1 book" else "Added $n books") }
        }
    }
}
