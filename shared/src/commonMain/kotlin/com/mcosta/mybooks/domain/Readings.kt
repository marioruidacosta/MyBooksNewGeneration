package com.mcosta.mybooks.domain

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/**
 * One time a book was read, from [started] to [finished]; null: the day isn't known. The book itself holds its latest
 * reading (or the one going on); the ones before it are kept apart ([com.mcosta.mybooks.data.BookReadings]).
 */
@Serializable
data class Reading(val started: Long? = null, val finished: Long? = null)

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** The readings stored as [value] (as on the website); none when there is no value or it can't be read. */
fun parseReadings(value: String?): List<Reading> =
    if (value.isNullOrEmpty()) emptyList() else runCatching { json.decodeFromString<List<Reading>>(value) }.getOrDefault(emptyList())

/** As stored and synced; empty for none. */
fun List<Reading>.stored(): String = if (isEmpty()) "" else json.encodeToString(this)

/** Finished last first; the ones whose last day isn't known at the end. */
fun List<Reading>.latestFirst(): List<Reading> =
    sortedWith(compareByDescending<Reading> { it.finished ?: Long.MIN_VALUE }.thenByDescending { it.started ?: Long.MIN_VALUE })

private fun day(ms: Long, zone: TimeZone) = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date

/** What's wrong with the days of a reading, or null when they can be saved. */
fun readingProblem(started: Long?, finished: Long?, zone: TimeZone): String? =
    if (started != null && finished != null && day(finished, zone) < day(started, zone)) "It can't be finished before it was started" else null

/**
 * These books, and for each earlier reading whose last day is known a Read copy of its book with that reading's days: what
 * the challenges and the year's numbers count, so every reading counts in its own year. [earlier] is by [Book.id].
 */
fun List<Book>.withReadings(earlier: Map<Long, List<Reading>>): List<Book> = if (earlier.isEmpty()) this else flatMap { book ->
    listOf(book) + earlier[book.id].orEmpty().filter { it.finished != null }.map {
        book.copy(status = ReadingStatus.READ, dateRead = it.finished, dateStarted = it.started, currentPage = book.pageCount, progressPercent = 100)
    }
}

/** Each book once, however often it is here (see [withReadings]): for what belongs to the book, as its score. */
fun List<Book>.eachOnce(): List<Book> = distinctBy { if (it.id == 0L) it else it.id }
