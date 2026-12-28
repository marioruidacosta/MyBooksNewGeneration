package com.mcosta.mybooks.ui.home

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.AWAY_MS
import com.mcosta.mybooks.social.longDate
import com.mcosta.mybooks.sync.SyncStatus
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** What home needs to ask, once after a break, about the book that was being read. */
class WelcomeBack(
    /** The app was opened after a break, and the question isn't answered yet. */
    val away: StateFlow<Boolean>,
    /** Another device may have moved the book on: nothing is asked before the cloud answered (or can't). */
    val cloud: StateFlow<SyncStatus>,
    val clock: () -> Long,
    /** The question was answered, or there is nothing to ask. */
    val answered: () -> Unit,
)

/** The book home asks about, and where it stopped, in words. */
data class Asked(val book: Book, val text: String)

/**
 * The book home asks about after a break: the one last being read. None when any book being read was touched since (on
 * another device): that was no break from reading. [updatedAt] is when each book's place or status last changed.
 */
fun bookToAskAbout(books: List<Book>, updatedAt: Map<Long, Long>, now: Long): Book? {
    val last = books.filter { it.status == ReadingStatus.READING }.maxByOrNull { updatedAt[it.id] ?: 0L } ?: return null
    return last.takeIf { now - (updatedAt[it.id] ?: 0L) >= AWAY_MS }
}

/** "Page 412 of 780", "Page 412" or "40%"; null before the first page. */
fun placeText(book: Book): String? {
    val page = book.currentPage
    if (page != null) return "Page $page" + (book.pageCount?.takeIf { it > 0 }?.let { " of $it" } ?: "")
    return book.progressPercent?.takeIf { it > 0 }?.let { "$it%" }
}

/** Where [book] stopped, last changed at [at]: "Page 412 of 780, last updated on 2 December." */
fun whereItStopped(book: Book, at: Long, now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): String {
    val place = placeText(book)
    val started = book.dateStarted
    return when {
        place != null -> "$place, last updated on ${dayInWords(at, now, zone)}."
        started == null -> "No progress yet."
        else -> "No progress yet, started on ${dayInWords(started, now, zone)}."
    }
}

/** "2 December", with the year when it isn't this one. */
private fun dayInWords(ms: Long, now: Long, zone: TimeZone): String {
    fun day(at: Long) = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone).date
    val words = longDate(day(ms))
    return if (day(ms).year == day(now).year) words.substringBeforeLast(' ') else words
}
