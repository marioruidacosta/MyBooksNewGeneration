package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.authors.LibraryIndex
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Isbn
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.share.ClubGone
import com.mcosta.mybooks.share.ClubPhotos
import com.mcosta.mybooks.social.ClubsService
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.Reading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** What a club needs from the reader's own library: their progress is read from it, on the server. */
interface ClubLibrary : ClubPhotos {
    /** Sends what changed here to the server, and returns when that's done. */
    suspend fun sync()
    suspend fun books(): List<Book>

    /** The id the server knows this book by. */
    suspend fun uuidOf(id: Long): String?

    /** The book the server knows by [uuid]; null when this device doesn't have it. */
    suspend fun copyOf(uuid: String): Book?

    /** The id of the copy already there, or of the one saved now with [status]; null when it can't be saved. */
    suspend fun add(book: FeedBook, status: ReadingStatus): Long?
}

/** The library open on this device. */
class DeviceClubLibrary(
    private val repository: BookRepository,
    private val uuid: suspend (Long) -> String?,
    private val byUuid: suspend (String) -> Book?,
    private val syncNow: suspend () -> Unit,
    /** Null for a library that shares nothing. */
    private val photos: ClubPhotos?,
) : ClubLibrary {
    override suspend fun sync() = syncNow()

    override suspend fun books(): List<Book> = repository.observeBooks(null, "").first()

    override suspend fun uuidOf(id: Long): String? = uuid(id)

    override suspend fun copyOf(uuid: String): Book? = byUuid(uuid)

    override suspend fun add(book: FeedBook, status: ReadingStatus): Long? {
        books().clubCopy(book)?.let { return it.id }
        val saved = repository.save(
            Book(
                isbn = book.isbn, title = book.title, authors = book.authors, coverUrl = book.coverUrl,
                pageCount = book.pages, description = book.blurb, status = status,
            ),
        )
        return (saved as? SaveResult.Saved)?.id
    }

    /** A slow upload doesn't hold the book back: it goes without its cover then. */
    override suspend fun coverCopy(id: Long): String? = withTimeoutOrNull(COVER_WAIT) { photos?.coverCopy(id) }

    override suspend fun holdsCoverBack(id: Long): Boolean = photos?.holdsCoverBack(id) == true

    override suspend fun privateCoverCopy(id: Long, club: Long): String? = withTimeoutOrNull(COVER_WAIT) { photos?.privateCoverCopy(id, club) }

    override suspend fun tidyCovers(account: String, gone: ClubGone) = photos?.tidyCovers(account, gone) ?: Unit
}

/** What follows the colon of a title, which can be a subtitle or name a volume. */
private fun subtitleKey(title: String) = searchKey(title.substringAfter(':', "").trim())

/**
 * This library's copy of the club's [book]: the same ISBN, or the same title by the same first author. Members see the
 * progress of what is found here, so it is never another volume: of the titles that differ after the colon, only one
 * without a subtitle can still be the same book, and only when there is no doubt which.
 */
internal fun List<Book>.clubCopy(book: FeedBook): Book? {
    firstOrNull { mine -> book.isbn != null && mine.isbn?.let { Isbn.normalize(it) ?: it } == book.isbn }?.let { return it }
    val copies = LibraryIndex(this).copies(book.title, book.authors)
    val subtitle = subtitleKey(book.title)
    return copies.firstOrNull { subtitleKey(it.title) == subtitle }
        ?: copies.filter { subtitle.isEmpty() || subtitleKey(it.title).isEmpty() }.singleOrNull()
}

private val SAVE_WAIT = 5.seconds
private val COVER_WAIT = 15.seconds

/** Waits for the library to reach the server, but never long: a slow or failed save must not keep the club closed. */
private suspend fun save(library: ClubLibrary) {
    withTimeoutOrNull(SAVE_WAIT) {
        try {
            library.sync()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The club opens with what the server has.
        }
    }
}

/** Opens a book for me, with my library's copy when there is one. False when there was nothing to do. */
private suspend fun openReading(clubs: ClubsService, library: ClubLibrary, reading: Reading): Boolean {
    if (reading.copy != null) return false
    return openWith(clubs, reading, library.books().clubCopy(reading.book)?.let { library.uuidOf(it.id) })
}

private suspend fun openWith(clubs: ClubsService, reading: Reading, copy: String?): Boolean {
    if (reading.opened && copy == null) return false
    try {
        clubs.openBook(reading.id, copy)
    } catch (e: SocialException) {
        // Put off or finished just now, or the club itself is gone: the page tells which, asked for again.
        if (e.kind == SocialException.Kind.NOT_AVAILABLE) return true
        // The server doesn't have this copy yet; it is linked the next time.
        if (copy == null || e.kind != SocialException.Kind.REJECTED) throw e
        if (reading.opened) return false
        return openWith(clubs, reading, null)
    }
    return true
}

/**
 * The club's page, with my latest progress. Looking at it is what opens its books for me, so members see my progress
 * from then on, read from my library's copies. A copy the server has linked stays: this device may be behind.
 */
internal suspend fun openClub(clubs: ClubsService, library: ClubLibrary, id: Long): Club {
    save(library)
    val club = clubs.page(id)
    val opened = coroutineScope { club.readings.map { async { openReading(clubs, library, it) } }.awaitAll() }
    return if (true in opened) clubs.page(id) else club
}

/** By the club's page: which of my books it shows without my photo, or not at all. */
internal fun Club.lacks(): ClubGone {
    val covers = (readings.map { it.book } + suggestions.map { it.book } + earlier.map { it.book }).mapNotNull { it.coverUrl }
    return { club, uuid -> club == id && covers.none { it.endsWith("/$uuid.jpg") } }
}

/** Makes [copy] (its uuid) the one the club reads my progress from. */
internal suspend fun linkCopy(clubs: ClubsService, library: ClubLibrary, clubBook: Long, copy: String) {
    save(library)
    clubs.openBook(clubBook, copy)
}
