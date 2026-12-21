package com.mcosta.mybooks.ui.brainshelf.today

import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BooksQuizPublic
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.FirstLinePublic
import com.mcosta.mybooks.brainshelf.GlyphPublic
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.SecretRulePublic
import com.mcosta.mybooks.brainshelf.ShelfPublic
import com.mcosta.mybooks.brainshelf.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTextTest {
    private val labels = object : ShareLabels {
        override fun title(number: Int) = "Brainshelf #$number"
        override fun points(score: Int) = "$score pts"
        override fun streak(days: Int) = "F$days"
        override val link = "https://example.test/"
        override fun mark(status: Status) = when (status) {
            Status.SOLVED -> "V"
            Status.FAILED -> "X"
            Status.GAVE_UP -> "-"
            Status.PLAYING -> error("never shared")
        }
    }

    private fun attempt(status: Status, score: Int = 0, practice: Boolean = false) =
        AttemptView(status, practice = practice, score = score, hintUsed = true)

    /** Five puzzles in the backend's order; [rule] is the Secret Rule attempt, the others default to solved. */
    private fun day(
        date: String,
        rule: AttemptView,
        glyph: AttemptView = attempt(Status.SOLVED),
        bridge: AttemptView = attempt(Status.SOLVED),
        firstLine: AttemptView = attempt(Status.SOLVED),
        shelf: AttemptView = attempt(Status.SOLVED),
    ) = DayView(
        date,
        listOf(
            PuzzleView.SecretRule(3, SecretRulePublic("word", emptyList(), emptyList()), rule),
            PuzzleView.Glyph(6, GlyphPublic(emptyList(), emptyList(), emptyList()), glyph),
            PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), bridge),
            PuzzleView.FirstLine(2, FirstLinePublic("Call me Ishmael.", emptyList()), firstLine),
            PuzzleView.ShelfOrder(3, ShelfPublic(emptyList()), shelf),
        ),
    )

    @Test
    fun `first day is number 1`() {
        val text = shareText(day("2026-12-12", attempt(Status.SOLVED, 10)), null, labels)

        assertTrue(text, text!!.startsWith("Brainshelf #1 "))
        assertTrue(shareText(day("2026-12-13", attempt(Status.SOLVED)), null, labels)!!.startsWith("Brainshelf #2 "))
    }

    @Test
    fun `share has five marks in order`() {
        val text = shareText(
            day(
                "2026-12-13",
                attempt(Status.SOLVED, 10),
                attempt(Status.FAILED, 2),
                attempt(Status.GAVE_UP),
                attempt(Status.SOLVED, 85),
                attempt(Status.FAILED),
            ),
            5,
            labels,
        )

        assertEquals("Brainshelf #2 VX-VX 97 pts F5\nhttps://example.test/", text)
    }

    @Test
    fun `marks keep the fixed order when the server sends another`() {
        val shuffled = day("2026-12-13", attempt(Status.SOLVED, 10), attempt(Status.FAILED, 2), attempt(Status.GAVE_UP))
            .let { DayView(it.date, it.puzzles.reversed()) }

        assertEquals("Brainshelf #2 VX-VV 12 pts\nhttps://example.test/", shareText(shuffled, null, labels))
    }

    @Test
    fun `share needs all five`() {
        val full = day("2026-12-13", attempt(Status.SOLVED))

        assertNull(shareText(DayView("2026-12-13", emptyList()), null, labels))
        assertNull(shareText(DayView(full.date, full.puzzles.take(4)), null, labels))
        // An old three-puzzle day is practice, never shared.
        assertNull(shareText(DayView(full.date, full.puzzles.take(3)), null, labels))
    }

    @Test
    fun `no streak when anonymous`() {
        val text = shareText(day("2026-12-13", attempt(Status.SOLVED, 10)), null, labels)

        assertEquals("Brainshelf #2 VVVVV 10 pts\nhttps://example.test/", text)
    }

    @Test
    fun `practice days are not shareable`() {
        assertNull(shareText(day("2026-12-13", attempt(Status.SOLVED, practice = true)), null, labels))
    }

    @Test
    fun `unfinished days are not shareable`() {
        assertNull(shareText(day("2026-12-13", attempt(Status.PLAYING)), null, labels))
    }

    @Test
    fun `the app's share text links to Brainshelf on the Libravio website`() {
        assertEquals("https://marioruidacosta.github.io/MyBooksNewGeneration/app/brainshelf", AppShareLabels.link)
        assertEquals("Brainshelf #2", AppShareLabels.title(2))
    }

    private fun withQuiz(quiz: AttemptView) = day("2026-12-20", attempt(Status.SOLVED, 10)).let { d ->
        // The server sends the quiz anywhere; marks follow the kind order, quiz last.
        DayView(d.date, listOf(PuzzleView.BooksQuiz(2, BooksQuizPublic(5, emptyList()), quiz)) + d.puzzles)
    }

    @Test
    fun `a six game day shares six marks, quiz last`() {
        val text = shareText(withQuiz(attempt(Status.GAVE_UP)), null, labels)!!
        assertTrue(text, text.contains(" VVVVV- "))
    }

    @Test
    fun `a five game day still shares`() {
        val text = shareText(day("2026-12-14", attempt(Status.SOLVED, 10)), null, labels)!!
        assertTrue(text, text.contains(" VVVVV "))
    }

    @Test
    fun `a quiz still playing holds the share back`() {
        assertNull(shareText(withQuiz(attempt(Status.PLAYING)), null, labels))
    }
}
