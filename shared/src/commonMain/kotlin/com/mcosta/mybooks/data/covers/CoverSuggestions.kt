package com.mcosta.mybooks.data.covers

import com.mcosta.mybooks.domain.Isbn
import kotlinx.coroutines.CancellationException

/** A cover found for a book without one: a photo another reader shared, or a book catalogue's. */
data class CoverSuggestion(val kind: Kind, val url: String) {
    enum class Kind { READER, CATALOGUE }
}

/** Finds a cover for a book without one, as the website does, and makes it the book's. */
class CoverSuggestions(
    /** The link of a photo another reader shared for this ISBN-13; null when none. */
    private val readerCover: suspend (String) -> String?,
    /** A book catalogue's cover link for this ISBN-13; null when none. */
    private val catalogueCover: suspend (String) -> String?,
    /** The picture at a link; null when it can't be fetched. */
    private val download: suspend (String) -> ByteArray?,
    /** Keeps a picture as a cover photo on the phone; returns its cover reference. */
    private val savePhoto: (ByteArray) -> String,
) {
    /** The cover to suggest for a book with [isbn]: a reader's shared photo first, otherwise a catalogue's; null if none. */
    suspend fun suggest(isbn: String?): CoverSuggestion? {
        val isbn13 = isbn?.let(Isbn::normalize) ?: return null
        quietly { readerCover(isbn13) }?.takeIf { it.startsWith("https://") }?.let { return CoverSuggestion(CoverSuggestion.Kind.READER, it) }
        return quietly { catalogueCover(isbn13) }?.takeIf { it.startsWith("https://") }?.let { CoverSuggestion(CoverSuggestion.Kind.CATALOGUE, it) }
    }

    /**
     * The cover to set for [s]: a catalogue's link as it is; a reader's photo copied as the book's own photo, so it stays
     * when they stop sharing the book (null when it can't be fetched).
     */
    suspend fun coverFor(s: CoverSuggestion): String? = when (s.kind) {
        CoverSuggestion.Kind.CATALOGUE -> s.url
        CoverSuggestion.Kind.READER -> quietly { download(s.url) }?.let(savePhoto)
    }

    /** A source that fails is as one that has nothing: the other may still. */
    private suspend fun <T> quietly(ask: suspend () -> T?): T? = try {
        ask()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
