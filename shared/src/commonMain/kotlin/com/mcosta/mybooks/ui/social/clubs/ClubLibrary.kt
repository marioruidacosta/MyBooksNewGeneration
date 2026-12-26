package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.authors.sameTitleInLibrary
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.ClubsService
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.FeedBook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** What a club needs from the reader's own library: their progress is read from it, on the server. */
interface ClubLibrary {
    /** Sends what changed here to the server, and returns when that's done. */
    suspend fun sync()
    suspend fun books(): List<Book>

    /** The id the server knows this book by. */
    suspend fun uuidOf(id: Long): String?

    /** The id of the copy already there, or of the one saved now as To read; null when it can't be saved. */
    suspend fun add(book: FeedBook): Long?
}

/** The library open on this device. */
class DeviceClubLibrary(
    private val repository: BookRepository,
    private val uuid: suspend (Long) -> String?,
    private val syncNow: suspend () -> Unit,
) : ClubLibrary {
    override suspend fun sync() = syncNow()

    override suspend fun books(): List<Book> = repository.observeBooks(null, "").first()

    override suspend fun uuidOf(id: Long): String? = uuid(id)

    override suspend fun add(book: FeedBook): Long? {
        books().copyOf(book)?.let { return it.id }
        val saved = repository.save(
            Book(
                isbn = book.isbn, title = book.title, authors = book.authors, coverUrl = book.coverUrl,
                pageCount = book.pages, description = book.blurb, status = ReadingStatus.TO_READ,
            ),
        )
        return (saved as? SaveResult.Saved)?.id
    }
}

/** This library's copy of [book]: the same ISBN, or the same title (before any subtitle) by the same first author. */
private fun List<Book>.copyOf(book: FeedBook): Book? =
    firstOrNull { book.isbn != null && it.isbn == book.isbn } ?: sameTitleInLibrary(book.title, book.authors, this)

private val SAVE_WAIT = 5.seconds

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

/**
 * The club's page, with my latest progress. Looking at it is what opens the current book for me, so members see my
 * progress from then on, read from my library's copy. A copy the server has linked stays: this device may be behind.
 */
internal suspend fun openClub(clubs: ClubsService, library: ClubLibrary, id: Long): Club {
    save(library)
    val club = clubs.page(id)
    val current = club.current ?: return club
    if (current.copy != null) return club
    val copy = library.books().copyOf(current.book)?.let { library.uuidOf(it.id) }
    if (current.opened && copy == null) return club
    try {
        clubs.openBook(current.id, copy)
    } catch (e: SocialException) {
        // The server doesn't have this copy yet; it is linked the next time.
        if (copy == null || e.kind != SocialException.Kind.REJECTED) throw e
        if (current.opened) return club
        clubs.openBook(current.id, null)
    }
    return clubs.page(id)
}

/** Makes [copy] (its uuid) the one the club reads my progress from. */
internal suspend fun linkCopy(clubs: ClubsService, library: ClubLibrary, clubBook: Long, copy: String) {
    save(library)
    clubs.openBook(clubBook, copy)
}
