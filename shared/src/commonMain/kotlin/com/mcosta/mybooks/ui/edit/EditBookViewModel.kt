package com.mcosta.mybooks.ui.edit

import com.mcosta.mybooks.domain.Isbn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.lookup.failureReason
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Editable text fields of a book; numbers are kept as typed and parsed on save. */
data class BookForm(
    val title: String = "",
    val authors: String = "",
    val isbn: String = "",
    val publisher: String = "",
    val year: String = "",
    val pages: String = "",
    val coverUrl: String = "",
    val description: String = "",
    val status: ReadingStatus = ReadingStatus.TO_READ,
    val rating: Int? = null,
    val notes: String = "",
    /** Public review (shown in the form only while signed in to the community). */
    val review: String = "",
    val series: String = "",
    /** The place in the series, as written ("1", "2.5"). */
    val seriesNumber: String = "",
    /** The edition as printed, and who translated it. */
    val edition: String = "",
    val translator: String = "",
)

data class EditState(
    val form: BookForm = BookForm(),
    val loading: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val saving: Boolean = false,
    val savedId: Long? = null,
    /** The form as it was opened or looked up: what differs was typed or chosen here. */
    val start: BookForm = BookForm(),
    /** The Read book about to go back to Reading, asked about first: its finish date goes. */
    val readAgain: Book? = null,
) {
    /** Look up is offered once the ISBN field holds a complete, valid ISBN, and not while one is being looked up. */
    val canLookUp: Boolean get() = !loading && Isbn.normalize(form.isbn) != null

    /** Something was typed or chosen that leaving now would lose. */
    val changed: Boolean get() = savedId == null && !saving && form != start
}

