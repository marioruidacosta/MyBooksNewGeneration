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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.ui.brainshelf.arcade.ArcadeDayViewModel
import com.mcosta.mybooks.ui.brainshelf.arcade.ArcadeNav
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalArcadeDay
import com.mcosta.mybooks.ui.brainshelf.arcade.Lives
import com.mcosta.mybooks.ui.brainshelf.today.FakePlay
import com.mcosta.mybooks.ui.brainshelf.today.five
import org.junit.Assert.assertEquals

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

    @Test
    fun playingShowsLivesPotAndPowerUp() {
        compose.setContent {
            BrainshelfFrame {
                PuzzleChrome(
                    attempt(Status.PLAYING), Kind.SECRET_RULE, Instant.parse("2026-12-15T00:10:00Z"), {}, {}, busy = false,
                    lives = Lives(2, 3, "2 of 3 free tests left"), pot = 95,
                ) {}
            }
        }
        compose.onNodeWithContentDescription("2 of 3 free tests left").assertExists()
        compose.onNodeWithContentDescription("95 points possible").assertExists()
        compose.onNodeWithText("Hint −30%").assertExists()
        compose.onNodeWithText("Give up").assertExists()
    }

    private fun finished(solvedPulse: Int, onNext: (Kind) -> Unit = {}) {
        val day = ArcadeDayViewModel(FakePlay(pastDay = { DayView(it, five()) }), "2026-12-14")
        compose.setContent {
            BrainshelfFrame {
                CompositionLocalProvider(LocalArcadeDay provides ArcadeNav(day, onNext, onBoard = {})) {
                    PuzzleChrome(
                        attempt(Status.SOLVED).copy(score = 80), Kind.SECRET_RULE, Instant.parse("2026-12-15T00:10:00Z"), {}, {},
                        busy = false, solvedPulse = solvedPulse,
                    ) {}
                }
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Next: Glyph")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun finishedShowsTheFinishScreenWithNext() {
        val nexts = mutableListOf<Kind>()
        finished(solvedPulse = 1) { nexts += it }
        compose.onNodeWithText("+80").assertExists()
        compose.onNodeWithText("Today").assertExists()
        compose.onNodeWithText("80 / 500").assertExists()
        compose.onNodeWithText("Next: Glyph").performClick()
        assertEquals(listOf(Kind.GLYPH), nexts)
        compose.onNodeWithTag("confetti").assertExists()
    }

    @Test
    fun reopeningAFinishedGameHasNoConfetti() {
        finished(solvedPulse = 0)
        compose.onNodeWithTag("confetti").assertDoesNotExist()
    }
}
