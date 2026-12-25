package com.mcosta.mybooks.ui.shelfphoto

import com.mcosta.mybooks.ui.components.plainError
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.authors.catalogTitleKey
import com.mcosta.mybooks.data.authors.findInLibrary
import com.mcosta.mybooks.data.shelfphoto.placesOf
import com.mcosta.mybooks.data.shelfphoto.publisherOnSpine
import com.mcosta.mybooks.data.shelfphoto.spineMatches
import com.mcosta.mybooks.data.shelfphoto.spineQuery
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.physical.isEbook
import com.mcosta.mybooks.platform.SpineReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where adding books from a photo of a shelf has got to. */
sealed interface ShelfPhotoStage {
    data object Ready : ShelfPhotoStage
    data object Reading : ShelfPhotoStage
    /** Looking the spines up in the catalogues: [done] of [total]. */
    data class LookingUp(val done: Int, val total: Int) : ShelfPhotoStage
    /** The books found, to check before adding. */
    data object Review : ShelfPhotoStage
    data object Adding : ShelfPhotoStage
    /** [added] new books, and [placed] books put on the shelf (new or already owned). */
    data class Done(val added: Int, val placed: Int) : ShelfPhotoStage
    /** No spine could be read in the photo. */
    data object NothingRead : ShelfPhotoStage
    data class Failed(val message: String) : ShelfPhotoStage
}

/** A book recognised on a spine, the library's copy if it already has it, and whether it will be added (or placed). */
data class SpineRow(val spine: String, val book: AuthorBook, val owned: Book?, val selected: Boolean, val canSelect: Boolean, /** Yours, as an ebook: it goes on no shelf. */ val ebook: Boolean = false)

data class ShelfPhotoState(
    val stage: ShelfPhotoStage = ShelfPhotoStage.Ready,
    /** Left to right along the shelf. */
    val rows: List<SpineRow> = emptyList(),
    /** Spines read but not recognised as any book. */
    val notRecognised: Int = 0,
    /** The status new books get. */
    val status: ReadingStatus = ReadingStatus.TO_READ,
) {
    val chosen: Int get() = rows.count { it.selected }
}

/**
 * Adding books from a photo of a shelf: the spines are read on the phone, each looked up in the public catalogues and
 * kept only when the catalogue's title and author are on the spine, then checked by the person before anything is added.
 */
