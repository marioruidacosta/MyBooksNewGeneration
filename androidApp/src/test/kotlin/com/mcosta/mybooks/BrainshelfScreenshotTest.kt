package com.mcosta.mybooks

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BoardRow
import com.mcosta.mybooks.brainshelf.BookChoice
import com.mcosta.mybooks.brainshelf.BrainshelfApi
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.FirstLinePublic
import com.mcosta.mybooks.brainshelf.GlyphExample
import com.mcosta.mybooks.brainshelf.GlyphPublic
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.RuleTest
import com.mcosta.mybooks.brainshelf.SecretRulePublic
import com.mcosta.mybooks.brainshelf.ShelfCard
import com.mcosta.mybooks.brainshelf.ShelfPublic
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.game.WordIndex
import com.mcosta.mybooks.data.BrainshelfLook
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.brainshelf.arcade.ArcadeDayViewModel
import com.mcosta.mybooks.ui.brainshelf.arcade.ArcadeNav
import com.mcosta.mybooks.ui.brainshelf.arcade.BrainshelfTheme
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalArcadeDay
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.arcadePage
import com.mcosta.mybooks.ui.brainshelf.quiz.QuizPlay
import com.mcosta.mybooks.ui.brainshelf.quiz.QuizScreen
import com.mcosta.mybooks.ui.brainshelf.quiz.QuizViewModel
import com.mcosta.mybooks.ui.brainshelf.quiz.right
import com.mcosta.mybooks.ui.brainshelf.quiz.wrong
import com.mcosta.mybooks.ui.brainshelf.about.AboutScreen
import com.mcosta.mybooks.ui.brainshelf.board.BoardContent
import com.mcosta.mybooks.ui.brainshelf.board.BoardUiState
import com.mcosta.mybooks.ui.brainshelf.bridge.BridgeScreen
import com.mcosta.mybooks.ui.brainshelf.bridge.BridgeViewModel
import com.mcosta.mybooks.ui.brainshelf.firstline.FirstLineScreen
import com.mcosta.mybooks.ui.brainshelf.firstline.FirstLineViewModel
import com.mcosta.mybooks.ui.brainshelf.glyph.GlyphScreen
import com.mcosta.mybooks.ui.brainshelf.glyph.GlyphViewModel
import com.mcosta.mybooks.ui.brainshelf.rule.RuleScreen
import com.mcosta.mybooks.ui.brainshelf.rule.RuleViewModel
import com.mcosta.mybooks.ui.brainshelf.shelf.ShelfScreen
import com.mcosta.mybooks.ui.brainshelf.shelf.ShelfViewModel
import com.mcosta.mybooks.ui.brainshelf.today.BrainshelfFrame
import com.mcosta.mybooks.ui.brainshelf.today.FakePlay
import com.mcosta.mybooks.ui.brainshelf.today.fiveDone
import com.mcosta.mybooks.platform.TextSharer
import com.mcosta.mybooks.ui.brainshelf.today.TodayScreen
import com.mcosta.mybooks.ui.brainshelf.today.TodayViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.time.Instant

private const val DATE = "2026-12-14"

private fun playing(score: Int = 0) = AttemptView(Status.PLAYING, practice = false, score = score, hintUsed = false)

/** A day with real-looking puzzles: two finished, three still open. */
private val day = DayView(
    DATE,
    listOf(
        PuzzleView.SecretRule(
            3,
            SecretRulePublic("word", listOf(RuleTest("apple", true), RuleTest("stone", false), RuleTest("orange", true)), listOf("idea", "table", "ocean", "lamp")),
            playing().copy(tests = listOf(RuleTest("eagle", true))),
        ),
        PuzzleView.Glyph(
            4,
            GlyphPublic(
                listOf(GlyphExample(listOf(5, 66), listOf("big", "river")), GlyphExample(listOf(66, 129), listOf("river", "runs"))),
                listOf(5, 129),
                listOf("big", "river", "runs", "small"),
            ),
            playing(),
        ),
        PuzzleView.Bridge(2, BridgePublic("ocean", "book", 4), AttemptView(Status.SOLVED, false, 80, false)),
        PuzzleView.FirstLine(
            5,
            FirstLinePublic(
                "It was a bright cold day in April, and the clocks were striking thirteen.",
                listOf(BookChoice("b1", "Nineteen Eighty-Four", "George Orwell"), BookChoice("b2", "Brave New World", "Aldous Huxley")),
            ),
            playing(),
        ),
        PuzzleView.ShelfOrder(
            3,
            ShelfPublic(
                listOf(
                    ShelfCard("s1", "Dracula", "Bram Stoker"),
                    ShelfCard("s2", "Emma", "Jane Austen"),
                    ShelfCard("s3", "Ulysses", "James Joyce"),
                    ShelfCard("s4", "Middlemarch", "George Eliot"),
                    ShelfCard("s5", "Moby-Dick", "Herman Melville"),
                ),
            ),
            AttemptView(Status.FAILED, false, 0, false),
        ),
        QuizPlay(answered = listOf(right(0))).puzzle(),
    ),
)

