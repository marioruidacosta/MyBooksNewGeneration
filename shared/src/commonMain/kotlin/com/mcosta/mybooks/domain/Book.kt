package com.mcosta.mybooks.domain

import kotlinx.serialization.Serializable

/**
 * Stored by name, so declaration order is free (it's the order buttons show). WISHLIST is shown as
 * "To buy"; the name is kept so existing databases and backup files stay valid.
 */
@Serializable
enum class ReadingStatus { READING, TO_READ, READ, DID_NOT_FINISH, WISHLIST }

data class Book(
    val id: Long = 0,
    val isbn: String? = null,
    val title: String,
    val authors: String = "",
    val publisher: String? = null,
    val publishedYear: Int? = null,
    val pageCount: Int? = null,
    val coverUrl: String? = null,
    val description: String? = null,
    val status: ReadingStatus = ReadingStatus.TO_READ,
    val rating: Int? = null,
    val notes: String = "",
    val dateAdded: Long = 0,
    val dateRead: Long? = null,
    /** When reading started; set on first move to READING, kept when the book is finished. */
    val dateStarted: Long? = null,
    /** Reading progress as a page number, when entered by page. */
    val currentPage: Int? = null,
    /** Reading progress 0..100; computed from [currentPage] when the page count is known. */
    val progressPercent: Int? = null,
    /** Public review, shared with the community when sharing is on (Notes stay private). */
    val review: String = "",
    /** Your own labels ("classics", "gift from Ana"), in the order added; Goodreads shelves become tags. */
    val tags: List<String> = emptyList(),
    /** The series the book belongs to, and its place in it as written ("1", "2.5", "1-3"). */
    val series: String? = null,
    val seriesNumber: String? = null,
    /** Who has the book, and since when; null when it is at home. */
    val lentTo: String? = null,
    val lentOn: Long? = null,
    /** The physical shelf it sits on, and its order there; null when it has no place. Private: never shared. */
    val shelfId: String? = null,
    val shelfPosition: Double? = null,
    /** The edition as printed ("1ª ed", "3.ª edição"), and who translated it (names, comma-separated). */
    val edition: String? = null,
    val translator: String? = null,
    /** Paper or ebook, as chosen; null when never chosen (see `isEbook`). Private: never shared. */
    val medium: BookMedium? = null,
)

/** Paper or ebook, as chosen for a book. Stored and synced by name. */
enum class BookMedium { PAPER, EBOOK }

/**
 * Paper or ebook for two copies of a book becoming one. Nobody chose Paper for the copy that is an ebook (a Paper book
 * loses its ebook file), so it is an ebook if either is, Paper only when both were chosen Paper, else not chosen.
 */
fun combineMedium(a: BookMedium?, b: BookMedium?): BookMedium? = when {
    a == BookMedium.EBOOK || b == BookMedium.EBOOK -> BookMedium.EBOOK
    a == BookMedium.PAPER && b == BookMedium.PAPER -> BookMedium.PAPER
    else -> null
}
