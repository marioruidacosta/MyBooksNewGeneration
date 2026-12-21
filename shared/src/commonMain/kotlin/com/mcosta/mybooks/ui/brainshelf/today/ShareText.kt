package com.mcosta.mybooks.ui.brainshelf.today

import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.common.kind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** The fixed pieces of the share text; the app fills them in (AppShareLabels). */
interface ShareLabels {
    fun title(number: Int): String
    fun points(score: Int): String
    fun streak(days: Int): String
    val link: String
    fun mark(status: Status): String
}

/** Days since [Days.FIRST_DAY], counting it as 1, from the server's date. */
fun dayNumber(date: String): Int =
    LocalDate.parse(Days.FIRST_DAY).daysUntil(LocalDate.parse(date)) + 1

/**
 * The text a player shares: number, one mark per puzzle, points, streak (signed-in only), link.
 * Marks are always in the fixed kind order, whatever order the server sent. Books Quiz counts only on days that have
 * it (days before it have five games).
 * Null unless every game is present and finished, and for practice days. Never carries answers or hints.
 */
fun shareText(day: DayView, streak: Int?, labels: ShareLabels): String? {
    val ordered = Kind.entries
        .filter { kind -> kind != Kind.BOOKS_QUIZ || day.puzzles.any { it.kind == kind } }
        .map { kind -> day.puzzles.firstOrNull { it.kind == kind } }
    if (ordered.any { it == null || it.attempt.practice || it.attempt.status == Status.PLAYING }) return null
    val summary = todaySummary(day)
    val marks = ordered.joinToString("") { labels.mark(it!!.attempt.status) }
    val head = listOfNotNull(
        labels.title(dayNumber(day.date)),
        marks,
        labels.points(summary.score),
        streak?.let(labels::streak),
    ).joinToString(" ")
    return head + "\n" + labels.link
}
