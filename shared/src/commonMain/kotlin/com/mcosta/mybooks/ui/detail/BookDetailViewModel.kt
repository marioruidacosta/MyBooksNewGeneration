package com.mcosta.mybooks.ui.detail

import com.mcosta.mybooks.data.covers.CoverSuggestions
import com.mcosta.mybooks.data.covers.CoverSuggestion
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.UpNext
import com.mcosta.mybooks.data.MAX_REVIEW_LENGTH
import com.mcosta.mybooks.data.authors.AuthorInfo
import com.mcosta.mybooks.data.authors.AuthorInfoSource
import com.mcosta.mybooks.data.books.BookFacts
import com.mcosta.mybooks.data.books.BookFactsSource
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.BookFilter
import com.mcosta.mybooks.domain.Quote
import com.mcosta.mybooks.data.QuoteRepository
import com.mcosta.mybooks.data.ebooks.EbookRepository
import com.mcosta.mybooks.data.ebooks.EbookState
import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.domain.seriesOrder
import com.mcosta.mybooks.physical.isEbook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The header's author panel: [name] (blank without an author), their biography if found, the library's other books by them. */
data class AuthorPanel(
    val name: String,
    val info: AuthorInfo? = null,
    val otherBooks: List<Book> = emptyList(),
    val loading: Boolean = true,
)

/**
 * Book detail: status, rating and notes edits are saved immediately; the notes and review drafts are also
 * saved when the screen is left ([onCleared]) using [saveScope], which outlives the ViewModel.
 */
