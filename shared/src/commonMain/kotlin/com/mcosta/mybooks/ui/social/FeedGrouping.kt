package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Books added this close together (each to the previous) by the same person make one card. */
const val GROUP_WINDOW_HOURS = 24

/** Books added as Read in one go (a pile scanned): at least [PILE_MIN], each this close to the previous. */
private const val PILE_WINDOW_MINUTES = 10
private const val PILE_MIN = 3

/** What the Community list shows: one update, or several books someone added at once. */
sealed interface FeedItem {
    val key: String

    data class Single(val entry: FeedEntry) : FeedItem {
        override val key: String get() = "e:${entry.id}"
    }

    data class Group(val actor: Person, val kind: ActivityKind, val entries: List<FeedEntry>) : FeedItem {
        override val key: String get() = "g:${entries.first().id}"
    }
}

/** How close together entries of this kind join; null: never. */
private fun joinWindow(kind: ActivityKind): Duration? = when (kind) {
    ActivityKind.WANT_TO_READ, ActivityKind.WANT_TO_BUY -> GROUP_WINDOW_HOURS.hours
    ActivityKind.FINISHED -> PILE_WINDOW_MINUTES.minutes
    else -> null
}

/**
 * The feed's entries (newest first) as cards: consecutive "wants to read" (or "wants to buy") entries by the same
 * person, each within [GROUP_WINDOW_HOURS] of the previous one, become one [FeedItem.Group]. So do three or more
 * "finished" within minutes of each other: a pile added as Read, while books finished one by one keep their own cards.
 * Everything else, and a run of one, stays a [FeedItem.Single]. Run on the whole loaded list, so a run split by a page boundary joins up.
 */
fun groupFeed(entries: List<FeedEntry>): List<FeedItem> {
    val items = mutableListOf<FeedItem>()
    var run = mutableListOf<FeedEntry>()

    fun flush() {
        val enough = if (run.firstOrNull()?.kind == ActivityKind.FINISHED) PILE_MIN else 2
        if (run.size < enough) run.mapTo(items) { FeedItem.Single(it) }
        else items += FeedItem.Group(run.first().actor, run.first().kind, run)
        run = mutableListOf()
    }

    for (entry in entries) {
        val last = run.lastOrNull()
        val within = joinWindow(entry.kind)
        val joins = last != null && within != null && entry.kind == last.kind && entry.actor.id == last.actor.id &&
            last.createdAt - entry.createdAt <= within
        if (!joins) flush()
        if (within != null) run += entry else items += FeedItem.Single(entry)
    }
    flush()
    return items
}
