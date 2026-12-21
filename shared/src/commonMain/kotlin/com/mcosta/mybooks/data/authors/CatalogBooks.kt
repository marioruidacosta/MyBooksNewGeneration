package com.mcosta.mybooks.data.authors

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Isbn
import com.mcosta.mybooks.domain.LibraryAuthors
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.domain.searchKey

/**
 * Catalogue books (e.g. from "More by …") opened on their own page. Navigation carries only a key, so the book
 * is kept here while the app runs; after the app is closed the key finds nothing and the page says so.
 */
class CatalogBooks {
    private val books = mutableMapOf<String, AuthorBook>()
    private var next = 0

    fun put(book: AuthorBook): String {
        val key = "c${next++}"
        books[key] = book
        return key
    }

    fun get(key: String): AuthorBook? = books[key]
}

/** "Ensaio sobre a Cegueira: romance" and "Ensaio Sobre a Cegueira" are the same book. */
fun catalogTitleKey(title: String): String = searchKey(title.substringBefore(':').trim())

/**
 * The library's copy of a catalogue book: same ISBN, or the same title (before any subtitle) by the same first author
 * (a lone surname being the library's one author with it, see [LibraryAuthors]).
 */
fun findInLibrary(book: AuthorBook, library: List<Book>): Book? =
    library.firstOrNull { book.isbn != null && it.isbn == book.isbn } ?: sameTitleInLibrary(book.title, book.authors, library)

/** The library's book with [title] (before any subtitle) by the first of [authors]: the same book, or another edition. */
fun sameTitleInLibrary(title: String, authors: String, library: List<Book>): Book? {
    val author = authorKey(LibraryAuthors(library).spelling(authors.substringBefore(',').trim()))
    val key = catalogTitleKey(title)
    return library.firstOrNull { catalogTitleKey(it.title) == key && authorKey(it.authors.substringBefore(',').trim()) == author }
}

/**
 * "Is it in the library?" for many books at once: the library's ISBNs and title-and-first-author keys are worked
 * out once (normalising every library book again for each candidate took seconds with a few thousand).
 */
class LibraryIndex(library: List<Book>) {
    /** As 13 digits: the website's book page keeps an ISBN as it was typed. */
    private val isbns = library.mapNotNull { b -> b.isbn?.let { Isbn.normalize(it) ?: it } }.toSet()
    private val authors = LibraryAuthors(library)
    private val titles = library.groupBy { key(it.title, it.authors) }

    /** Same ISBN, or the same title (before any subtitle) by the same first author, as [findInLibrary]. */
    fun contains(isbn: String?, title: String, authors: String): Boolean =
        (isbn != null && isbn in isbns) || key(title, authors) in titles

    fun contains(book: AuthorBook): Boolean = contains(book.isbn, book.title, book.authors)

    fun hasIsbn(isbn: String): Boolean = isbn in isbns

    /** The library's books with this title by this first author; none without an author (a title alone isn't a book). */
    fun copies(title: String, authors: String): List<Book> =
        if (authors.substringBefore(',').isBlank()) emptyList() else titles[key(title, authors)].orEmpty()

    private fun key(title: String, authors: String) =
        catalogTitleKey(title) + "|" + authorKey(this.authors.spelling(authors.substringBefore(',').trim()))
}
