package com.mcosta.mybooks.data

import com.mcosta.mybooks.data.covers.CoverKeeper
import com.mcosta.mybooks.data.covers.isUnreliableCover
import kotlin.coroutines.cancellation.CancellationException
import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.data.backup.BackupFormatException
import com.mcosta.mybooks.data.backup.BackupSerializer
import com.mcosta.mybooks.data.backup.Zip
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.BookDao
import com.mcosta.mybooks.data.db.BookEntity
import com.mcosta.mybooks.data.db.searchPattern
import com.mcosta.mybooks.data.db.toBook
import com.mcosta.mybooks.data.db.toEntity
import com.mcosta.mybooks.data.goodreads.GoodreadsCsv
import com.mcosta.mybooks.data.goodreads.GoodreadsFormatException
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.suggestions.HiddenSuggestions
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.IsbnQuery
import com.mcosta.mybooks.domain.LibraryAuthors
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.domain.combineMedium
import com.mcosta.mybooks.domain.isbnQuery
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Isbn
import com.mcosta.mybooks.domain.MAX_GOAL
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.latestFirst
import com.mcosta.mybooks.domain.withReadings
import com.mcosta.mybooks.domain.cleanTags
import com.mcosta.mybooks.domain.MAX_QUOTE_LENGTH
import com.mcosta.mybooks.domain.Quote
import com.mcosta.mybooks.data.db.QuoteDao
import com.mcosta.mybooks.data.db.EbookDao
import com.mcosta.mybooks.data.db.BookmarkDao
import com.mcosta.mybooks.data.ebooks.EbookFiles
import com.mcosta.mybooks.data.db.toEbook
import com.mcosta.mybooks.data.db.toBookmark
import com.mcosta.mybooks.domain.Bookmark
import com.mcosta.mybooks.domain.Ebook
import com.mcosta.mybooks.data.db.toQuote
import com.mcosta.mybooks.physical.BookcaseStore
import com.mcosta.mybooks.physical.endPosition
import com.mcosta.mybooks.physical.onShelf
import com.mcosta.mybooks.physical.positionBetween
import com.mcosta.mybooks.physical.renumbered
import com.mcosta.mybooks.share.ShareTracker
import com.mcosta.mybooks.sync.parseTimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    data object DuplicateIsbn : SaveResult
    data object InvalidTitle : SaveResult
    data object InvalidRating : SaveResult
    data object InvalidIsbn : SaveResult
    data object InvalidReview : SaveResult
}

/** The longest review the community server accepts. */
const val MAX_REVIEW_LENGTH = 2000

/** The longest private notes the account keeps (longer ones would be refused with the whole book). */
private const val MAX_NOTES_LENGTH = 20_000

/** The synced fields that change when a book is read further, begun, finished or stopped. */
private val MOVES = listOf("status", "current_page", "progress_percent")

data class ImportSummary(val added: Int, val updated: Int, val failed: Int)

/** A tag and how many books have it. */
data class TagCount(val name: String, val count: Int)

/** The longest series or borrower name kept. */
const val MAX_NAME_LENGTH = 100

/** The longest edition and translator texts kept (the server's limits). */
const val MAX_EDITION_LENGTH = 100
const val MAX_TRANSLATOR_LENGTH = 200

