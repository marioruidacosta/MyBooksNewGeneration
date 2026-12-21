package com.mcosta.mybooks.ui.brainshelf.arcade

import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BooksQuizPublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.FirstLinePublic
import com.mcosta.mybooks.brainshelf.GlyphPublic
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.QuizAnswered
import com.mcosta.mybooks.brainshelf.QuizCurrent
import com.mcosta.mybooks.brainshelf.QuizProgress
import com.mcosta.mybooks.brainshelf.RuleTest
import com.mcosta.mybooks.brainshelf.SecretRulePublic
import com.mcosta.mybooks.brainshelf.ShelfPublic
import com.mcosta.mybooks.brainshelf.ShelfTry
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.today.attempt
import com.mcosta.mybooks.ui.brainshelf.today.five
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Numbers mirror web/src/brainshelf/core/pot.test.ts. */
class ArcadeRulesTest {
    private fun playing(hint: Boolean = false) =
        AttemptView(Status.PLAYING, practice = false, score = 0, hintUsed = hint)

    private fun rule(a: AttemptView) = PuzzleView.SecretRule(3, SecretRulePublic("word", emptyList(), emptyList()), a)
    private fun glyph(a: AttemptView) = PuzzleView.Glyph(6, GlyphPublic(emptyList(), emptyList(), emptyList()), a)
    private fun firstLine(a: AttemptView) = PuzzleView.FirstLine(2, FirstLinePublic("It was", emptyList()), a)
    private fun shelf(a: AttemptView) = PuzzleView.ShelfOrder(3, ShelfPublic(emptyList()), a)
    private fun quiz(a: AttemptView) = PuzzleView.BooksQuiz(4, BooksQuizPublic(5, emptyList()), a)

    private fun answered(correct: Boolean, hinted: Boolean = false) =
        QuizAnswered("P", listOf("a", "b", "c", "d"), 0, 0, correct, timedOut = false, hinted = hinted, fact = "F")

    private fun current(removed: List<Int> = emptyList()) = QuizCurrent(2, "P", listOf("a", "b", "c", "d"), 20, removed)

    @Test
    fun `stars from the score`() {
        assertEquals(3, starsFor(90))
        assertEquals(2, starsFor(60))
        assertEquals(1, starsFor(1))
        assertEquals(0, starsFor(0))
    }

    @Test
    fun `pot by each game's rules`() {
        val tests = List(5) { RuleTest("x$it", true) }
        assertEquals(63, potFor(rule(playing(hint = true).copy(tests = tests))))
        assertEquals(60, potFor(glyph(playing().copy(wrongTries = 2))))
        assertEquals(70, potFor(firstLine(playing().copy(guesses = listOf("a", "b")))))
        assertEquals(80, potFor(shelf(playing().copy(tries = listOf(ShelfTry(emptyList(), emptyList()))))))
        val q = QuizProgress(listOf(answered(true), answered(true, hinted = true)), current(removed = listOf(1, 3)))
        assertEquals(80, potFor(quiz(playing().copy(quiz = q))))
    }

    @Test
    fun `a finished game keeps its score`() {
        assertEquals(42, potFor(glyph(AttemptView(Status.FAILED, false, 42, false, wrongTries = 5))))
    }

    @Test
    fun `lives for the games that count tries`() {
        assertEquals(Lives(2, 3, "2 of 3 free tests left"), livesFor(rule(playing().copy(tests = listOf(RuleTest("x", true))))))
        assertNull(livesFor(five()[2]))
        assertNull(livesFor(quiz(playing())))
    }

    @Test
    fun `day max is 100 per puzzle`() {
        assertEquals(500, dayMax(DayView("d", five())))
        assertEquals(600, dayMax(DayView("d", five() + quiz(playing()))))
    }

    @Test
    fun `next to play is the first playing game in kind order`() {
        val p = five()
        val day = DayView("d", listOf(quiz(playing()), p[4], p[3], p[1].withStatus(), p[0].withStatus(), p[2].withStatus()))
        assertEquals(Kind.FIRST_LINE, nextToPlay(day))
        assertNull(nextToPlay(DayView("d", p.map { it.withStatus() })))
    }

    @Test
    fun `finish detail`() {
        val q = QuizProgress(listOf(answered(true), answered(false), answered(true), answered(true), answered(false)))
        assertEquals("3 of 5 right", finishDetail(AttemptView(Status.SOLVED, false, 60, false, quiz = q)))
        assertEquals("Out of tries", finishDetail(attempt(Status.FAILED)))
        assertEquals("You gave up", finishDetail(attempt(Status.GAVE_UP)))
        assertEquals("Hint used", finishDetail(AttemptView(Status.SOLVED, false, 70, hintUsed = true)))
        assertEquals("No hint", finishDetail(attempt(Status.SOLVED, 100)))
    }

    @Test
    fun `chip labels`() {
        assertEquals("Continue · 2 of 5 done", chipLabel(quiz(playing().copy(quiz = QuizProgress(listOf(answered(true), answered(false)))))))
        assertEquals("Play", chipLabel(quiz(playing())))
        assertEquals("Continue · 3 left", chipLabel(glyph(playing().copy(wrongTries = 2))))
        assertEquals("Continue", chipLabel(rule(playing(hint = true))))
        assertEquals("Solved", chipLabel(glyph(attempt(Status.SOLVED, 80))))
    }

    @Test
    fun `tile status`() {
        assertEquals("Solved · 80 pts", tileStatus(glyph(attempt(Status.SOLVED, 80)), isNext = false))
        assertEquals("Continue · 3 left", tileStatus(glyph(playing().copy(wrongTries = 2)), isNext = true))
        assertEquals("Play next", tileStatus(glyph(playing()), isNext = true))
        assertEquals("Difficulty 6/7", tileStatus(glyph(playing()), isNext = false))
    }

    private fun PuzzleView.withStatus(): PuzzleView {
        val a = attempt(Status.SOLVED, 50)
        return when (this) {
            is PuzzleView.SecretRule -> copy(attempt = a)
            is PuzzleView.Glyph -> copy(attempt = a)
            is PuzzleView.Bridge -> copy(attempt = a)
            is PuzzleView.FirstLine -> copy(attempt = a)
            is PuzzleView.ShelfOrder -> copy(attempt = a)
            is PuzzleView.BooksQuiz -> copy(attempt = a)
        }
    }
}
