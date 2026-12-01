package com.mcosta.mybooks.data.ebooks

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.EbookFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * A paper book has no ebook file: when a book is one by choice (made here, or on another device and synced), what this
 * phone keeps of its ebook goes ([forget]). It looks at the [files], as sync may have taken the record away already. A
 * book never chosen keeps its file. Each is looked at once, when it becomes a paper book.
 */
class PaperSweep(
    private val books: Flow<List<Book>>,
    private val files: EbookFiles,
    private val forget: suspend (Long) -> Unit,
) {
    suspend fun run() {
        var seen = emptySet<Long>()
        books.map { all -> all.filter { it.medium == BookMedium.PAPER }.mapTo(LinkedHashSet()) { it.id } as Set<Long> }
            .distinctUntilChanged()
            .collect { paper ->
                val fresh = paper - seen
                seen = paper
                for (id in fresh) {
                    if (EbookFormat.entries.none { files.exists(id, it) }) continue
                    try {
                        forget(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Looked at again at the next start.
                    }
                }
            }
    }
}