class ShelfPhotoViewModel(
    private val repo: BookRepository,
    private val search: suspend (String) -> List<AuthorBook>,
    private val reader: SpineReader,
    /** The physical shelf the books go on, left to right as in the photo; null to just add them. */
    private val shelfId: String? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ShelfPhotoState())
    val state: StateFlow<ShelfPhotoState> = _state.asStateFlow()

    val ontoShelf: Boolean get() = shelfId != null

    fun setStatus(status: ReadingStatus) = _state.update { it.copy(status = status) }

    fun toggle(index: Int) = _state.update { s ->
        s.copy(rows = s.rows.mapIndexed { i, r -> if (i == index && r.canSelect) r.copy(selected = !r.selected) else r })
    }

    /** Starts again with another photo. */
    fun reset() = _state.update { ShelfPhotoState(status = it.status) }

    fun photo(bytes: ByteArray) {
        _state.update { it.copy(stage = ShelfPhotoStage.Reading, rows = emptyList(), notRecognised = 0) }
        viewModelScope.launch {
            val spines = try {
                reader.read(bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(stage = ShelfPhotoStage.Failed(plainError(e, "Couldn't read the photo. Take another one."))) }
                return@launch
            }
            val places = placesOf(spines).map { place -> place.mapNotNull { s -> spineQuery(s.text)?.let { q -> s.text to q } } }.filter { it.isNotEmpty() }
            if (places.isEmpty()) {
                _state.update { it.copy(stage = ShelfPhotoStage.NothingRead) }
                return@launch
            }
            lookUp(places)
        }
    }

    private suspend fun lookUp(places: List<List<Pair<String, String>>>) {
        val library = repo.observeBooks(null, "").first()
        val ebookIds = if (shelfId == null) emptySet() else repo.observeEbookBookIds().first()
        fun isEbookHere(owned: Book?) = shelfId != null && owned?.isEbook(ebookIds) == true
        val rows = mutableListOf<SpineRow>()
        var notRecognised = 0
        var asked = 0
        var failed = 0
        for ((done, place) in places.withIndex()) {
            _state.update { it.copy(stage = ShelfPhotoStage.LookingUp(done, places.size)) }
            // A book already in the library is the copy on the shelf: matched there first, it is that edition, and the
            // catalogues (with their other editions and translations) aren't asked.
            val yours = place.firstNotNullOfOrNull { (text, _) -> library.filter { spineMatches(text, it.asCatalogue()) }.preferred(text) { it.publisher }?.let { text to it } }
            if (yours != null) {
                val (text, owned) = yours
                val book = owned.asCatalogue()
                if (rows.none { sameBook(it.book, book) }) {
                    val canSelect = shelfId != null && owned.shelfId != shelfId && !isEbookHere(owned)
                    rows += SpineRow(text, book, owned, selected = canSelect, canSelect = canSelect, ebook = isEbookHere(owned))
                }
                continue
            }
            var found: Pair<String, AuthorBook>? = null
            // The readings of one spine in turn (one of them is usually upside down), until one is recognised.
            for ((text, query) in place) {
                asked++
                val hits = try {
                    search(query)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                    continue
                }
                hits.filter { spineMatches(text, it) }.preferred(text) { it.publisher }?.let { found = text to it }
                if (found != null) break
            }
            val (text, book) = found ?: run { notRecognised++; null } ?: continue
            if (rows.any { sameBook(it.book, book) }) continue
            val owned = findInLibrary(book, library)
            // Owned already: nothing to add, unless it is to go on this shelf and isn't on it yet.
            val canSelect = owned == null || (shelfId != null && owned.shelfId != shelfId && !isEbookHere(owned))
            rows += SpineRow(text, book, owned, selected = canSelect, canSelect = canSelect, ebook = isEbookHere(owned))
        }
        if (asked > 0 && failed == asked) {
            _state.update { it.copy(stage = ShelfPhotoStage.Failed("The book catalogues couldn't be reached. Try again when you're online.")) }
            return
        }
        _state.update { it.copy(stage = ShelfPhotoStage.Review, rows = rows, notRecognised = notRecognised) }
    }

    /** Of the editions that match the spine, the first whose publisher is on it; otherwise the first (catalogues put Portuguese editions first). */
    private fun <T> List<T>.preferred(spine: String, publisher: (T) -> String?): T? =
        firstOrNull { publisherOnSpine(spine, publisher(it)) } ?: firstOrNull()

    private fun Book.asCatalogue() = AuthorBook(title, authors, publishedYear, publisher, isbn, coverUrl, description, pageCount)

    private fun sameBook(a: AuthorBook, b: AuthorBook) =
        catalogTitleKey(a.title) == catalogTitleKey(b.title) && authorKey(a.authors.substringBefore(',')) == authorKey(b.authors.substringBefore(','))

    /** Adds the chosen books and, from a shelf, puts them on it left to right after the books already there. */
    fun add() {
        val s = _state.value
        if (s.stage != ShelfPhotoStage.Review) return
        _state.update { it.copy(stage = ShelfPhotoStage.Adding) }
        viewModelScope.launch {
            var added = 0
            var placed = 0
            for (row in s.rows.filter { it.selected }) {
                val id = row.owned?.id ?: run {
                    val b = row.book
                    val book = Book(
                        title = b.title, authors = b.authors, isbn = b.isbn, publisher = b.publisher, publishedYear = b.year,
                        pageCount = b.pageCount, coverUrl = b.coverUrl, description = b.description, status = s.status,
                    )
                    // A catalogue's ISBN can be wrong: the book is still added, without it.
                    val saved = repo.save(book).let { if (it == SaveResult.InvalidIsbn) repo.save(book.copy(isbn = null)) else it }
                    (saved as? SaveResult.Saved)?.id?.also { added++ }
                } ?: continue
                shelfId?.let { shelf ->
                    repo.placeAtEnd(id, shelf)
                    placed++
                }
            }
            _state.update { it.copy(stage = ShelfPhotoStage.Done(added, placed)) }
        }
    }
}
