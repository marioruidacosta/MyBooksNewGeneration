package com.mcosta.mybooks.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.authors.catalogTitleKey
import com.mcosta.mybooks.data.authors.sameTitleInLibrary
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.lookup.failureReason
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.physical.isEbook
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What became of one scanned barcode. */
sealed interface ScanResult {
    data object Looking : ScanResult
    data class Added(val book: Book) : ScanResult
    /**
     * Added from a photo of its front cover (no ISBN), the photo as its cover. [match] is a catalogue book with the same
     * title and first author, offered with "Use details" (publisher, year, ISBN).
     */
    data class CoverAdded(val book: Book, val match: AuthorBook? = null) : ScanResult
    /** Found in a book database and not in the library: waits for a choice (without a pile, a scan never adds a book by itself). */
    data class Found(val book: Book) : ScanResult
    /** Left out with Skip. */
    data object Skipped : ScanResult
    /** Already in the library, this edition or another: nothing was added. */
    data class AlreadyHave(val book: Book) : ScanResult
    /** No book database knows it: it can be added by hand. */
    data object NotFound : ScanResult
    /** The book databases couldn't be reached. */
    data class Failed(val reason: String) : ScanResult
    /** Added, then taken back out with Undo. */
    data class Undone(val book: Book) : ScanResult
    /** Already in the library, now on the shelf being scanned; Undo puts it back as it was. */
    data class Placed(
        val book: Book,
        val previousShelf: String?,
        val previousPosition: Double?,
        val previousStatus: ReadingStatus,
    ) : ScanResult
    /** Already on the shelf being scanned: it stays where it is. */
    data class AlreadyOnShelf(val book: Book) : ScanResult
    /** An ebook of the library, scanned onto a shelf: left as it is (shelves hold paper books). */
    data class IsEbook(val book: Book) : ScanResult
}

data class ScanItem(val isbn: String, val result: ScanResult)

data class BatchScanState(
    /** Newest scan first. */
    val items: List<ScanItem> = emptyList(),
    /** What every new book scanned from now on is added as; null: each one waits for its own choice ("Ask me"). */
    val pile: ReadingStatus? = null,
) {
    /** The books added this time to [pile]. */
    val addedAsPile: Int get() = items.count { item ->
        val book = (item.result as? ScanResult.Added)?.book ?: (item.result as? ScanResult.CoverAdded)?.book
        book != null && book.status == pile
    }
    val added: Int get() = items.count { it.result is ScanResult.Added || it.result is ScanResult.CoverAdded }
    val placed: Int get() = items.count { it.result is ScanResult.Added || it.result is ScanResult.CoverAdded || it.result is ScanResult.Placed }
}

/**
 * Scanning several books in a row: each barcode is looked up, and a book not in the library waits for a choice (the
 * reader chooses), with Undo per book added. For a pile of books the reader can choose once ([setPile]): each new book is
 * then added by itself. One already in the library is handled at once.
 */