class BookDetailViewModel(
    private val repo: BookRepository,
    private val id: Long,
    private val saveScope: CoroutineScope,
    /** Author biographies for the header's third panel; null shows only the library's books by them. */
    private val authors: AuthorInfoSource? = null,
    /** The book's quotes; null shows none (tests that don't involve them). */
    private val quoteRepo: QuoteRepository? = null,
    /** The book's ebook file; null offers no Paper or Ebook choice (tests that don't involve it). */
    private val ebookRepo: EbookRepository? = null,
    /** What Wikidata knows about the work, under the header's details; null shows only the book's own details. */
    private val bookFacts: BookFactsSource? = null,
    /** Finds a cover for a book without one; null suggests none. */
    private val coverSuggestions: CoverSuggestions? = null,
    /** The books to read next; null offers no place there. */
    private val upNext: UpNext? = null,
) : ViewModel() {
    private val _coverSuggestion = MutableStateFlow<CoverSuggestion?>(null)
    /** A cover found for the book while it has none ([loadCoverSuggestion]); null when there is none. */
    val coverSuggestion: StateFlow<CoverSuggestion?> = _coverSuggestion.asStateFlow()
    private val _coverSuggestionError = MutableStateFlow<String?>(null)
    val coverSuggestionError: StateFlow<String?> = _coverSuggestionError.asStateFlow()
    private var coverAsked = false

    /** Looks once for a cover, when the book has an ISBN and no cover. */
    fun loadCoverSuggestion() {
        val source = coverSuggestions ?: return
        if (coverAsked) return
        coverAsked = true
        viewModelScope.launch {
            val book = repo.getBook(id)?.takeIf { it.coverUrl.isNullOrBlank() } ?: return@launch
            _coverSuggestion.value = source.suggest(book.isbn)
        }
    }

    /** Makes the suggested cover the book's (a reader's photo is copied to the phone first). */
    fun useSuggestedCover() {
        val source = coverSuggestions ?: return
        val suggestion = _coverSuggestion.value ?: return
        _coverSuggestionError.value = null
        viewModelScope.launch {
            val cover = source.coverFor(suggestion)
            if (cover == null) {
                _coverSuggestionError.value = "The cover couldn't be fetched. Try again later."
                return@launch
            }
            repo.setCover(id, cover)
            _coverSuggestion.value = null
        }
    }

    private val _facts = MutableStateFlow<BookFacts?>(null)
    /** The work's facts, loaded when the details are first shown ([loadFacts]). */
    val facts: StateFlow<BookFacts?> = _facts.asStateFlow()
    private var factsAsked = false

    /** Asks for the work's facts once, by the book's title and first author. */
    fun loadFacts() {
        val source = bookFacts ?: return
        if (factsAsked) return
        factsAsked = true
        viewModelScope.launch {
            val book = repo.getBook(id) ?: return@launch
            _facts.value = source.facts(book.title, book.authors)
        }
    }

    /** The book's ebook and whether its file is on this phone; null without one. */
    val ebook: StateFlow<EbookState?> = (ebookRepo?.observe(id) ?: flowOf(null))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Whether the book is an ebook; null until known. */
    val isEbook: StateFlow<Boolean?> =
        combine(repo.observeBook(id), ebookRepo?.observe(id) ?: flowOf(null)) { book, ebook ->
            book?.isEbook(if (ebook == null) emptySet() else setOf(id))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Whether the book can be changed between Paper and Ebook. */
    val canChoose: Boolean get() = ebookRepo != null

    /** A paper book from now on: its ebook goes, on every device. */
    fun choosePaper() {
        val repo = ebookRepo ?: return
        saveScope.launch { repo.choosePaper(id) }
    }

    /** An ebook from now on; [onTakenOff] gets the undo when that takes it off a shelf. */
    fun chooseEbook(onTakenOff: (undo: () -> Unit) -> Unit) {
        val ebooks = ebookRepo ?: return
        viewModelScope.launch {
            val shelf = repo.getBook(id)?.shelfId
            val undo = ebooks.chooseEbook(id)
            if (shelf != null) onTakenOff { saveScope.launch { undo() } }
        }
    }

    /** Deletes the ebook file; bookmarks and highlights stay. */
    fun removeEbook() {
        val repo = ebookRepo ?: return
        saveScope.launch { repo.remove(id) }
    }

    private val authorLoader = AuthorPanelLoader(repo, authors)
    /** The header's author panel, loaded when first shown ([loadAuthor]). */
    val author: StateFlow<AuthorPanel?> = authorLoader.panel

    /** Loads the author panel once: the library's other books by the first author, then their biography. */
    fun loadAuthor() {
        viewModelScope.launch {
            val book = repo.getBook(id) ?: return@launch
            authorLoader.load(book.authors) { it.id == id }
        }
    }

    private val _notesDraft = MutableStateFlow("")
    val notesDraft: StateFlow<String> = _notesDraft.asStateFlow()

    /** Stored notes the draft was last in sync with; null until the book has loaded. */
    private var syncedNotes: String? = null
    private val hasUnsavedNotes get() = syncedNotes != null && _notesDraft.value != syncedNotes

    private val _reviewDraft = MutableStateFlow("")
    /** The public review being typed (at most [MAX_REVIEW_LENGTH] characters). */
    val reviewDraft: StateFlow<String> = _reviewDraft.asStateFlow()
    private var syncedReview: String? = null
    private val hasUnsavedReview get() = syncedReview != null && _reviewDraft.value != syncedReview

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    val book: StateFlow<Book?> = repo.observeBook(id)
        .onEach { b ->
            // Follow notes changed elsewhere (e.g. the Edit screen) unless the user has unsaved typing.
            if (b != null && b.notes != syncedNotes) {
                if (!hasUnsavedNotes) _notesDraft.value = b.notes
                syncedNotes = b.notes
            }
            if (b != null && b.review != syncedReview) {
                if (!hasUnsavedReview) _reviewDraft.value = b.review
                syncedReview = b.review
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** "Don't share this book". */
    val shareExcluded: StateFlow<Boolean> = repo.observeShareExcluded(id).stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setShareExcluded(excluded: Boolean) {
        viewModelScope.launch { repo.setShareExcluded(id, excluded) }
    }

    /** The readings before the one the book holds, latest first. */
    val earlierReadings: StateFlow<List<Reading>> = repo.observeReadings(id).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Adds a reading, or changes [old] into [new]. */
    fun saveReading(old: Reading?, new: Reading) {
        viewModelScope.launch { if (old == null) repo.addReading(id, new) else repo.changeReading(id, old, new) }
    }

    /** Deletes a reading; [saveReading] with it puts it back (Undo). */
    fun deleteReading(reading: Reading) {
        viewModelScope.launch { repo.changeReading(id, reading, null) }
    }

    /** Whether the book has a place in Up next; null when it can't have one (it isn't in To read). */
    val inUpNext: StateFlow<Boolean?> =
        combine(repo.observeBook(id), upNext?.chosen ?: flowOf(null)) { book, chosen ->
            if (book?.status == ReadingStatus.TO_READ) chosen?.contains(id) else null
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Gives the book a place in Up next, or frees it; [onFull] when every place is taken. */
    fun changeUpNext(onFull: () -> Unit) {
        val list = upNext ?: return
        val chosen = inUpNext.value ?: return
        viewModelScope.launch { if (chosen) list.remove(id) else if (!list.add(id)) onFull() }
    }

    /**
     * Moves the book to [status]; a Read book's reading is kept with its earlier ones. [onChanged] gets the undo: leaving
     * Reading clears the page, the percentage and the start date. Nothing happens on the status it already has.
     */
    fun setStatus(status: ReadingStatus, onChanged: (undo: () -> Unit) -> Unit = {}) {
        val notes = takeUnsavedNotes()
        viewModelScope.launch {
            // One after the other: each writes the whole book. What "Finished!" adds then goes below the notes being
            // typed. Leaving the screen meanwhile loses neither.
            val before = withContext(NonCancellable) {
                if (notes != null) repo.setNotes(id, notes)
                repo.getBook(id).also { repo.setStatus(id, status) }
            }
            if (before != null && before.status != status) onChanged { viewModelScope.launch { repo.putBack(before) } }
        }
    }

    fun rate(rating: Int?) {
        viewModelScope.launch { repo.setRating(id, rating) }
    }

    /** Every tag in the library, most used first: offered when adding one. */
    val allTags: StateFlow<List<String>> = repo.observeTags().map { tags -> tags.map { it.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The books of this book's series in the library, in series order (this one included); empty without a series. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val seriesBooks: StateFlow<List<Book>> = book.map { it?.series }.distinctUntilChanged()
        .flatMapLatest { series ->
            if (series == null) flowOf(emptyList())
            else repo.observeBooks(null, "").map { all ->
                all.filter { BookFilter.Series(series).matches(it) }
                    .sortedWith(compareBy<Book> { seriesOrder(it.seriesNumber) }.thenBy { it.title.lowercase() })
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addTag(tag: String) {
        val b = book.value ?: return
        viewModelScope.launch { repo.setTags(id, b.tags + tag) }
    }

    fun removeTag(tag: String) {
        val b = book.value ?: return
        viewModelScope.launch { repo.setTags(id, b.tags.filterNot { it.equals(tag, ignoreCase = true) }) }
    }

    fun lend(person: String, date: Long) {
        viewModelScope.launch { repo.lend(id, person, date) }
    }

    fun returned() {
        viewModelScope.launch { repo.returned(id) }
    }

    /** The book's quotes in page order. */
    val quotes: StateFlow<List<Quote>> = (quoteRepo?.observe(id) ?: flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Saves a new quote; [page] as typed (blank or not a number means none). */
    fun addQuote(text: String, page: String) {
        val quotes = quoteRepo ?: return
        saveScope.launch { quotes.add(id, text, page.trim().toIntOrNull()) }
    }

    fun updateQuote(quote: Quote, text: String, page: String) {
        val quotes = quoteRepo ?: return
        saveScope.launch { quotes.update(quote.copy(text = text, page = page.trim().toIntOrNull())) }
    }

    /** Deletes a quote; [restoreQuote] with the same quote puts it back (Undo). */
    fun deleteQuote(quote: Quote) {
        val quotes = quoteRepo ?: return
        viewModelScope.launch { quotes.delete(quote.id) }
    }

    fun restoreQuote(quote: Quote) {
        val quotes = quoteRepo ?: return
        viewModelScope.launch { quotes.restore(quote) }
    }

    private val _progressError = MutableStateFlow<String?>(null)
    val progressError: StateFlow<String?> = _progressError.asStateFlow()

    private val _finishPrompt = MutableStateFlow(false)
    /** The progress just reached the end (the last page, or 100% and over): "Finished? Mark as Read". */
    val finishPrompt: StateFlow<Boolean> = _finishPrompt.asStateFlow()

    /** Updates reading progress from typed [input]: a page number, or a percentage when [byPages] is false. */
    fun updateProgress(input: String, byPages: Boolean) {
        val progress = parseProgress(input, byPages)
        _progressError.value = (progress as? ProgressInput.Invalid)?.message
        if (progress is ProgressInput.Invalid) return
        viewModelScope.launch {
            when (progress) {
                is ProgressInput.Page -> repo.setProgressPages(id, progress.page)
                is ProgressInput.Percent -> repo.setProgressPercent(id, progress.percent)
                is ProgressInput.Invalid -> Unit
            }
            val book = repo.getBook(id)
            if (book != null && book.status == ReadingStatus.READING && book.progressPercent == 100) _finishPrompt.value = true
        }
    }

    /** "Mark as Read": the read date is today, and the progress goes to the end. */
    fun markFinished() {
        _finishPrompt.value = false
        setStatus(ReadingStatus.READ)
    }

    fun dismissFinish() {
        _finishPrompt.value = false
    }

    fun setCover(coverRef: String) {
        viewModelScope.launch { repo.setCover(id, coverRef) }
    }

    fun setDateStarted(date: Long) {
        viewModelScope.launch { repo.setDateStarted(id, date) }
    }

    fun editNotes(text: String) {
        _notesDraft.value = text
    }

    fun saveNotes() {
        val draft = takeUnsavedNotes() ?: return
        saveScope.launch { repo.setNotes(id, draft) }
    }

    /** The notes typed since they were last saved, for the caller to save; null without any. */
    private fun takeUnsavedNotes(): String? {
        if (_deleted.value || !hasUnsavedNotes) return null
        return _notesDraft.value.also { syncedNotes = it }
    }

    fun editReview(text: String) {
        _reviewDraft.value = text.take(MAX_REVIEW_LENGTH)
    }

    fun saveReview() {
        if (_deleted.value || !hasUnsavedReview) return
        val draft = _reviewDraft.value
        syncedReview = draft
        saveScope.launch { repo.setReview(id, draft) }
    }

    /** Whether deleting the book also takes an ebook, bookmarks or highlights. */
    suspend fun hasReadingData(): Boolean = repo.hasReadingData(id)

    /** Closes the page and takes the book out of the lists; it is deleted when its Undo is over. What was typed is kept for Undo. False when it was deleted already (a second tap). */
    fun delete(): Boolean {
        if (_deleted.value) return false
        saveNotes()
        saveReview()
        repo.hide(id)
        _deleted.value = true
        return true
    }

    override fun onCleared() {
        saveNotes()
        saveReview()
    }
}
