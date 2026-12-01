package com.mcosta.mybooks.physical

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium

/**
 * Whether a book is an ebook rather than a paper book: as chosen or, never chosen, when it has an ebook record
 * ([ebookIds]). Its shelf has no say: an ebook's leftover place is kept, in case it is changed to Paper, and not shown.
 */
fun Book.isEbook(ebookIds: Set<Long>): Boolean = if (medium == null) id in ebookIds else medium == BookMedium.EBOOK

/** The paper books: what shelves hold. */
fun List<Book>.paper(ebookIds: Set<Long>): List<Book> = filterNot { it.isEbook(ebookIds) }

/** What adding an ebook to a shelf says. */
const val IS_EBOOK = "This is an ebook. Change it to Paper on its page first."
