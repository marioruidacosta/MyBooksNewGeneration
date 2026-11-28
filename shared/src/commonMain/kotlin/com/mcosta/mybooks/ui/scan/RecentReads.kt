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
