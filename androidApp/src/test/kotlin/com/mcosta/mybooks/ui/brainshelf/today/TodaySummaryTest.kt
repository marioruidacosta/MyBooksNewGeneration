package com.mcosta.mybooks.ui.brainshelf.today

import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.GlyphPublic
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.RuleTest
import com.mcosta.mybooks.brainshelf.SecretRulePublic
import com.mcosta.mybooks.brainshelf.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodaySummaryTest {
    private fun day(vararg attempts: AttemptView) = DayView(
        "2026-12-14",
        listOf(
            PuzzleView.SecretRule(3, SecretRulePublic("word", emptyList(), emptyList()), attempts[0]),
            PuzzleView.Glyph(6, GlyphPublic(emptyList(), emptyList(), emptyList()), attempts[1]),
            PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), attempts[2]),
        ),
    )

    private fun playing(
        tests: List<RuleTest>? = null,
        wrongTries: Int? = null,
        hintUsed: Boolean = false,
    ) = AttemptView(Status.PLAYING, practice = false, score = 0, hintUsed = hintUsed, tests = tests, wrongTries = wrongTries)

    private fun finished(status: Status, score: Int = 0) = AttemptView(status, practice = false, score = score, hintUsed = false)

    @Test
    fun `summary counts finished puzzles out of the day's puzzles`() {
        val summary = todaySummary(DayView("2026-12-14", five().mapIndexed { i, p -> p.withAttempt(if (i < 2) finished(Status.SOLVED) else playing()) }))

        assertEquals(2, summary.done)
        assertEquals(5, summary.total)
    }

    @Test
    fun `practice day with three puzzles counts out of three`() {
        val summary = todaySummary(day(finished(Status.SOLVED), playing(), finished(Status.GAVE_UP)))

        assertEquals(2, summary.done)
        assertEquals(3, summary.total)
        assertEquals(Status.SOLVED, summary.statuses[Kind.SECRET_RULE])
        assertEquals(Status.PLAYING, summary.statuses[Kind.GLYPH])
        assertEquals(Status.GAVE_UP, summary.statuses[Kind.BRIDGE])
    }

    @Test
    fun `summary score is the server's sum`() {
        val summary = todaySummary(day(finished(Status.SOLVED, 30), finished(Status.FAILED, 7), finished(Status.SOLVED, 12)))

        assertEquals(49, summary.score)
        assertEquals(0, todaySummary(day(playing(), playing(), playing())).score)
    }

    @Test
    fun `status chip per puzzle state`() {
        val rule = { a: AttemptView -> PuzzleView.SecretRule(3, SecretRulePublic("word", emptyList(), emptyList()), a) }
        val glyph = { a: AttemptView -> PuzzleView.Glyph(6, GlyphPublic(emptyList(), emptyList(), emptyList()), a) }

        assertEquals(PuzzleChip(ChipState.PLAY), puzzleChip(rule(playing())))
        assertEquals(PuzzleChip(ChipState.PLAY), puzzleChip(rule(playing(tests = emptyList()))))
        assertEquals(PuzzleChip(ChipState.CONTINUE), puzzleChip(rule(playing(tests = listOf(RuleTest("cat", true))))))
        assertEquals(PuzzleChip(ChipState.CONTINUE), puzzleChip(rule(playing(hintUsed = true))))
        assertEquals(PuzzleChip(ChipState.SOLVED), puzzleChip(rule(finished(Status.SOLVED))))
        assertEquals(PuzzleChip(ChipState.FAILED), puzzleChip(rule(finished(Status.FAILED))))
        assertEquals(PuzzleChip(ChipState.GAVE_UP), puzzleChip(rule(finished(Status.GAVE_UP))))
        // Glyph is the only kind where the server reports remaining tries.
        assertEquals(PuzzleChip(ChipState.PLAY), puzzleChip(glyph(playing(wrongTries = 0))))
        assertEquals(PuzzleChip(ChipState.CONTINUE, triesLeft = 3), puzzleChip(glyph(playing(wrongTries = 2))))
        assertNull(puzzleChip(glyph(finished(Status.FAILED))).triesLeft)
    }

    private fun PuzzleView.withAttempt(a: AttemptView): PuzzleView = when (this) {
        is PuzzleView.SecretRule -> copy(attempt = a)
        is PuzzleView.Glyph -> copy(attempt = a)
        is PuzzleView.Bridge -> copy(attempt = a)
        is PuzzleView.FirstLine -> copy(attempt = a)
        is PuzzleView.ShelfOrder -> copy(attempt = a)
        is PuzzleView.BooksQuiz -> copy(attempt = a)
    }
}