/** Add a new book ([bookId] null, optionally pre-filled by looking up [isbn]) or edit an existing one. */
class EditBookViewModel(
    private val repo: BookRepository,
    private val bookId: Long?,
    isbn: String?,
    /** A new book goes at the end of this physical shelf once saved. */
    private val placeOnShelf: String? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(EditState())
    val state: StateFlow<EditState> = _state.asStateFlow()

    /** The stored book being edited; keeps fields the form doesn't show (dates). */
    private var original: Book? = null

    init {
        when {
            bookId != null -> viewModelScope.launch {
                val book = repo.getBook(bookId)
                original = book
                if (book != null) _state.update { it.copy(form = book.toForm(), start = book.toForm()) }
            }
            isbn != null -> lookup(isbn)
        }
    }

    private fun lookup(isbn: String) {
        _state.update { it.copy(form = it.form.copy(isbn = isbn), start = it.start.copy(isbn = isbn), loading = true) }
        viewModelScope.launch {
            val result = repo.lookup(isbn)
            _state.update { s ->
                when (result) {
                    is LookupResult.Found -> {
                        val found = result.book.toForm().copy(isbn = isbn)
                        s.copy(loading = false, form = found, start = found)
                    }
                    LookupResult.NotFound -> s.copy(loading = false, message = "Book not found. Enter the details manually.")
                    is LookupResult.NotFoundWithErrors -> s.copy(
                        loading = false,
                        message = "Book not found, and one book database couldn't be checked " +
                            "(${failureReason(result.cause)}). Enter the details manually.",
                    )
                    is LookupResult.Error -> s.copy(
                        loading = false,
                        message = "Couldn't reach the book databases (${failureReason(result.cause)}). " +
                            "Enter the details manually.",
                    )
                }
            }
        }
    }

    /** The last ISBN looked up from the field, so a redrawn field doesn't ask again. */
    private var filledFrom: String? = null

    /** An ISBN from the keypad (13 digits). */
    fun useIsbn(isbn: String) = isbnChanged(isbn)

    /**
     * The ISBN field changed (typed or from the keypad). Once it holds a complete, valid ISBN it's looked up, and what
     * the book databases know fills only the fields still empty, the title too (as on the website); nothing typed is
     * overwritten.
     */
    fun isbnChanged(text: String) {
        update { it.copy(isbn = text) }
        val isbn = Isbn.normalize(text) ?: return
        if (isbn == filledFrom) return
        lookUpBlanks(isbn)
    }

    /** Look up, beside the ISBN field: the ISBN in it is asked for again, even one already looked up. */
    fun lookUp() {
        if (!_state.value.canLookUp) return
        lookUpBlanks(Isbn.normalize(_state.value.form.isbn) ?: return)
    }

    private fun lookUpBlanks(isbn: String) {
        filledFrom = isbn
        _state.update { it.copy(loading = true, message = null) }
        viewModelScope.launch {
            val result = repo.lookup(isbn)
            _state.update { s ->
                if (result is LookupResult.Found) s.copy(loading = false, form = s.form.fillBlanks(result.book.toForm()))
                else s.copy(loading = false, message = "Book not found. Enter the details manually.")
            }
        }
    }

    fun update(transform: (BookForm) -> BookForm) {
        _state.update { it.copy(form = transform(it.form), error = null) }
    }

    fun setStatus(status: ReadingStatus) {
        val read = original?.takeIf { it.status == ReadingStatus.READ }
        if (status == ReadingStatus.READING && read != null && _state.value.form.status != status) _state.update { it.copy(readAgain = read) }
        else update { it.copy(status = status) }
    }

    fun startAgain() {
        update { it.copy(status = ReadingStatus.READING) }
        keepRead()
    }

    fun keepRead() = _state.update { it.copy(readAgain = null) }

    /** Onto a physical shelf: the book is in your hands, so To buy isn't offered. */
    val onShelf: Boolean get() = placeOnShelf != null

    /** A new book, added to [status] (To read, To buy or Read; as Read, with no read date). */
    fun add(status: ReadingStatus) {
        if (_state.value.saving || _state.value.savedId != null) return
        update { it.copy(status = status) }
        save(readUndated = true)
    }

    fun save() = save(readUndated = false)

    private fun save(readUndated: Boolean) {
        // Ignore repeat taps: a second insert would duplicate a book without an ISBN.
        if (_state.value.saving || _state.value.savedId != null) return
        _state.update { it.copy(saving = true) }
        val f = _state.value.form
        val base = original ?: Book(title = "")
        val book = base.copy(
            title = f.title,
            authors = f.authors.trim(),
            isbn = f.isbn.trim().ifEmpty { null },
            publisher = f.publisher.trim().ifEmpty { null },
            publishedYear = f.year.trim().toIntOrNull(),
            pageCount = f.pages.trim().toIntOrNull(),
            coverUrl = f.coverUrl.trim().ifEmpty { null },
            description = f.description.trim().ifEmpty { null },
            status = f.status,
            rating = f.rating,
            notes = f.notes,
            review = f.review,
            series = f.series.trim().ifEmpty { null },
            seriesNumber = f.seriesNumber.trim().ifEmpty { null },
            edition = f.edition.trim().ifEmpty { null },
            translator = f.translator.trim().ifEmpty { null },
        )
        viewModelScope.launch {
            // Only what the form changed is saved: a change synced in while it was open stays.
            val error = when (val r = repo.save(book, base = original, readUndated = readUndated)) {
                is SaveResult.Saved -> {
                    if (placeOnShelf != null && original == null) repo.placeAtEnd(r.id, placeOnShelf)
                    _state.update { it.copy(savedId = r.id, error = null, saving = false) }
                    return@launch
                }
                SaveResult.InvalidTitle -> "Title is required"
                SaveResult.DuplicateIsbn -> "This ISBN is already in your library"
                SaveResult.InvalidIsbn -> "Invalid ISBN"
                SaveResult.InvalidRating -> "Score must be from 1 to 5"
                SaveResult.InvalidReview -> "Review is too long (2000 characters max)"
            }
            _state.update { it.copy(error = error, saving = false) }
        }
    }
}

/** This form with its empty fields taken from [found] (a lookup); what was typed stays. */
private fun BookForm.fillBlanks(found: BookForm) = copy(
    title = title.ifBlank { found.title },
    authors = authors.ifBlank { found.authors },
    publisher = publisher.ifBlank { found.publisher },
    year = year.ifBlank { found.year },
    pages = pages.ifBlank { found.pages },
    coverUrl = coverUrl.ifBlank { found.coverUrl },
    description = description.ifBlank { found.description },
    series = series.ifBlank { found.series },
    seriesNumber = seriesNumber.ifBlank { found.seriesNumber },
    edition = edition.ifBlank { found.edition },
    translator = translator.ifBlank { found.translator },
)

private fun Book.toForm() = BookForm(
    title = title,
    authors = authors,
    isbn = isbn.orEmpty(),
    publisher = publisher.orEmpty(),
    year = publishedYear?.toString().orEmpty(),
    pages = pageCount?.toString().orEmpty(),
    coverUrl = coverUrl.orEmpty(),
    description = description.orEmpty(),
    status = status,
    rating = rating,
    notes = notes,
    review = review,
    series = series.orEmpty(),
    seriesNumber = seriesNumber.orEmpty(),
    edition = edition.orEmpty(),
    translator = translator.orEmpty(),
)
