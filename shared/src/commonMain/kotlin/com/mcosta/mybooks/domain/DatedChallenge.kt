package com.mcosta.mybooks.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** The most characters a challenge's name may have. */
const val MAX_CHALLENGE_NAME = 60

/** A reading challenge between two days, both included: read [goal] books from [start] to [end]. */
data class DatedChallenge(val id: String, val name: String, val goal: Int, val start: LocalDate, val end: LocalDate)

/** Archived (out of the lists, under Archived) once its last day has passed; on the last day it still counts. */
fun DatedChallenge.isArchived(today: LocalDate): Boolean = end < today

/** A year's challenge is archived from 1 January of the next year. */
fun isArchivedYear(year: Int, today: LocalDate): Boolean = year < today.year

/** How a challenge is stored (one synced preference each, as on the website). */
@Serializable
private data class StoredChallenge(val name: String, val goal: Int, val start: String, val end: String)

private val json = Json { ignoreUnknownKeys = true }

/** The challenge stored as [value]; null when it can't be read (or was removed). */
fun parseDatedChallenge(id: String, value: String): DatedChallenge? {
    val stored = runCatching { json.decodeFromString<StoredChallenge>(value) }.getOrNull() ?: return null
    val start = runCatching { LocalDate.parse(stored.start) }.getOrNull() ?: return null
    val end = runCatching { LocalDate.parse(stored.end) }.getOrNull() ?: return null
    if (id.isEmpty() || stored.goal < 1 || end < start) return null
    return DatedChallenge(id, stored.name, stored.goal, start, end)
}

fun DatedChallenge.stored(): String = json.encodeToString(StoredChallenge.serializer(), StoredChallenge(name, goal, start.toString(), end.toString()))

/** The books finished from [c]'s first day to its last, most recent first. */
fun List<Book>.readBetween(c: DatedChallenge, timeZone: TimeZone): List<Book> = filter { book ->
    val read = book.dateRead?.takeIf { book.status == ReadingStatus.READ } ?: return@filter false
    Instant.fromEpochMilliseconds(read).toLocalDateTime(timeZone).date in c.start..c.end
}.sortedByDescending { it.dateRead }

/** Where the challenge stands on [today], with [read] books: compared with an even pace from its first day to its last. */
fun DatedChallenge.pace(read: Int, today: LocalDate): Pace = when {
    read >= goal -> Pace.Complete
    today < start -> Pace.Upcoming
    today > end -> Pace.Ended(goal - read)
    else -> {
        val expected = goal * (start.daysUntil(today) + 1) / (start.daysUntil(end) + 1)
        when {
            read > expected -> Pace.Ahead(read - expected)
            read < expected -> Pace.Behind(expected - read)
            else -> Pace.OnTrack
        }
    }
}

/** What's wrong with a challenge typed in, or null when it can be saved. */
fun datedProblem(name: String, goal: String, start: LocalDate?, end: LocalDate?): String? {
    val books = goal.trim().toIntOrNull()
    return when {
        name.isBlank() -> "Give the challenge a name"
        name.trim().length > MAX_CHALLENGE_NAME -> "Keep the name to $MAX_CHALLENGE_NAME characters"
        books == null || books !in 1..MAX_GOAL -> "Enter a number of books from 1 to $MAX_GOAL"
        start == null || end == null -> "Choose the first and the last day"
        end < start -> "The last day comes after the first"
        else -> null
    }
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "1 Jun" */
fun LocalDate.shortText(): String = "$day ${MONTHS[month.number - 1]}"

/** "1 Jun – 31 Aug 2027"; the first year shows too when it differs. */
fun DatedChallenge.datesText(): String =
    "${start.shortText()}${if (start.year == end.year) "" else " ${start.year}"} – ${end.shortText()} ${end.year}"
