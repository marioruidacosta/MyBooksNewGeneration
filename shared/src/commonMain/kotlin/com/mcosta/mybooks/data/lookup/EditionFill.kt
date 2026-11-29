package com.mcosta.mybooks.data.lookup

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.domain.Book
import kotlinx.coroutines.CancellationException

/**
 * Fills, once per library, the empty edition and translator of its books from PORBASE ([lookup]: the National
 * Library's UNIMARC record). Books added later get them from their lookup instead. One request at a time; a value the
 * book has is never replaced. The library is marked done only when every request was answered: when PORBASE can't be
 * reached, the run stops and the next start tries again.
 */
class EditionFill(
    private val books: suspend () -> List<Book>,
    private val lookup: suspend (isbn: String) -> BnpEdition?,
    /** Saves the filled book over the one read ([BookRepository.save] with a base, so only these fields change). */
    private val save: suspend (book: Book, base: Book) -> Unit,
    private val prefs: Preferences,
) {
    suspend fun run() {
        if (prefs.get(DONE) != null) return
        for (book in books()) {
            val isbn = book.isbn ?: continue
            if (!book.edition.isNullOrBlank() && !book.translator.isNullOrBlank()) continue
            val found = try {
                lookup(isbn)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return
            } ?: continue
            val filled = book.copy(
                edition = book.edition?.takeIf { it.isNotBlank() } ?: found.edition,
                translator = book.translator?.takeIf { it.isNotBlank() } ?: found.translator,
            )
            if (filled != book) save(filled, book)
        }
        prefs.set(DONE, "done")
    }

    companion object {
        const val DONE = "editionFill.done"
    }
}
