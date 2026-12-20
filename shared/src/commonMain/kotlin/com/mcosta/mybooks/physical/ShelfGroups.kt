package com.mcosta.mybooks.physical

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.searchKey
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** How a shelf's books are split: kept in their place on the shelf, or by author letter, year read or month added. */
enum class ShelfDivider(val label: String) { NONE("Shelf order"), LETTER("Author"), YEAR("Year read"), MONTH("Month added") }

sealed interface ShelfItem {
    data class Divider(val label: String) : ShelfItem
    data class Shelved(val book: Book) : ShelfItem
}

private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
)

/** The first author's surname, for ordering ("Miguel Sousa Tavares" is "tavares miguel sousa tavares"); "" without one. */
private fun surnameKey(authors: String): String {
    val first = authors.split(',', ';', '&').map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
    return searchKey("${first.substringAfterLast(' ')} $first")
}

private data class Grouped(val key: String, val label: String, val book: Book)

/**
 * Each book with its group and the key it sorts by: by letter, the whole surname (A to Z, then "#"); by year or month,
 * the group alone, newest first, so books keep their shelf order inside one (the sort is stable).
 */
private fun grouped(books: List<Book>, by: ShelfDivider, zone: TimeZone): List<Grouped> = books.map { book ->
    if (by == ShelfDivider.LETTER) {
        val key = surnameKey(book.authors)
        // "~" sorts after every letter.
        if (key.firstOrNull()?.isLetter() == true) Grouped(key, key.first().uppercase(), book) else Grouped("~", "#", book)
    } else {
        val time = if (by == ShelfDivider.YEAR) book.dateRead else book.dateAdded.takeIf { it != 0L }
        if (time == null) {
            Grouped("~", if (by == ShelfDivider.YEAR) "Not read" else "Unknown", book)
        } else {
            val d = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone)
            val count = if (by == ShelfDivider.YEAR) 9999 - d.year else 999_999 - (d.year * 12 + d.month.number - 1)
            val label = if (by == ShelfDivider.YEAR) "${d.year}" else "${MONTHS[d.month.number - 1]} ${d.year}"
            Grouped(count.toString().padStart(6, '0'), label, book)
        }
    }
}.sortedBy { it.key }

/** A shelf's books ([books] in their order on the shelf) with a divider where each group starts. */
fun shelfItems(books: List<Book>, by: ShelfDivider, zone: TimeZone = TimeZone.currentSystemDefault()): List<ShelfItem> {
    if (by == ShelfDivider.NONE) return books.map { ShelfItem.Shelved(it) }
    val items = mutableListOf<ShelfItem>()
    var last: String? = null
    for (row in grouped(books, by, zone)) {
        if (row.label != last) items += ShelfItem.Divider(row.label)
        last = row.label
        items += ShelfItem.Shelved(row.book)
    }
    return items
}
