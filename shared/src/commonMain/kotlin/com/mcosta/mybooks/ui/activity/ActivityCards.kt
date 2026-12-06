package com.mcosta.mybooks.ui.activity

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.domain.pace
import com.mcosta.mybooks.domain.readBetween
import com.mcosta.mybooks.domain.readIn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** One card of "Your reading activity" on Home. */
sealed interface ActivityCard {
    /** No goal this year: the invitation to set one. */
    data class Invite(val year: Int) : ActivityCard
    data class Year(val challenge: YearChallenge) : ActivityCard
    data class Dated(val progress: DatedProgress) : ActivityCard
}

/** The challenge the reading activity opens on; null is today's (this year's challenge, or the invitation). */
sealed interface ActivityFocus {
    data class Year(val year: Int) : ActivityFocus
    data class Dated(val id: String) : ActivityFocus

    /** As a route argument: "year:2025", "dated:<id>". */
    fun key(): String = when (this) {
        is Year -> "year:$year"
        is Dated -> "dated:$id"
    }

    companion object {
        fun of(key: String?): ActivityFocus? = when {
            key == null -> null
            key.startsWith("year:") -> key.removePrefix("year:").toIntOrNull()?.let(::Year)
            key.startsWith("dated:") -> key.removePrefix("dated:").takeIf(String::isNotEmpty)?.let(::Dated)
            else -> null
        }
    }
}

/** The challenge a Home card opens the reading activity on; [thisYear]'s (or the invitation) opens it on today's. */
fun ActivityCard.focus(thisYear: Int): ActivityFocus? = when (this) {
    is ActivityCard.Invite -> null
    is ActivityCard.Year -> challenge.progress.year.takeIf { it != thisYear }?.let(ActivityFocus::Year)
    is ActivityCard.Dated -> ActivityFocus.Dated(progress.challenge.id)
}

/** [year]'s challenge of [goal] books, with the books read in it. */
fun yearChallenge(books: List<Book>, year: Int, goal: Int, today: LocalDate, timeZone: TimeZone): YearChallenge {
    val progress = ChallengeProgress(year, goal, books.readIn(year, timeZone).size)
    return YearChallenge(progress, progress.pace(today))
}

/** A challenge with dates, with the books read between them. */
fun datedProgress(books: List<Book>, c: DatedChallenge, today: LocalDate, timeZone: TimeZone): DatedProgress {
    val read = books.readBetween(c, timeZone).size
    return DatedProgress(c, read, c.pace(read, today))
}

/**
 * Every challenge, in the order Home shows them: this year's (or the invitation), future years, then the challenges
 * with dates — ongoing (soonest end first), not started yet (soonest start first), finished (latest end first) — then
 * past years, newest first.
 */
fun activityCards(today: LocalDate, current: YearChallenge?, others: List<YearChallenge>, dated: List<DatedProgress>): List<ActivityCard> {
    val year = today.year
    val ongoing = dated.filter { it.challenge.start <= today && today <= it.challenge.end }.sortedBy { it.challenge.end }
    val upcoming = dated.filter { it.challenge.start > today }.sortedBy { it.challenge.start }
    val finished = dated.filter { it.challenge.end < today }.sortedByDescending { it.challenge.end }
    return buildList {
        add(current?.let(ActivityCard::Year) ?: ActivityCard.Invite(year))
        others.filter { it.progress.year > year }.sortedBy { it.progress.year }.forEach { add(ActivityCard.Year(it)) }
        (ongoing + upcoming + finished).forEach { add(ActivityCard.Dated(it)) }
        others.filter { it.progress.year < year }.sortedByDescending { it.progress.year }.forEach { add(ActivityCard.Year(it)) }
    }
}
