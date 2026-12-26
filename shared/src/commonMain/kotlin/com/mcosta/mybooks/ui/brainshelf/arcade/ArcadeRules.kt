package com.mcosta.mybooks.ui.brainshelf.arcade

import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.common.kind
import com.mcosta.mybooks.ui.brainshelf.glyph.MAX_WRONG_TRIES
import kotlin.math.roundToInt

// Mirrors web/src/brainshelf/core/pot.ts, which mirrors the engine's score.ts.
private const val HINT_FACTOR = 0.7
private const val FREE_TESTS = 3
private const val FIRST_LINE_GUESSES = 6
private const val SHELF_TRIES = 4
private const val QUIZ_RIGHT = 20
private const val QUIZ_RIGHT_HINTED = 10

private fun hinted(base: Int, hintUsed: Boolean) = if (hintUsed) (base * HINT_FACTOR).roundToInt() else base

/** Stars for a game score: three from 90, two from 60, one for any points. */
fun starsFor(score: Int): Int = when {
    score >= 90 -> 3
    score >= 60 -> 2
    score > 0 -> 1
    else -> 0
}

/** The best score still reachable in this game, by its own rules; a finished game keeps its score. */
fun potFor(p: PuzzleView): Int {
    val a = p.attempt
    if (a.status != Status.PLAYING) return a.score
    return when (p) {
        is PuzzleView.SecretRule ->
            hinted(maxOf(40, 100 - 5 * maxOf(0, (a.tests?.size ?: 0) - FREE_TESTS)), a.hintUsed)
        is PuzzleView.Glyph -> hinted(maxOf(20, 100 - 20 * (a.wrongTries ?: 0)), a.hintUsed)
        is PuzzleView.Bridge -> hinted(100, a.hintUsed)
        is PuzzleView.FirstLine -> hinted(maxOf(25, 100 - 15 * (a.guesses?.size ?: 0)), a.hintUsed)
        is PuzzleView.ShelfOrder -> hinted(maxOf(40, 120 - 20 * ((a.tries?.size ?: 0) + 1)), a.hintUsed)
        is PuzzleView.BooksQuiz -> {
            val answered = a.quiz?.answered.orEmpty()
            val current = a.quiz?.current
            val won = answered.sumOf { if (!it.correct) 0 else if (it.hinted) QUIZ_RIGHT_HINTED else QUIZ_RIGHT }
            val open = when {
                current == null -> 0
                current.removed.isNotEmpty() -> QUIZ_RIGHT_HINTED
                else -> QUIZ_RIGHT
            }
            val unseen = maxOf(0, p.public.count - answered.size - (if (current != null) 1 else 0))
            minOf(100, won + open + unseen * QUIZ_RIGHT)
        }
    }
}

data class Lives(val left: Int, val total: Int, val label: String)

private fun lives(left: Int, total: Int, what: String): Lives {
    val l = maxOf(0, left)
    return Lives(l, total, "$l of $total $what left")
}

/** The tries a game allows, as lives; null for Bridge (the chain shows its limit) and Books Quiz (the timer does). */
fun livesFor(p: PuzzleView): Lives? {
    val a = p.attempt
    return when (p) {
        is PuzzleView.SecretRule -> lives(FREE_TESTS - (a.tests?.size ?: 0), FREE_TESTS, "free tests")
        is PuzzleView.Glyph -> lives(MAX_WRONG_TRIES - (a.wrongTries ?: 0), MAX_WRONG_TRIES, "tries")
        is PuzzleView.FirstLine -> lives(FIRST_LINE_GUESSES - (a.guesses?.size ?: 0), FIRST_LINE_GUESSES, "guesses")
        is PuzzleView.ShelfOrder -> lives(SHELF_TRIES - (a.tries?.size ?: 0), SHELF_TRIES, "tries")
        is PuzzleView.Bridge, is PuzzleView.BooksQuiz -> null
    }
}

/** The most a day can score: 100 per puzzle it holds (500 on a day stored before Books Quiz). */
fun dayMax(day: DayView): Int = 100 * day.puzzles.size

/** The first puzzle still being played, in the fixed kind order; null when all are done. */
fun nextToPlay(day: DayView): Kind? = Kind.entries.firstOrNull { k ->
    day.puzzles.any { it.kind == k && it.attempt.status == Status.PLAYING }
}

/** The finish screen's line on how it went. */
fun finishDetail(a: AttemptView): String {
    a.quiz?.let { q -> return "${q.answered.count { it.correct }} of ${q.answered.size} right" }
    return when {
        a.status == Status.FAILED -> "Out of tries"
        a.status == Status.GAVE_UP -> "You gave up"
        a.hintUsed -> "Hint used"
        else -> "No hint"
    }
}

/** The chip on a game tile, as web/src/brainshelf/screens/today/chips.ts words it. */
fun chipLabel(p: PuzzleView): String {
    val a = p.attempt
    return when (a.status) {
        Status.SOLVED -> "Solved"
        Status.FAILED -> "Not solved"
        Status.GAVE_UP -> "Gave up"
        Status.PLAYING -> {
            if (p is PuzzleView.BooksQuiz) {
                val done = a.quiz?.answered?.size ?: 0
                return if (done == 0 && a.quiz?.current == null) "Play" else "Continue · $done of ${p.public.count} done"
            }
            val wrong = a.wrongTries ?: 0
            val started = !a.tests.isNullOrEmpty() || wrong > 0 || a.hintUsed
            when {
                !started -> "Play"
                p is PuzzleView.Glyph && wrong > 0 -> "Continue · ${maxOf(0, MAX_WRONG_TRIES - wrong)} left"
                else -> "Continue"
            }
        }
    }
}

/** The tile's one-line status: the result, Continue on a started game, Play next, else the difficulty. */
fun tileStatus(p: PuzzleView, isNext: Boolean): String {
    val chip = chipLabel(p)
    return when {
        p.attempt.status != Status.PLAYING -> "$chip · ${p.attempt.score} pts"
        chip != "Play" -> chip
        isNext -> "Play next"
        else -> "Difficulty ${p.difficulty}/7"
    }
}
