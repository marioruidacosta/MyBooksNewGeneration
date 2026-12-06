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
