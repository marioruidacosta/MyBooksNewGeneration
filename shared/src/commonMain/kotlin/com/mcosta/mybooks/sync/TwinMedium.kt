package com.mcosta.mybooks.sync

import com.mcosta.mybooks.data.db.BookEntity
import com.mcosta.mybooks.domain.BookMedium
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** What a copy of a book counts as when it becomes one with another: as chosen or, never chosen, an ebook when it has one. */
fun BookEntity.mediumWith(hasEbook: Boolean): BookMedium? = medium ?: if (hasEbook) BookMedium.EBOOK else null

/**
 * [this], the merge of copies [a] and [b], with [medium] (`combineMedium`'s). When it isn't what both copies hold it is
 * timed after both, so it wins wherever either is stored.
 */
fun SyncRow.withMedium(medium: BookMedium?, a: SyncRow, b: SyncRow, now: Long): SyncRow {
    val value = medium?.let { JsonPrimitive(it.name) } ?: JsonNull
    if (a.fields["medium"] == value && b.fields["medium"] == value) return this
    val time = maxOf(now, (a.times["medium"] ?: 0L) + 1, (b.times["medium"] ?: 0L) + 1)
    return copy(fields = fields + ("medium" to value), times = times + ("medium" to time))
}
