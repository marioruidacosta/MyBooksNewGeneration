package com.mcosta.mybooks.ui.scan

import kotlin.time.Clock

/**
 * The ISBNs the live camera read lately: a book held in view is read on every frame, and must be listed once. An ISBN
 * is fresh again [windowMs] after it was last seen.
 */
class RecentReads(
    private val windowMs: Long = 4_000,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val seen = mutableMapOf<String, Long>()

    /** Whether [isbn] wasn't read in the last [windowMs]; either way it now counts as just seen. */
    fun fresh(isbn: String): Boolean {
        val now = clock()
        val last = seen[isbn]
        seen[isbn] = now
        return last == null || now - last >= windowMs
    }
}

/**
 * A printed ISBN counts only when two readings in a row, at most [windowMs] apart, give the same one: a single misread
 * of the printed digits must not list a book.
 */
class TwoReadings(
    private val windowMs: Long = 3_000,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private var last: String? = null
    private var at = 0L

    /** Whether the reading before this one gave [isbn] too; either way [isbn] is now the last reading. */
    fun agreed(isbn: String): Boolean {
        val now = clock()
        val same = last == isbn && now - at <= windowMs
        last = isbn
        at = now
        return same
    }
}
