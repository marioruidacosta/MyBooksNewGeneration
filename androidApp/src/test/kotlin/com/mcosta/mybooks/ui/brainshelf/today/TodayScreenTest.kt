package com.mcosta.mybooks.ui.brainshelf.today

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.mcosta.mybooks.brainshelf.BooksQuizPublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.game.WordIndex
import com.mcosta.mybooks.ui.brainshelf.BrainshelfHome
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import com.mcosta.mybooks.social.SocialException
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `shows three cards and tapping glyph opens its puzzle`() {
        show { DayView("2026-12-14", five()) }
        compose.onNodeWithText("Secret Rule").assertExists()
        // The taller header can push the last card below the test screen; scroll the list to it.
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Bridge"))
        compose.onNodeWithText("Bridge").assertExists()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Glyph"))
        compose.onNodeWithText("Glyph").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Give up")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText("Secret Rule")).assertCountEquals(0)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `a finished day with a profile can be posted`() {
        val play = FakePlay(day = { DayView("2026-12-14", fiveDone()) })
        show(play = play) { DayView("2026-12-14", fiveDone()) }
        compose.onNodeWithText("Post to Community").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Posted to Community")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText("Post to Community")).assertCountEquals(0)
        assertEquals(listOf("2026-12-14"), play.published)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `no post button without a profile`() {
        show(hasProfile = false) { DayView("2026-12-14", fiveDone()) }
        compose.onNodeWithText("Practice past days").assertExists()
        compose.onAllNodes(hasText("Post to Community")).assertCountEquals(0)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `an unfinished day has no post button`() {
        show { DayView("2026-12-14", five()) }
        compose.onAllNodes(hasText("Post to Community")).assertCountEquals(0)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `post failures explain themselves and keep the button`() {
        val play = FakePlay(day = { DayView("2026-12-14", fiveDone()) })
        play.publishFailure = SocialException(SocialException.Kind.SHARING_OFF, "sharing off")
        show(play = play) { DayView("2026-12-14", fiveDone()) }
        compose.onNodeWithText("Post to Community").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Turn on sharing your activity in Account to post.")).fetchSemanticsNodes().isNotEmpty()
        }
        play.publishFailure = IllegalStateException("boom")
        compose.onNodeWithText("Post to Community").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Could not post your result. Try again.")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun show(hasProfile: Boolean = true, play: FakePlay? = null, day: () -> DayView) {
        compose.setContent {
            BrainshelfFrame {
                BrainshelfHome(
                    play ?: FakePlay(day = day),
                    words = { WordIndex(emptyList(), emptySet()) },
                    hasProfile = hasProfile,
                    onOpenAccount = {},
                    onBack = {},
                    clock = { Instant.parse("2026-12-14T10:00:00Z") },
                )
            }
        }
        // The first card: under Brainshelf's top bar and tabs a short screen may not reach the second yet.
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Secret Rule")).fetchSemanticsNodes().isNotEmpty() }
    }

    // A five game day: the quiz is the sixth kind and only shows when the server sends it.
    private val fiveKinds = Kind.entries - Kind.BOOKS_QUIZ

    /** Tile titles in reading order (rows of two); the tall screen keeps every tile composed. */
    private fun titlesTopToBottom(kinds: List<Kind> = fiveKinds): List<String> = kinds.map(::titleOf)
        .map { it to compose.onNodeWithText(it).getBoundsInRoot() }
        .sortedWith(compareBy({ it.second.top }, { it.second.left }))
        .map { it.first }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `shows five cards in order`() {
        show { DayView("2026-12-14", five()) }

        assertEquals(fiveKinds.map(::titleOf), titlesTopToBottom())
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `cards stay in kind order when the server sends another`() {
        show { DayView("2026-12-14", five().reversed()) }

        assertEquals(fiveKinds.map(::titleOf), titlesTopToBottom())
    }

    @Test
    fun `on a normal screen the list scrolls down to the Shelf Order card`() {
        show { DayView("2026-12-14", five()) }

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Shelf Order"))
        compose.onNodeWithText("Shelf Order").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `six tiles in kind order with status`() {
        show { DayView("2026-12-20", sixWithRuleSolved()) }

        assertEquals(Kind.entries.map(::titleOf), titlesTopToBottom(Kind.entries))
        compose.onNodeWithText("Solved · 80 pts").assertExists()
        compose.onNodeWithText("Continue · 3 left").assertExists()
        compose.onNodeWithText("Difficulty 4/7").assertExists()
        compose.onNodeWithContentDescription("3 of 3 stars").assertDoesNotExist()
        compose.onNodeWithContentDescription("2 of 3 stars").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `the next game says Play next and Continue opens it`() {
        show { DayView("2026-12-20", five().mapIndexed { i, p -> if (i < 1) solved(p) else p }) }

        compose.onNodeWithText("Play next").assertExists()
        compose.onNodeWithText("Continue: Glyph").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Give up")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `points caption counts the day`() {
        show { DayView("2026-12-20", sixWithRuleSolved()) }
        compose.onNodeWithText("Today 80 / 600 · 1 of 6 done").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `an older day shows five tiles and max 500`() {
        show { DayView("2026-12-14", five().mapIndexed { i, p -> if (i < 2) solved(p) else p }) }

        compose.onNodeWithText("Today 20 / 500 · 2 of 5 done").assertExists()
        compose.onAllNodes(hasText("Books Quiz")).assertCountEquals(0)
    }

    /** Secret Rule solved for 80, Glyph two wrong tries in, the rest (with the quiz) not started. */
    private fun sixWithRuleSolved(): List<PuzzleView> {
        val p = five()
        val rule = (p[0] as PuzzleView.SecretRule).copy(attempt = attempt(Status.SOLVED, 80))
        val glyph = (p[1] as PuzzleView.Glyph).copy(attempt = attempt().copy(wrongTries = 2))
        val quiz = PuzzleView.BooksQuiz(4, BooksQuizPublic(5, emptyList()), attempt())
        return listOf(quiz, rule, glyph) + p.drop(2)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h3000dp")
    fun `practice day with three puzzles shows three cards and n of 3`() {
        show { DayView("2026-12-14", trio().mapIndexed { i, p -> if (i < 1) solved(p) else p }) }

        compose.onNodeWithText("Today 10 / 300 · 1 of 3 done").assertExists()
        compose.onNodeWithText("Bridge").assertExists()
        compose.onAllNodes(hasText("First Line")).assertCountEquals(0)
        compose.onAllNodes(hasText("Shelf Order")).assertCountEquals(0)
    }

    private fun titleOf(kind: Kind) = when (kind) {
        Kind.SECRET_RULE -> "Secret Rule"
        Kind.GLYPH -> "Glyph"
        Kind.BRIDGE -> "Bridge"
        Kind.FIRST_LINE -> "First Line"
        Kind.SHELF_ORDER -> "Shelf Order"
        Kind.BOOKS_QUIZ -> "Books Quiz"
    }

    private fun solved(p: PuzzleView): PuzzleView {
        val a = attempt(Status.SOLVED, 10)
        return when (p) {
            is PuzzleView.SecretRule -> p.copy(attempt = a)
            is PuzzleView.Glyph -> p.copy(attempt = a)
            is PuzzleView.Bridge -> p.copy(attempt = a)
            is PuzzleView.FirstLine -> p.copy(attempt = a)
            is PuzzleView.ShelfOrder -> p.copy(attempt = a)
            is PuzzleView.BooksQuiz -> p.copy(attempt = a)
        }
    }
}