/** Single entry point for the UI to read and change the library. */
class BookRepository(
    private val dao: BookDao,
    private val lookupService: BookLookupService,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    /** Runs a block atomically; the app passes a Room write transaction. */
    private val transactionRunner: suspend (suspend () -> Unit) -> Unit = { it() },
    /** Cover photos taken in the app; null in tests that don't involve them. */
    private val coverStore: CoverStore? = null,
    /** Community sharing; null when the community isn't configured (and in most tests). */
    private val shareTracker: ShareTracker? = null,
    /** Reading challenges, kept in backups; null in tests that don't involve them. */
    private val challenges: ChallengeRepository? = null,
    /** Told when a book is marked as Read (to celebrate); null in tests that don't involve it. */
    private val events: ReadingEvents? = null,
    /** Suggestions marked "Not interested", kept in backups; null in tests that don't involve them. */
    private val hiddenSuggestions: HiddenSuggestions? = null,
    /** The physical library's bookcases, kept in backups; null in tests that don't involve them. */
    private val bookcases: BookcaseStore? = null,
    /** Quotes, removed with their book and kept in backups; null in tests that don't involve them. */
    private val quotes: QuoteDao? = null,
    /** Ebook files and bookmarks, removed with their book; null in tests that don't involve them. */
    private val ebooks: EbookDao? = null,
    private val bookmarks: BookmarkDao? = null,
    private val ebookFiles: EbookFiles? = null,
    /** Keeps unreliable cover links ([isUnreliableCover]) as own photos; null keeps the links. */
    private val coverKeeper: CoverKeeper? = null,
    /** Where a book just saved with such a link has its cover kept; null waits for the next [keepCovers]. */
    private val keeperScope: CoroutineScope? = null,
    /** The readings before each book's latest one; null keeps none (tests that don't involve them). */
    private val readings: BookReadings? = null,
) {
    private val keeping = Mutex()
    /** The books and links tried in this session (used only while [keeping]): a failed one waits for the next start. */
    private val tried = mutableSetOf<Pair<Long, String?>>()

    /**
     * Turns up to [limit] unreliable cover links, picked at random so every one gets its turn, into own photos.
     * Each link is tried once per session; a failed one waits for the next start.
     * Returns how many were kept. A call while another runs does nothing.
     */
    suspend fun keepCovers(limit: Int = 20): Int {
        if (coverKeeper == null || !keeping.tryLock()) return 0
        try {
            return allBooks().filter { isUnreliableCover(it.coverUrl) && (it.id to it.coverUrl) !in tried }.shuffled().take(limit).count { keep(it) }
        } finally {
            keeping.unlock()
        }
    }

    /** As [keepCovers], for the one book [id] whose cover was just set: at once, or right after the run going on. */
    private suspend fun keepCover(id: Long) = keeping.withLock {
        getBook(id)?.takeIf { isUnreliableCover(it.coverUrl) && (id to it.coverUrl) !in tried }?.let { keep(it) }
    }

    /** Makes [book]'s cover link its own photo; whether it worked. */
    private suspend fun keep(book: Book): Boolean {
        tried += book.id to book.coverUrl
        val link = book.coverUrl ?: return false
        val ref = try { coverKeeper?.keep(link) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } ?: return false
        // Read again: the book may have been edited meanwhile; only its cover changes.
        val current = getBook(book.id)
        if (current?.coverUrl == link && save(current.copy(coverUrl = ref), byHand = false) is SaveResult.Saved) return true
        coverStore?.delete(ref)
        return false
    }

    /** The books with [status] (all for null) matching [query]: by title or author, or by ISBN when it is one. */
    fun observeBooks(status: ReadingStatus?, query: String): Flow<List<Book>> {
        val isbn = (isbnQuery(query) as? IsbnQuery.Valid)?.isbn13
        val found = if (isbn == null) dao.observe(status, searchPattern(query)) else dao.observeByIsbn(status, isbn)
        return combine(found, leaving) { list, gone -> list.filter { it.id !in gone }.map { it.toBook() } }
    }

    /** Books deleted while Undo is still offered: out of every list, but kept whole until [delete]. */
    private val leaving = MutableStateFlow<Set<Long>>(emptySet())

    /** Takes a book out of every list while its Undo is offered; [unhide] brings it back, [delete] ends it. */
    fun hide(id: Long) = leaving.update { it + id }

    fun unhide(id: Long) = leaving.update { it - id }

    /** Whether deleting the book also takes an ebook, bookmarks or highlights: that is asked first. */
    suspend fun hasReadingData(id: Long): Boolean =
        getBook(id)?.medium == BookMedium.EBOOK || ebooks?.get(id) != null || bookmarks?.forBook(id).orEmpty().isNotEmpty()

    fun observeBook(id: Long): Flow<Book?> = dao.observeById(id).map { it?.toBook() }

    /** The book's readings before the one it holds itself (its latest, or the one going on), latest first. */
    fun observeReadings(id: Long): Flow<List<Reading>> = readings?.let { kept ->
        combine(dao.observeById(id), kept.all) { book, all -> book?.let { all[it.uuid] }.orEmpty() }
    } ?: flowOf(emptyList())

    /** Every book, and a Read copy of it for each earlier reading with a date: what challenges and statistics count. */
    fun observeEveryReading(): Flow<List<Book>> = readings?.let { kept ->
        combine(dao.observe(null, searchPattern("")), leaving, kept.all) { list, gone, all ->
            val here = list.filter { it.id !in gone }
            here.map { it.toBook() }.withReadings(here.filter { it.uuid in all }.associate { it.id to all.getValue(it.uuid) })
        }
    } ?: observeBooks(null, "")

    suspend fun getBook(id: Long): Book? = dao.getById(id)?.toBook()

    suspend fun bookCount(): Int = dao.getAll().size

    suspend fun allBooks(): List<Book> = dao.getAll().map { it.toBook() }

    suspend fun findByIsbn(isbn: String): Book? =
        Isbn.normalize(isbn)?.let { dao.findByIsbn(it)?.toBook() }

    /** A book without ISBN, matched on title and authors (ignoring case). */
    suspend fun findByTitleAndAuthors(title: String, authors: String): Book? =
        dao.findWithoutIsbn(title.trim(), authors.trim())?.toBook()

    suspend fun lookup(isbn: String): LookupResult = lookupService.lookup(isbn)

    /**
     * After a New book is added: its ISBN is looked up and the lookup fills what the book has empty (never an
     * overwrite), in the background ([fallback] when there is none). As the web's `addRelease`.
     */
    fun fillEmptyLater(id: Long, fallback: CoroutineScope) {
        (keeperScope ?: fallback).launch { fillEmptyFromLookup(id) }
    }

    private suspend fun fillEmptyFromLookup(id: Long) {
        val book = getBook(id) ?: return
        val isbn = book.isbn ?: return
        val found = (lookup(isbn) as? LookupResult.Found)?.book ?: return
        val filled = book.fillEmpty(found)
        if (filled != book) save(filled, base = book)
    }

    /**
     * Adds [book] (id 0) or stores it over the saved one. [base] is the book as the edit form loaded it: then only the
     * fields the user changed (book vs base) are applied, to the book as it is stored now, so a change that arrived
     * meanwhile (synced from another device) isn't reverted by a form opened before it.
     * [readUndated]: a new book saved as Read gets no read date (books added as Read were mostly read long ago, and
     * today's date would count them in this year).
     * Not [byHand] (a cover kept by itself), the change reaches the community only when the book is there already.
     */
    suspend fun save(book: Book, base: Book? = null, readUndated: Boolean = false, byHand: Boolean = true): SaveResult {
        val current = if (base != null && book.id != 0L) dao.getById(book.id)?.toBook() else null
        val wanted = if (current != null && base != null) current.withEdits(base, book) else book
        val validated = when (val v = validate(wanted)) {
            is Validation.Ok -> v.book
            is Validation.Invalid -> return v.result
        }
        if (validated.isbn != null) {
            val existing = dao.findByIsbn(validated.isbn)
            if (existing != null && existing.id != validated.id) return SaveResult.DuplicateIsbn
        }
        return if (validated.id == 0L) {
            val inserted = withStatusDates(
                validated.copy(authors = inLibrarySpelling(validated.authors), dateAdded = clock()),
                // As if it had been Read all along: no date is stamped.
                previous = if (readUndated) validated.status else null,
            )
            val id = dao.insert(inserted.toEntity())
            shareTracker?.changed(null, inserted.copy(id = id))
            if (isUnreliableCover(inserted.coverUrl)) keeperScope?.launch { keepCover(id) }
            SaveResult.Saved(id)
        } else {
            val stored = dao.getById(validated.id)
            val merged = validated.copy(dateAdded = stored?.dateAdded ?: validated.dateAdded)
            val dated = withStatusDates(merged, stored?.status)
            // Set back to Reading in the form (a save without [base], as Undo's, puts a book back as it was).
            val again = base != null && stored?.status == ReadingStatus.READ && dated.status == ReadingStatus.READING
            val updated = if (again) dated.startedAgain() else dated
            transactionRunner {
                dao.update(updated.toEntity())
                if (stored != null) keepReading(stored, updated)
            }
            shareTracker?.changed(stored?.toBook(), updated, byHand)
            if (stored != null && stored.coverUrl != merged.coverUrl) {
                coverStore?.delete(stored.coverUrl)
                if (isUnreliableCover(merged.coverUrl)) keeperScope?.launch { keepCover(merged.id) }
            }
            if (stored != null) announceIfFinished(stored.status, updated)
            SaveResult.Saved(validated.id)
        }
    }

    /**
     * [authors] ("A, B") with each name written as the library already writes that author: a book added from the
     * National Library as "Kang Han" joins the library's "Han Kang". Names the library doesn't have stay as they are.
     */
    private suspend fun inLibrarySpelling(authors: String): String {
        val names = authors.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) return authors
        val known = mutableMapOf<String, String>()
        val library = dao.getAll().map { it.toBook() }
        for (book in library) {
            for (name in book.authors.split(',').map { it.trim() }.filter { it.isNotEmpty() }) known.getOrPut(authorKey(name)) { name }
        }
        // The first is the author: a lone surname ("Dostoievski") is the library's one author with it.
        val libraryAuthors = LibraryAuthors(library)
        val spelled = names.mapIndexed { i, name -> known[authorKey(name)] ?: if (i == 0) libraryAuthors.spelling(name) else name }
        return if (spelled == names) authors else spelled.joinToString(", ")
    }

    suspend fun setStatus(id: Long, status: ReadingStatus) {
        val entity = dao.getById(id) ?: return
        val before = entity.status
        change(id, also = { keepReading(entity, it) }) { stored ->
            val dated = withStatusDates(stored.copy(status = status), stored.status)
            // A book marked Read has been read to the end: its last page, and 100%.
            if (status == ReadingStatus.READ && stored.status != ReadingStatus.READ) {
                dated.readToTheEnd()
            } else if (status == ReadingStatus.READING && stored.status == ReadingStatus.READ) {
                dated.startedAgain()
            } else {
                dated
            }
        }
        dao.getById(id)?.toBook()?.let { announceIfFinished(before, it) }
    }

    /** Finishes a book on [date], or on a day that isn't known (null). */
    suspend fun finish(id: Long, date: Long?) {
        val before = dao.getById(id)?.status ?: return
        modify(id) { stored ->
            withStatusDates(stored.copy(status = ReadingStatus.READ, dateRead = date), stored.status).copy(dateRead = date).readToTheEnd()
        }
        dao.getById(id)?.toBook()?.let { announceIfFinished(before, it) }
    }

    /** A book that is no longer Read: the reading it held goes to its earlier ones, so its dates aren't lost. */
    private suspend fun keepReading(before: BookEntity, after: Book) {
        if (before.status != ReadingStatus.READ || after.status == ReadingStatus.READ) return
        readings?.set(before.uuid, readings.of(before.uuid) + Reading(before.dateStarted, before.dateRead))
    }

    /**
     * Undo: puts a book whose status was just changed back as [before], dates and progress included, and takes back the
     * reading that change kept. Everything else changed since (a score, a note, a tag) stays.
     */
    suspend fun putBack(before: Book) {
        val entity = dao.getById(before.id) ?: return
        change(before.id, also = {
            if (entity.status != ReadingStatus.READ && before.status == ReadingStatus.READ) {
                readings?.set(entity.uuid, readings.of(entity.uuid) - Reading(before.dateStarted, before.dateRead))
            }
        }) {
            it.copy(
                status = before.status, dateStarted = before.dateStarted, dateRead = before.dateRead,
                currentPage = before.currentPage, progressPercent = before.progressPercent,
            )
        }
    }

    suspend fun addReading(id: Long, reading: Reading) = changeReadings(id) { it + reading }

    /** [old], one of the book's readings, becomes [new], or goes (null). A Read book keeps at least one. */
    suspend fun changeReading(id: Long, old: Reading, new: Reading?) = changeReadings(id) { all ->
        val at = all.indexOf(old)
        if (at < 0) all else all.take(at) + listOfNotNull(new) + all.drop(at + 1)
    }

    /** Changes the readings of a book as one list; a Read book itself holds the latest of them, whichever that is now. */
    private suspend fun changeReadings(id: Long, next: (List<Reading>) -> List<Reading>) {
        val entity = dao.getById(id) ?: return
        val read = entity.status == ReadingStatus.READ
        val own = Reading(entity.dateStarted, entity.dateRead)
        val now = listOfNotNull(own.takeIf { read }) + readings?.of(entity.uuid).orEmpty()
        val all = next(now).map { it.inOrder() }.latestFirst()
        if (!read) {
            readings?.set(entity.uuid, all)
            return
        }
        val latest = all.firstOrNull() ?: return
        change(id, also = { readings?.set(entity.uuid, all.drop(1)) }) { it.copy(dateStarted = latest.started, dateRead = latest.finished) }
    }

    /** Started and finished on one day, but with the later time first: finished when it was started. */
    private fun Reading.inOrder() = if (started != null && finished != null && started > finished) copy(started = finished) else this

    private fun Book.readToTheEnd(): Book = copy(currentPage = pageCount?.takeIf { it > 0 } ?: currentPage, progressPercent = 100)

    /** When the place reached in each book, or its status, last changed on any device (ms). */
    suspend fun lastMoved(): Map<Long, Long> = dao.getAll().associate { book ->
        val times = parseTimes(book.fieldTimes)
        book.id to (MOVES.mapNotNull { times[it] }.maxOrNull() ?: 0L)
    }

    /** A Read book being read again: from the beginning, today. */
    private fun Book.startedAgain(): Book = copy(dateStarted = clock(), currentPage = null, progressPercent = 0)

    /** A book that just became Read is worth celebrating (new, imported and restored books aren't). */
    private fun announceIfFinished(before: ReadingStatus, after: Book) {
        if (before != ReadingStatus.READ && after.status == ReadingStatus.READ) events?.bookFinished(after.id)
    }

    suspend fun setRating(id: Long, rating: Int?) {
        require(rating == null || rating in 1..5) { "rating must be 1..5 or null" }
        modify(id) { it.copy(rating = rating) }
    }

    suspend fun setNotes(id: Long, notes: String) = modify(id) { it.copy(notes = notes) }

    /** [more] below the notes already there, up to the length the account keeps; nothing when it's blank. */
    suspend fun addToNotes(id: Long, more: String) {
        val text = more.trim().ifEmpty { return }
        modify(id) { it.copy(notes = (if (it.notes.isBlank()) text else "${it.notes}\n\n$text").take(MAX_NOTES_LENGTH)) }
    }

    /** The public review (at most [MAX_REVIEW_LENGTH] characters). */
    suspend fun setReview(id: Long, review: String) {
        require(review.length <= MAX_REVIEW_LENGTH) { "review must be at most $MAX_REVIEW_LENGTH characters" }
        modify(id) { it.copy(review = review) }
    }

    /** Progress by page; the percentage follows from the page count when known (capped at 100). */
    suspend fun setProgressPages(id: Long, page: Int) {
        require(page >= 0) { "page must be >= 0" }
        modify(id) { book ->
            val percent = book.pageCount?.takeIf { it > 0 }?.let { minOf(100, page * 100 / it) }
            book.copy(currentPage = page, progressPercent = percent)
        }
    }

    /** Progress by percentage, for books without a page count or read as ebooks. */
    suspend fun setProgressPercent(id: Long, percent: Int) {
        require(percent in 0..100) { "percent must be 0..100" }
        modify(id) { it.copy(currentPage = null, progressPercent = percent) }
    }

    suspend fun setDateStarted(id: Long, date: Long) = modify(id) { it.copy(dateStarted = date) }

    /** The book's tags, tidied by [cleanTags]. */
    suspend fun setTags(id: Long, tags: List<String>) = modify(id) { it.copy(tags = cleanTags(tags)) }

    /** Lent to [person] on [date]; a blank name is ignored. */
    suspend fun lend(id: Long, person: String, date: Long) {
        val name = person.trim().takeIf { it.isNotEmpty() } ?: return
        modify(id) { it.copy(lentTo = name.take(MAX_NAME_LENGTH), lentOn = date) }
    }

    /** The lent book is back home. */
    suspend fun returned(id: Long) = modify(id) { it.copy(lentTo = null, lentOn = null) }

    /**
     * Paper or ebook, as chosen; null: not chosen. Files follow elsewhere ([com.mcosta.mybooks.data.ebooks.EbookRepository]).
     * The same choice again counts as a new one, newer than another device's in between: only a changed field is timed,
     * so it is let go first.
     */
    suspend fun setMedium(id: Long, medium: BookMedium?) = transactionRunner {
        if (medium != null && dao.getById(id)?.medium == medium) modify(id) { it.copy(medium = null) }
        modify(id) { it.copy(medium = medium) }
    }

    /** The book's quotes no longer point into an ebook (it went). */
    suspend fun clearQuotePlaces(id: Long) {
        quotes?.forBook(id)?.filter { it.position != null }?.forEach { quotes.update(it.copy(position = null)) }
    }

    /** When Paper or Ebook was last chosen for the book (ms); null when it wasn't, or where changes aren't timed. */
    suspend fun mediumChosenAt(id: Long): Long? = dao.getById(id)?.let { parseTimes(it.fieldTimes)["medium"] }

    // ---- the physical library ----

    /** The book's shelf and order there, written together; no shelf means no order. */
    suspend fun setPlace(id: Long, shelfId: String?, position: Double?) =
        modify(id) { it.copy(shelfId = shelfId, shelfPosition = position.takeIf { shelfId != null }) }

    private suspend fun shelfBooks(shelfId: String, without: Long): List<Book> =
        dao.getAll().map { it.toBook() }.onShelf(shelfId).filter { it.id != without }

    /** Whole positions for these books, in this order, writing only the ones that change. */
    private suspend fun renumber(shelfId: String, books: List<Book>) {
        for ((id, position) in renumbered(books)) {
            if (books.first { it.id == id }.let { it.shelfId != shelfId || it.shelfPosition != position }) {
                setPlace(id, shelfId, position)
            }
        }
    }

    /** After every book on the shelf. Books there with no order get one first, or this one would sort before them. */
    suspend fun placeAtEnd(id: Long, shelfId: String) = transactionRunner {
        var others = shelfBooks(shelfId, id)
        if (others.any { it.shelfPosition == null }) {
            renumber(shelfId, others)
            others = shelfBooks(shelfId, id)
        }
        setPlace(id, shelfId, endPosition(others))
    }

    /** Between two neighbours on the shelf: only this book changes, unless the shelf has to be renumbered. */
    suspend fun moveOnShelf(id: Long, shelfId: String, beforeId: Long?, afterId: Long?) = transactionRunner {
        val book = dao.getById(id)?.toBook() ?: return@transactionRunner
        val others = shelfBooks(shelfId, id)
        val before = others.firstOrNull { it.id == beforeId }
        val after = others.firstOrNull { it.id == afterId }
        val position = if (others.any { it.shelfPosition == null }) null else positionBetween(before?.shelfPosition, after?.shelfPosition)
        if (position != null) {
            setPlace(id, shelfId, position)
        } else {
            val index = when {
                after != null -> others.indexOf(after)
                before != null -> others.indexOf(before) + 1
                else -> others.size
            }
            renumber(shelfId, others.take(index) + book + others.drop(index))
        }
    }

    /** Takes every book off these shelves (To buy ones too); returns how many. */
    suspend fun clearPlaces(shelfIds: Set<String>): Int {
        var cleared = 0
        transactionRunner {
            for (book in dao.getAll().map { it.toBook() }) {
                if (book.shelfId in shelfIds) {
                    setPlace(book.id, null, null)
                    cleared++
                }
            }
        }
        return cleared
    }

    /** The books with an ebook: they don't count as waiting for a place on a shelf. */
    fun observeEbookBookIds(): Flow<Set<Long>> =
        ebooks?.observeBookIds()?.map { it.toSet() } ?: flowOf(emptySet())

    /** Every tag in the library with how many books have it, most used first, then A to Z. */
    fun observeTags(): Flow<List<TagCount>> = observeBooks(null, "").map { books ->
        books.flatMap { it.tags }.groupBy { it.lowercase() }
            .map { (_, same) -> TagCount(same.first(), same.size) }
            .sortedWith(compareByDescending<TagCount> { it.count }.thenBy { it.name.lowercase() })
    }

    /** Sets the cover (e.g. a new photo) and removes the previous cover photo, if any. */
    suspend fun setCover(id: Long, coverUrl: String?) {
        val old = dao.getById(id)?.coverUrl
        modify(id) { it.copy(coverUrl = coverUrl) }
        if (old != coverUrl) coverStore?.delete(old)
    }

    suspend fun delete(id: Long) {
        val entity = dao.getById(id)
        val book = entity?.toBook()
        dao.delete(id)
        quotes?.deleteForBook(id)
        ebooks?.get(id)?.let { ebookFiles?.delete(id, it.format) }
        ebooks?.delete(id)
        bookmarks?.deleteForBook(id)
        coverStore?.delete(book?.coverUrl)
        if (book != null) readings?.set(entity.uuid, emptyList())
        if (book != null) shareTracker?.deleted(book, entity.uuid)
        unhide(id)
    }

    /** Whether the book is excluded from sharing ("Don't share this book"). */
    fun observeShareExcluded(id: Long): Flow<Boolean> = shareTracker?.observeExcluded(id) ?: flowOf(false)

    suspend fun setShareExcluded(id: Long, excluded: Boolean) {
        val book = getBook(id) ?: return
        shareTracker?.setExcluded(book, excluded)
    }

    /** A .zip backup: library.json plus the cover photos taken in the app (covers/<name>). */
    suspend fun exportBackup(): ByteArray {
        val books = dao.getAll().map { it.toBook() }
        val photos = books.mapNotNull { it.coverUrl }.distinct().mapNotNull { ref ->
            val name = coverStore?.nameOf(ref) ?: return@mapNotNull null
            val bytes = coverStore.read(ref) ?: return@mapNotNull null
            (BACKUP_COVERS + name) to bytes
        }
        return Zip.write(listOf(BACKUP_LIBRARY to exportJson().encodeToByteArray()) + photos)
    }

    /** Restores a .zip backup (with cover photos) or an older plain .json backup. */
    suspend fun importBackup(bytes: ByteArray): ImportSummary {
        if (!Zip.isZip(bytes)) return importJson(bytes.decodeToString())
        val entries = Zip.read(bytes)
        val library = entries.firstOrNull { it.first == BACKUP_LIBRARY }?.second?.decodeToString()
            ?: throw BackupFormatException("Not a $APP_NAME backup file")
        BackupSerializer.decode(library) // validate before writing any photo
        for ((name, data) in entries) {
            val photo = name.removePrefix(BACKUP_COVERS)
            if (name.startsWith(BACKUP_COVERS) && CoverStore.isSafeName(photo)) coverStore?.put(photo, data)
        }
        return importJson(library)
    }

    /** The earlier readings of every book that has some, by its id here. */
    private suspend fun earlierReadings(): Map<Long, List<Reading>> =
        readings?.let { kept -> dao.getAll().associate { it.id to kept.of(it.uuid) }.filterValues { it.isNotEmpty() } }.orEmpty()

    suspend fun exportJson(): String = BackupSerializer.encode(
        dao.getAll().map { it.toBook() }, clock(), shares(), challenges?.all().orEmpty(), hiddenSuggestions?.keys?.value.orEmpty(),
        quotes?.getAll().orEmpty().map { it.toQuote() }.groupBy { it.bookId },
        ebooks?.getAll().orEmpty().associate { it.bookId to it.toEbook() },
        bookmarks?.getAll().orEmpty().map { it.toBookmark() }.groupBy { it.bookId },
        bookcases?.all().orEmpty(),
        earlierReadings(),
    )

    private suspend fun shares() = shareTracker?.exportShares() ?: emptyMap()

    /**
     * Merges a backup into the library: books whose ISBN is already present are updated, the rest
     * inserted. Invalid entries (and repeats of an ISBN within the file) are counted as failed.
     * Its reading challenges replace the same years' goals.
     * Throws [BackupFormatException] before writing anything if [json] is not a valid backup.
     */
    suspend fun importJson(json: String): ImportSummary {
        val books = BackupSerializer.decodeWithShares(json)
        val bookQuotes = BackupSerializer.decodeQuotes(json)
        val bookEbooks = BackupSerializer.decodeEbooks(json)
        val bookReadings = BackupSerializer.decodeReadings(json)
        val goals = BackupSerializer.decodeChallenges(json).filter { it.goal in 1..MAX_GOAL }
        val hidden = BackupSerializer.decodeHiddenSuggestions(json)
        var added = 0
        var updated = 0
        var failed = 0
        transactionRunner {
            val seenIsbns = mutableSetOf<String>()
            for ((index, entry) in books.withIndex()) {
                val (raw, share) = entry
                val book = (validate(raw.copy(id = 0)) as? Validation.Ok)?.book
                if (book == null || (book.isbn != null && !seenIsbns.add(book.isbn))) {
                    failed++
                    continue
                }
                // Books without ISBN match on title + authors, so restoring the same backup twice doesn't duplicate them.
                val existing = if (book.isbn != null) {
                    dao.findByIsbn(book.isbn)
                } else {
                    dao.findWithoutIsbn(book.title, book.authors.trim())
                }
                if (existing != null) {
                    // A backup that doesn't say where the book is leaves it where it is.
                    val placed = if (book.shelfId != null) book else book.copy(shelfId = existing.shelfId, shelfPosition = existing.shelfPosition)
                    // Paper or ebook as chosen here stays, whatever the backup says; its Paper alone chooses nothing.
                    val medium = existing.medium ?: combineMedium(null, book.medium)
                    val restored = withStatusDates(placed.copy(id = existing.id, medium = medium, dateAdded = existing.dateAdded), book.status)
                    dao.update(restored.toEntity())
                    restoreReadings(restored, existing, bookReadings.getOrNull(index))
                    if (share != null) shareTracker?.restored(existing.id, share)
                    restoreQuotes(existing.id, bookQuotes.getOrNull(index).orEmpty())
                    restoreEbook(existing.id, bookEbooks.getOrNull(index))
                    updated++
                } else {
                    val dateAdded = if (book.dateAdded > 0) book.dateAdded else clock()
                    val id = dao.insert(withStatusDates(book.copy(dateAdded = dateAdded), book.status).toEntity())
                    bookReadings.getOrNull(index)?.let { kept -> dao.getById(id)?.let { readings?.set(it.uuid, kept) } }
                    if (share != null) shareTracker?.restored(id, share)
                    restoreQuotes(id, bookQuotes.getOrNull(index).orEmpty())
                    restoreEbook(id, bookEbooks.getOrNull(index))
                    added++
                }
            }
        }
        for (goal in goals) challenges?.setGoal(goal.year, goal.goal)
        hiddenSuggestions?.addAll(hidden)
        for ((id, value) in BackupSerializer.decodeBookcases(json)) bookcases?.restore(id, value)
        return ImportSummary(added, updated, failed)
    }

    /**
     * A backup's ebook (without its file, so the book shows "Ebook file not on this phone") and bookmarks for book
     * [bookId]. An ebook the book already has keeps its own place; a bookmark already there is not added twice.
     */
    private suspend fun restoreEbook(bookId: Long, restored: Pair<Ebook?, List<Bookmark>>?) {
        val (ebook, marks) = restored ?: return
        if (ebook != null && ebooks != null && ebooks.get(bookId) == null) ebooks.upsert(ebook.copy(bookId = bookId).toEntity())
        val dao = bookmarks ?: return
        if (marks.isEmpty()) return
        val have = dao.forBook(bookId).map { it.position to it.label }.toMutableSet()
        for (m in marks) {
            if (have.add(m.position to m.label)) dao.insert(m.copy(id = 0, bookId = bookId).toEntity())
        }
    }

    /**
     * The earlier readings of [restored], as the backup has them. A backup from before they were kept has none to say
     * ([kept] null): the ones here stay, with the reading the book held when the backup has it as not Read.
     */
    private suspend fun restoreReadings(restored: Book, before: BookEntity, kept: List<Reading>?) {
        val store = readings ?: return
        if (kept != null) return store.set(before.uuid, kept)
        keepReading(before, restored)
        if (restored.status == ReadingStatus.READ) store.set(before.uuid, store.of(before.uuid) - Reading(restored.dateStarted, restored.dateRead))
    }

    /** A backup's quotes for book [bookId]; a quote the book already has (same text) is not added twice. */
    private suspend fun restoreQuotes(bookId: Long, restored: List<Quote>) {
        val dao = quotes ?: return
        if (restored.isEmpty()) return
        val have = dao.forBook(bookId).map { it.text }.toMutableSet()
        for (q in restored) {
            val text = q.text.trim().take(MAX_QUOTE_LENGTH).trim()
            if (text.isEmpty() || !have.add(text)) continue
            dao.insert(q.copy(id = 0, bookId = bookId, text = text, page = q.page?.takeIf { it > 0 }, dateAdded = q.dateAdded.takeIf { it > 0 } ?: clock()).toEntity())
        }
    }

    /** The library as a Goodreads CSV (for goodreads.com's import). */
    suspend fun exportGoodreads(): String = GoodreadsCsv.write(dao.getAll().map { it.toBook() })

    /**
     * Merges a Goodreads library export. A book already here (same ISBN, or same title and authors when it has
     * none) takes Goodreads' shelf (To read doesn't undo Did not finish, which Goodreads has no shelf for), date read, and its rating and review when Goodreads has them; other details
     * are only filled in where empty, so covers, notes and progress stay. Goodreads has no start dates and many
     * books have no read date: none are invented. Covers come afterwards ([findMissingCovers]). Like a backup
     * restore, nothing is posted to the community. Throws [GoodreadsFormatException] before
     * writing anything if [csv] is not a Goodreads export.
     */
    suspend fun importGoodreads(csv: String): ImportSummary {
        val books = GoodreadsCsv.read(csv)
        var added = 0
        var updated = 0
        var failed = 0
        transactionRunner {
            val seenIsbns = mutableSetOf<String>()
            for (raw in books) {
                val book = (validate(raw) as? Validation.Ok)?.book
                if (book == null || (book.isbn != null && !seenIsbns.add(book.isbn))) {
                    failed++
                    continue
                }
                val existing = (if (book.isbn != null) dao.findByIsbn(book.isbn) else null)
                    ?: dao.findWithoutIsbn(book.title, book.authors.trim())
                if (existing != null) {
                    val mine = existing.toBook()
                    val notStarted = book.status == ReadingStatus.TO_READ || book.status == ReadingStatus.WISHLIST
                    // Goodreads has one date per book: when it is one of the earlier readings here, it says nothing new.
                    val known = book.status == ReadingStatus.READ &&
                        readings?.of(existing.uuid).orEmpty().any { it.finished != null && sameDay(it.finished, book.dateRead) }
                    val status = if (known || notStarted && mine.status == ReadingStatus.DID_NOT_FINISH) mine.status else book.status
                    val merged = mine.copy(
                        status = status,
                        dateRead = if (known) mine.dateRead else book.dateRead ?: mine.dateRead,
                        rating = book.rating ?: mine.rating,
                        review = book.review.ifEmpty { mine.review },
                        isbn = mine.isbn ?: book.isbn,
                        authors = mine.authors.ifBlank { book.authors },
                        publisher = mine.publisher ?: book.publisher,
                        pageCount = mine.pageCount ?: book.pageCount,
                        publishedYear = mine.publishedYear ?: book.publishedYear,
                        notes = mine.notes.ifEmpty { book.notes },
                        // Shelves added on Goodreads join your tags; none are taken away.
                        tags = cleanTags(mine.tags + book.tags),
                        series = mine.series ?: book.series,
                        seriesNumber = if (mine.series != null) mine.seriesNumber else book.seriesNumber,
                    )
                    val dated = withStatusDates(merged, status)
                    dao.update(dated.toEntity())
                    keepReading(existing, dated)
                    updated++
                } else {
                    val dateAdded = if (book.dateAdded > 0) book.dateAdded else clock()
                    dao.insert(withStatusDates(book.copy(dateAdded = dateAdded), book.status).toEntity())
                    added++
                }
            }
        }
        return ImportSummary(added, updated, failed)
    }

    /**
     * Looks up a cover for every book with an ISBN and no cover, [parallel] books at a time (one at a time took
     * minutes), with the same sources as adding a book, asked at once; an empty
     * description and page count are filled in too. Like an import, this isn't posted to the community.
     * [onProgress] gets (books done, books to look up, covers found). Returns the covers found.
     */
    suspend fun findMissingCovers(
        parallel: Int = 8,
        onProgress: (done: Int, total: Int, found: Int) -> Unit = { _, _, _ -> },
    ): Int {
        val todo = dao.getAll().map { it.toBook() }.filter { it.isbn != null && it.coverUrl == null }.map { it.id }
        val slots = Semaphore(parallel)
        val writes = Mutex()
        var done = 0
        var found = 0
        onProgress(0, todo.size, 0)
        coroutineScope {
            for (id in todo) {
                launch {
                    slots.withPermit {
                        val isbn = dao.getById(id)?.toBook()?.takeIf { it.coverUrl == null }?.isbn
                        val match = isbn?.let { lookupService.lookupCover(it) }
                        writes.withLock {
                            // Read again: the book may have been edited or deleted during the lookup.
                            val book = dao.getById(id)?.toBook()
                            if (match?.coverUrl != null && book != null && book.coverUrl == null) {
                                val description = book.description ?: match.description
                                val pages = book.pageCount ?: match.pageCount
                                dao.update(book.copy(coverUrl = match.coverUrl, description = description, pageCount = pages).toEntity())
                                found++
                            }
                            done++
                            onProgress(done, todo.size, found)
                        }
                    }
                }
            }
        }
        return found
    }

    /**
     * Looks up and keeps a description for a book that has none (it needs an ISBN); returns whether one was
     * found. Like the cover search, this isn't posted to the community.
     */
    suspend fun fillDescription(id: Long): Boolean {
        val isbn = dao.getById(id)?.toBook()?.takeIf { it.description.isNullOrBlank() }?.isbn ?: return false
        val text = lookupService.lookupDescription(isbn) ?: return false
        // Read again: the book may have been edited or deleted during the lookup.
        val book = dao.getById(id)?.toBook()?.takeIf { it.description.isNullOrBlank() } ?: return false
        dao.update(book.copy(description = text).toEntity())
        return true
    }

    private fun sameDay(a: Long, b: Long?): Boolean {
        fun day(ms: Long) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault()).date
        return b != null && day(a) == day(b)
    }

    private suspend fun modify(id: Long, change: (Book) -> Book) = change(id, also = {}, change)

    /** Changes a book, and with it whatever [also] writes (its readings): both or neither. */
    private suspend fun change(id: Long, also: suspend (Book) -> Unit, change: (Book) -> Book) {
        val book = dao.getById(id)?.toBook() ?: return
        val changed = change(book)
        transactionRunner {
            dao.update(changed.toEntity())
            also(changed)
        }
        shareTracker?.changed(book, changed)
    }

    /**
     * Status rules: moving to Reading records a start date; moving to Read records a read date and keeps the
     * start date and progress as history; Did not finish keeps the start date and the place reached (none for a book
     * that was Read: where it stopped isn't known); To read / To buy mean "not started", so start date and progress are
     * cleared. Only a change from [previous] records today's date: a book that already had its status (restored,
     * imported, edited) keeps the dates it has, even none. A start date after the read date is dropped.
     */
    private fun withStatusDates(book: Book, previous: ReadingStatus? = null): Book = when (book.status) {
        ReadingStatus.READING ->
            book.copy(dateRead = null, dateStarted = book.dateStarted ?: clock().takeIf { previous != ReadingStatus.READING })
        ReadingStatus.READ -> {
            val read = book.dateRead ?: clock().takeIf { previous != ReadingStatus.READ }
            book.copy(dateRead = read, dateStarted = book.dateStarted?.takeIf { read == null || it <= read })
        }
        ReadingStatus.DID_NOT_FINISH ->
            if (previous == ReadingStatus.READ) book.copy(dateRead = null, currentPage = null, progressPercent = null)
            else book.copy(dateRead = null)
        ReadingStatus.TO_READ, ReadingStatus.WISHLIST ->
            book.copy(dateRead = null, dateStarted = null, currentPage = null, progressPercent = null)
    }

    /** This (stored) book with each field [edited] changed from [base]; every other field stays as stored. */
    private fun Book.withEdits(base: Book, edited: Book): Book {
        fun <T> pick(field: (Book) -> T): T = if (field(edited) != field(base)) field(edited) else field(this)
        // The place is one value: its two fields never come from different versions.
        val placeEdited = edited.shelfId != base.shelfId || edited.shelfPosition != base.shelfPosition
        return copy(
            shelfId = if (placeEdited) edited.shelfId else shelfId,
            shelfPosition = if (placeEdited) edited.shelfPosition else shelfPosition,
            isbn = pick { it.isbn },
            title = pick { it.title },
            authors = pick { it.authors },
            publisher = pick { it.publisher },
            publishedYear = pick { it.publishedYear },
            pageCount = pick { it.pageCount },
            coverUrl = pick { it.coverUrl },
            description = pick { it.description },
            status = pick { it.status },
            rating = pick { it.rating },
            notes = pick { it.notes },
            dateRead = pick { it.dateRead },
            dateStarted = pick { it.dateStarted },
            currentPage = pick { it.currentPage },
            progressPercent = pick { it.progressPercent },
            review = pick { it.review },
            tags = pick { it.tags },
            series = pick { it.series },
            seriesNumber = pick { it.seriesNumber },
            lentTo = pick { it.lentTo },
            lentOn = pick { it.lentOn },
            edition = pick { it.edition },
            translator = pick { it.translator },
            medium = pick { it.medium },
        )
    }

    private companion object {
        const val BACKUP_LIBRARY = "library.json"
        const val BACKUP_COVERS = "covers/"
    }

    internal sealed interface Validation {
        data class Ok(val book: Book) : Validation
        data class Invalid(val result: SaveResult) : Validation
    }

    /** Applies the library rules shared by [save] and backup import. */
    internal fun validate(book: Book): Validation {
        val title = book.title.trim()
        if (title.isEmpty()) return Validation.Invalid(SaveResult.InvalidTitle)
        if (book.rating != null && book.rating !in 1..5) return Validation.Invalid(SaveResult.InvalidRating)
        if (book.review.length > MAX_REVIEW_LENGTH) return Validation.Invalid(SaveResult.InvalidReview)
        val isbn = book.isbn?.takeIf { it.isNotBlank() }?.let {
            Isbn.normalize(it) ?: return Validation.Invalid(SaveResult.InvalidIsbn)
        }
        val series = book.series?.trim()?.take(MAX_NAME_LENGTH)?.takeIf { it.isNotEmpty() }
        val lentTo = book.lentTo?.trim()?.take(MAX_NAME_LENGTH)?.takeIf { it.isNotEmpty() }
        return Validation.Ok(
            book.copy(
                title = title,
                isbn = isbn,
                currentPage = book.currentPage?.takeIf { it >= 0 },
                progressPercent = book.progressPercent?.coerceIn(0, 100),
                tags = cleanTags(book.tags),
                series = series,
                // A number only means something within a series ("#2" of nothing is dropped).
                seriesNumber = book.seriesNumber?.trim()?.removePrefix("#")?.trim()?.take(10)?.takeIf { series != null && it.isNotEmpty() },
                lentTo = lentTo,
                lentOn = book.lentOn.takeIf { lentTo != null },
                edition = book.edition?.trim()?.take(MAX_EDITION_LENGTH)?.trim()?.takeIf { it.isNotEmpty() },
                translator = book.translator?.trim()?.take(MAX_TRANSLATOR_LENGTH)?.trim()?.takeIf { it.isNotEmpty() },
            )
        )
    }
}

/**
 * What a lookup can add to this book: only fields it has empty (never an overwrite), and no value over the server's
 * limit (the server refuses the whole book). As the web's `fillEmpty` with `isOverLimit`.
 */
internal fun Book.fillEmpty(found: Book): Book {
    fun String?.orFound(other: String?, max: Int): String? =
        this?.takeIf(String::isNotBlank) ?: other?.takeIf { it.isNotBlank() && it.length <= max }
    return copy(
        title = title.ifBlank { found.title.takeIf { it.length <= 300 } ?: title },
        isbn = isbn.orFound(found.isbn, 20),
        authors = authors.ifBlank { found.authors.takeIf { it.length <= 300 } ?: authors },
        publisher = publisher.orFound(found.publisher, Int.MAX_VALUE),
        publishedYear = publishedYear ?: found.publishedYear,
        pageCount = pageCount?.takeIf { it > 0 } ?: found.pageCount,
        coverUrl = coverUrl.orFound(found.coverUrl, 500),
        description = description.orFound(found.description, 20_000),
        edition = edition.orFound(found.edition, MAX_EDITION_LENGTH),
        translator = translator.orFound(found.translator, MAX_TRANSLATOR_LENGTH),
    )
}