/** Question 2 open with 14 s left, question 1 answered right. */
private fun openQuiz() = QuizPlay(answered = listOf(right(0)), secondsLeft = 14).also { it.current = it.question(1) }

/** All five answered, no explanation yet: the finish screen lists the answers. */
private fun finishedQuiz() = QuizPlay(answered = listOf(right(0), wrong(1), right(2), right(3), wrong(4)))

private val board = BoardUiState(
    rows = listOf(
        BoardRow(1, "a", "ana", "Ana Lima", null, 412, 6, false),
        BoardRow(2, "b", "rui", "Rui Costa", null, 380, 2, true),
        BoardRow(3, "c", "eva", "Eva", null, 355, 0, false),
        BoardRow(4, "d", "joao", "João Matos", null, 300, 1, false),
        BoardRow(5, "e", "marta", "Marta", null, 290, 0, false),
    ),
    loading = false,
)

/** Brainshelf's screens in every Libravio look, saved as images under build/screenshots/brainshelf. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h1400dp-xxhdpi")
class BrainshelfScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/screenshots/brainshelf").apply { mkdirs() }
    private val clock = { Instant.parse("${DATE}T10:00:00Z") }
    private val play: BrainshelfApi = object : BrainshelfApi by FakePlay(day = { day }) {
        override suspend fun day(date: String): DayView = day
    }

    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "today" to { TodayScreen(remember { TodayViewModel(play, clock) }, clock, onOpenPuzzle = { _, _ -> }, onPractice = {}) },
        "todaydone" to {
            val done = remember { FakePlay(day = { DayView(DATE, fiveDone()) }) }
            TodayScreen(remember { TodayViewModel(done, clock) }, clock, onOpenPuzzle = { _, _ -> }, onPractice = {}, canPost = true)
        },
        "rule" to { RuleScreen(remember { RuleViewModel(play, DATE, SavedStateHandle()) }) },
        "glyph" to { GlyphScreen(remember { GlyphViewModel(play, DATE, SavedStateHandle()) }) },
        "bridge" to { BridgeScreen(remember { BridgeViewModel(play, { WordIndex(listOf("ocean", "sea", "book"), emptySet()) }, DATE, SavedStateHandle()) }) },
        "firstline" to { FirstLineScreen(remember { FirstLineViewModel(play, DATE, SavedStateHandle()) }) },
        "shelf" to { ShelfScreen(remember { ShelfViewModel(play, DATE, SavedStateHandle()) }) },
        "quiz" to { QuizScreen(remember { QuizViewModel(openQuiz(), DATE) }) },
        "quizfinish" to { QuizScreen(remember { QuizViewModel(finishedQuiz(), DATE) }) },
        "board" to { BoardContent(board, hasProfile = false, onOpenAccount = {}, onSelectTab = {}, onRetry = {}) },
        "about" to { AboutScreen() },
    )

    private fun shootAll(look: Look, brainshelfLook: BrainshelfLook = BrainshelfLook.THEME) {
        var index by mutableIntStateOf(0)
        val arcadeDay = ArcadeDayViewModel(play, DATE)
        compose.setContent {
            BrainshelfFrame(look, sharer = TextSharer {}) {
                BrainshelfTheme(brainshelfLook) {
                    CompositionLocalProvider(LocalArcadeDay provides ArcadeNav(arcadeDay, onNext = {}, onBoard = {})) {
                        Box(Modifier.fillMaxSize().arcadePage(LocalBrainshelfPalette.current)) { screens[index].second() }
                    }
                }
            }
        }
        screens.forEachIndexed { i, (name, _) ->
            index = i
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(out, "${look.name.lowercase()}-${brainshelfLook.name.lowercase()}-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun classic() = shootAll(Look.CLASSIC)
    @Test fun classicLight() = shootAll(Look.CLASSIC_LIGHT)
    @Test fun classicDark() = shootAll(Look.CLASSIC_DARK)
    @Test fun libravio() = shootAll(Look.LIBRAVIO)
    @Test fun readingRoom() = shootAll(Look.READING_ROOM)
    @Test fun cardCatalogue() = shootAll(Look.CARD_CATALOGUE)
    @Test fun ink() = shootAll(Look.INK)
    @Test fun paperback() = shootAll(Look.PAPERBACK)
    @Test fun azulejo() = shootAll(Look.AZULEJO)
    @Test fun libravioArcade() = shootAll(Look.LIBRAVIO, BrainshelfLook.ARCADE)
    @Test fun readingRoomArcade() = shootAll(Look.READING_ROOM, BrainshelfLook.ARCADE)
}
