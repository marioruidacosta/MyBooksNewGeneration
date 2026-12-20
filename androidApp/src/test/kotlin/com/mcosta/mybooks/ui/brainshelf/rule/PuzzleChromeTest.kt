package com.mcosta.mybooks.ui.brainshelf.rule

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.Hint
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.common.PuzzleChrome
import com.mcosta.mybooks.ui.brainshelf.today.BrainshelfFrame
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PuzzleChromeTest {
    @get:Rule val compose = createComposeRule()

    private fun show(attempt: AttemptView) = compose.setContent {
        BrainshelfFrame {
            PuzzleChrome(attempt, Kind.SECRET_RULE, Instant.parse("2026-12-15T00:10:00Z"), {}, {}, busy = false) {}
        }
    }

    private fun attempt(status: Status, practice: Boolean = false) =
        AttemptView(status = status, practice = practice, score = 0, hintUsed = false)

    @Test
    fun `practice banner comes from the attempt`() {
        show(attempt(Status.PLAYING, practice = true))
        compose.onNodeWithText("Practice — scores nothing").assertExists()
    }

    @Test
    fun `no banner when the attempt is not practice`() {
        show(attempt(Status.PLAYING))
        assert(compose.onAllNodes(hasText("Practice", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `failed attempt without explanation shows the reveal time`() {
        show(attempt(Status.FAILED))
        compose.onNode(hasText("The answer appears at", substring = true)).assertExists()
    }

    @Test
    fun `gave up attempt without explanation shows the reveal time`() {
        show(attempt(Status.GAVE_UP))
        compose.onNode(hasText("The answer appears at", substring = true)).assertExists()
    }

    @Test
    fun `solved attempt shows no reveal time`() {
        show(attempt(Status.SOLVED))
        assert(compose.onAllNodes(hasText("The answer appears at", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `text hint is printed`() {
        show(attempt(Status.PLAYING).copy(hintUsed = true, hint = Hint.Text("Think of water")))
        compose.onNodeWithText("Hint: Think of water").assertExists()
    }

    @Test
    fun `glyph hint prints no line because the glyph screen draws it`() {
        show(attempt(Status.PLAYING).copy(hintUsed = true, hint = Hint.GlyphHint(3, "fox")))
        assert(compose.onAllNodes(hasText("Hint:", substring = true)).fetchSemanticsNodes().isEmpty())
        assert(compose.onAllNodes(hasText("fox", substring = true)).fetchSemanticsNodes().isEmpty())
    }
}