class BatchScanViewModel(
    private val repo: BookRepository,
    /** The physical shelf the books go on, left to right in the order scanned; null to just add them. */
    private val shelfId: String? = null,
    /** Stores a cover photo and gives its `cover:` reference (shrinking it first); null where covers can't be taken. */
    private val savePhoto: (suspend (ByteArray) -> String)? = null,
    /** The catalogue search (as the Add screen's), for a book added from its cover; null: none. */
    private val search: (suspend (String) -> List<AuthorBook>)? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(BatchScanState())
    val state: StateFlow<BatchScanState> = _state.asStateFlow()

    val scanningOntoShelf: Boolean get() = shelfId != null

    /**
     * One scan at a time onto a shelf, in order: a slow lookup must not swap two books. Without a shelf a pile's books are
     * looked up together but added one at a time: two editions of a book must not both be new.
     */
    private val inOrder = Mutex()

    init {
        // "Add by hand" opens another screen, which puts the book on this shelf: its row then says so.
        if (shelfId != null) viewModelScope.launch {
            repo.observeBooks(null, "").collect { books -> markAddedByHand(books, shelfId) }
        }
    }

    private fun markAddedByHand(books: List<Book>, shelf: String) {
        _state.update { s ->
            s.copy(
                items = s.items.map { item ->
                    if (item.result != ScanResult.NotFound) return@map item
                    val book = books.firstOrNull { it.isbn == item.isbn && it.shelfId == shelf } ?: return@map item
                    // Placed, not Added: Undo takes it off the shelf and keeps what was typed in.
                    item.copy(result = ScanResult.Placed(book, null, null, book.status))
                },
            )
        }
    }

    /** What every new book scanned from now on is added as; null: each one waits for its own choice. */
    fun setPile(status: ReadingStatus?) {
        _state.update { it.copy(pile = if (shelfId != null) status?.inHand() else status) }
    }

    /** A scanned ISBN; one already scanned this time is not looked up again (returns false), unless it was left out. */
    fun scanned(isbn: String): Boolean {
        val before = _state.value.items.firstOrNull { it.isbn == isbn }?.result
        if (before != null && before != ScanResult.Skipped && before !is ScanResult.Undone) return false
        _state.update { s -> s.copy(items = listOf(ScanItem(isbn, ScanResult.Looking)) + s.items.filter { it.isbn != isbn }) }
        startResolving(isbn)
        return true
    }

    /** Add the book found, to [status] (the reader's choice for it), onto a shelf at its end. */
    fun confirm(isbn: String, status: ReadingStatus = ReadingStatus.TO_READ) {
        val found = _state.value.items.firstOrNull { it.isbn == isbn }?.result as? ScanResult.Found ?: return
        set(isbn, ScanResult.Looking)
        viewModelScope.launch {
            val shelf = shelfId
            if (shelf == null) set(isbn, save(isbn, found.book.copy(status = status)))
            else inOrder.withLock { set(isbn, onShelf(save(isbn, found.book.copy(status = status.inHand())), shelf)) }
        }
    }

    /** Skip: the book found is left out. */
    fun skip(isbn: String) {
        if (_state.value.items.firstOrNull { it.isbn == isbn }?.result is ScanResult.Found) set(isbn, ScanResult.Skipped)
    }

    private fun startResolving(isbn: String) {
        // The choice as it is now, when the book is scanned: a slow lookup doesn't take a later one.
        val pile = _state.value.pile
        viewModelScope.launch { resolve(isbn, pile) }
    }

    private suspend fun resolve(isbn: String, pile: ReadingStatus?) {
        val shelf = shelfId
        if (shelf == null) {
            val found = find(isbn)
            set(isbn, if (pile == null) found else inOrder.withLock { addedTo(pile, isbn, found) })
        } else {
            inOrder.withLock { set(isbn, onShelf(addedTo(pile, isbn, find(isbn)), shelf)) }
        }
    }

    /** A new book [found], added as [pile]; without a pile it waits for its choice. */
    private suspend fun addedTo(pile: ReadingStatus?, isbn: String, found: ScanResult): ScanResult =
        if (pile != null && found is ScanResult.Found) save(isbn, found.book.copy(status = pile)) else found

    /** What was found, put at the end of [shelf]. A To buy book in your hands is now yours: it becomes To read. */
    private suspend fun onShelf(found: ScanResult, shelf: String): ScanResult = when (found) {
        is ScanResult.Added -> {
            repo.placeAtEnd(found.book.id, shelf)
            ScanResult.Added(repo.getBook(found.book.id) ?: found.book)
        }
        is ScanResult.CoverAdded -> {
            repo.placeAtEnd(found.book.id, shelf)
            ScanResult.CoverAdded(repo.getBook(found.book.id) ?: found.book)
        }
        is ScanResult.AlreadyHave -> {
            val book = found.book
            if (book.isEbook(repo.observeEbookBookIds().first())) {
                ScanResult.IsEbook(book)
            } else if (book.shelfId == shelf && book.status != ReadingStatus.WISHLIST) {
                ScanResult.AlreadyOnShelf(book)
            } else {
                if (book.status == ReadingStatus.WISHLIST) repo.setStatus(book.id, ReadingStatus.TO_READ)
                repo.placeAtEnd(book.id, shelf)
                ScanResult.Placed(repo.getBook(book.id) ?: book, book.shelfId, book.shelfPosition, book.status)
            }
        }
        else -> found
    }

    /** The library's copy (this edition or another), or the book looked up, waiting for a choice. */
    private suspend fun find(isbn: String): ScanResult {
        repo.findByIsbn(isbn)?.let { return ScanResult.AlreadyHave(it) }
        return when (val found = repo.lookup(isbn)) {
            is LookupResult.Found ->
                owned(found.book)?.let { ScanResult.AlreadyHave(it) } ?: ScanResult.Found(found.book.copy(id = 0, isbn = isbn))
            LookupResult.NotFound, is LookupResult.NotFoundWithErrors -> ScanResult.NotFound
            is LookupResult.Error -> ScanResult.Failed(failureReason(found.cause))
        }
    }

    /** A book onto a shelf is in your hands: To buy becomes To read. */
    private fun ReadingStatus.inHand() = if (this == ReadingStatus.WISHLIST) ReadingStatus.TO_READ else this

    /** The library's book with this title and first author: the same book, or another edition of it. */
    private suspend fun owned(book: Book): Book? = sameTitleInLibrary(book.title, book.authors, repo.observeBooks(null, "").first())

    // Added as Read: no read date (see BookRepository.save).
    private suspend fun save(isbn: String, book: Book): ScanResult {
        // Another edition may have been added while this one waited.
        owned(book)?.let { return ScanResult.AlreadyHave(it) }
        return when (val saved = repo.save(book, readUndated = true)) {
            is SaveResult.Saved -> repo.getBook(saved.id)?.let { ScanResult.Added(it) } ?: ScanResult.NotFound
            SaveResult.DuplicateIsbn -> repo.findByIsbn(isbn)?.let { ScanResult.AlreadyHave(it) } ?: ScanResult.NotFound
            else -> ScanResult.NotFound
        }
    }

    private var covers = 0

    /**
     * A book from a photo of its front cover, with the title and author the reader checked: saved without an ISBN and
     * with the photo as its cover (onto a shelf: at its end). One with the same title and first author already in the
     * library isn't added again. Returns the scan list's key for it.
     */
    fun addFromCover(title: String, authors: String, photo: ByteArray, status: ReadingStatus = ReadingStatus.TO_READ): String {
        val key = "cover-${++covers}"
        _state.update { it.copy(items = listOf(ScanItem(key, ScanResult.Looking)) + it.items) }
        viewModelScope.launch {
            val shelf = shelfId
            val added = if (shelf == null) fromCover(title.trim(), authors.trim(), photo, status)
            else inOrder.withLock { onShelf(fromCover(title.trim(), authors.trim(), photo, status.inHand()), shelf) }
            set(key, added)
            if (added is ScanResult.CoverAdded) {
                val match = catalogueMatch(added.book) ?: return@launch
                _state.update { s ->
                    s.copy(items = s.items.map { if (it.isbn == key && it.result == added) it.copy(result = added.copy(match = match)) else it })
                }
            }
        }
        return key
    }

    /** A catalogue book with the same title and first author that knows more (publisher, year or ISBN); a quiet check. */
    private suspend fun catalogueMatch(book: Book): AuthorBook? {
        val find = search ?: return null
        val title = catalogTitleKey(book.title)
        val author = authorKey(book.authors.substringBefore(',').trim())
        val found = runCatching { find("${book.title} ${book.authors.substringBefore(',').trim()}") }.getOrNull() ?: return null
        return found.firstOrNull {
            catalogTitleKey(it.title) == title && authorKey(it.authors.substringBefore(',').trim()) == author &&
                (it.publisher != null || it.year != null || it.isbn != null)
        }
    }

    /** "Use details": the catalogue book's publisher, year and ISBN on the book from the cover; its photo stays. */
    fun useDetails(key: String) {
        val result = _state.value.items.firstOrNull { it.isbn == key }?.result as? ScanResult.CoverAdded ?: return
        val match = result.match ?: return
        viewModelScope.launch {
            val book = repo.getBook(result.book.id) ?: return@launch
            val filled = book.copy(
                publisher = match.publisher ?: book.publisher,
                publishedYear = match.year ?: book.publishedYear,
                isbn = match.isbn ?: book.isbn,
            )
            // An ISBN the book can't take (another book of the library has it, or it doesn't check out) stays off it.
            if (repo.save(filled, base = book) !is SaveResult.Saved) repo.save(filled.copy(isbn = book.isbn), base = book)
            set(key, ScanResult.CoverAdded(repo.getBook(book.id) ?: filled))
        }
    }

    private suspend fun fromCover(title: String, authors: String, photo: ByteArray, status: ReadingStatus): ScanResult {
        owned(Book(title = title, authors = authors))?.let { return ScanResult.AlreadyHave(it) }
        val cover = savePhoto?.invoke(photo)
        return when (val saved = repo.save(Book(title = title, authors = authors, coverUrl = cover, status = status), readUndated = true)) {
            is SaveResult.Saved -> repo.getBook(saved.id)?.let { ScanResult.CoverAdded(it) } ?: ScanResult.NotFound
            else -> ScanResult.NotFound
        }
    }

    /** Takes an added book back out of the library. */
    fun undo(isbn: String) {
        val item = _state.value.items.firstOrNull { it.isbn == isbn } ?: return
        when (val result = item.result) {
            is ScanResult.Added -> takeOut(isbn, result.book)
            is ScanResult.CoverAdded -> takeOut(isbn, result.book)
            is ScanResult.Placed -> {
                set(isbn, ScanResult.Undone(result.book))
                viewModelScope.launch {
                    if (result.book.status != result.previousStatus) repo.setStatus(result.book.id, result.previousStatus)
                    repo.setPlace(result.book.id, result.previousShelf, result.previousPosition)
                }
            }
            else -> Unit
        }
    }

    private fun takeOut(key: String, book: Book) {
        set(key, ScanResult.Undone(book))
        viewModelScope.launch { repo.delete(book.id) }
    }

    /** Looks a barcode up again (after the book databases couldn't be reached). */
    fun retry(isbn: String) {
        val item = _state.value.items.firstOrNull { it.isbn == isbn } ?: return
        if (item.result !is ScanResult.Failed) return
        set(isbn, ScanResult.Looking)
        startResolving(isbn)
    }

    private fun set(isbn: String, result: ScanResult) {
        _state.update { s -> s.copy(items = s.items.map { if (it.isbn == isbn) it.copy(result = result) else it }) }
    }
}
