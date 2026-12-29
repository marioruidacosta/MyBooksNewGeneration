package com.mcosta.mybooks.domain

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.floor
import kotlin.time.Instant

/** A book of To read worth picking next, and why. */
data class ShelfIdea(val book: Book, val reason: String)

private const val MAX_IDEAS = 3

/** A book that came in the last three months isn't waiting yet. */
private const val WAITING_AFTER = 90 * 86_400_000L

private val plainNumber = Regex("""\d+(\.\d+)?""")

/** Where a book stands in its series, "1-3" from 1 to 3; null without a number. */
private fun Book.numbers(): ClosedFloatingPointRange<Double>? {
    if (series == null) return null
    val ends = seriesNumber?.split('-')?.map { it.trim() } ?: return null
    if (ends.size > 2 || !ends.all { plainNumber.matches(it) && it.toDouble() <= MAX_SERIES_NUMBER }) return null
    return ends.first().toDouble()..ends.last().toDouble()
}

private fun Book.seriesKey() = searchKey(series.orEmpty())

private fun Book.firstAuthor() = authors.substringBefore(',').trim()

/** How far a series has been read, and when it was last touched. */
private class Reached(val number: Double, val at: Long)

/**
 * Up to three books from To read, each with its reason: the next of a series, one by an author given five stars, the one
 * waiting longest. One of each kind before a second of any, and one book of each author. Those [chosen] for Up next and
 * those lent out stay out, and so does a series' later book while the ones before it are unread. The website's ideas.ts
 * says the same.
 */
fun ideasFromShelves(books: List<Book>, chosen: List<Long>, now: Long, timeZone: TimeZone): List<ShelfIdea> {
    val reached = mutableMapOf<String, Reached>()
    for (b in books) {
        val n = b.numbers() ?: continue
        if (b.status != ReadingStatus.READ && b.status != ReadingStatus.READING) continue
        val was = reached[b.seriesKey()]
        reached[b.seriesKey()] = Reached(maxOf(was?.number ?: 0.0, n.endInclusive), maxOf(was?.at ?: 0L, b.dateRead ?: b.dateStarted ?: 0L))
    }
    fun tooEarly(b: Book): Boolean {
        val n = b.numbers() ?: return false
        return n.start > floor(reached[b.seriesKey()]?.number ?: 0.0) + 1
    }
    val waiting = books
        .filter { it.status == ReadingStatus.TO_READ && it.lentTo == null && it.id !in chosen && !tooEarly(it) }
        .sortedWith(compareBy({ it.dateAdded }, { searchKey(it.title) }))

    val next = reached.entries.sortedWith(compareBy({ -it.value.at }, { it.key })).mapNotNull { (series, to) ->
        waiting.filter { it.seriesKey() == series && (it.numbers()?.start ?: 0.0) > to.number }.minByOrNull { it.numbers()!!.start }
            ?.let { ShelfIdea(it, "Next in ${it.series}") }
    }
    val loved = books.filter { it.rating == 5 }.sortedByDescending { it.dateRead ?: 0L }.map { authorKey(it.firstAuthor()) }.distinct()
        .filter { it.isNotEmpty() }
        .mapNotNull { key ->
            waiting.firstOrNull { authorKey(it.firstAuthor()) == key }?.let { ShelfIdea(it, "You gave ${it.firstAuthor()} 5 stars") }
        }
    val longest = waiting.filter { now - it.dateAdded >= WAITING_AFTER }.map { ShelfIdea(it, "Waiting since ${monthAndYear(it.dateAdded, timeZone)}") }

    val kinds = listOf(next, loved, longest).map { ArrayDeque(it) }
    val out = mutableListOf<ShelfIdea>()
    fun taken(idea: ShelfIdea): Boolean {
        val author = authorKey(idea.book.firstAuthor())
        return out.any { it.book.id == idea.book.id || (author.isNotEmpty() && authorKey(it.book.firstAuthor()) == author) }
    }
    while (out.size < MAX_IDEAS && kinds.any { it.isNotEmpty() }) {
        for (kind in kinds) {
            while (kind.isNotEmpty() && taken(kind.first())) kind.removeFirst()
            val idea = kind.removeFirstOrNull()
            if (idea != null && out.size < MAX_IDEAS) out += idea
        }
    }
    return out
}

/** "March 2023". */
private fun monthAndYear(millis: Long, timeZone: TimeZone): String {
    val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone)
    return "${date.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${date.year}"
}
