package com.mcosta.mybooks.ui.brainshelf.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.platform.TextSharer
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BoardRow
import com.mcosta.mybooks.brainshelf.BrainshelfApi
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.FirstLinePublic
import com.mcosta.mybooks.brainshelf.GlyphPublic
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.MyStats
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.SecretRulePublic
import com.mcosta.mybooks.brainshelf.ShelfPublic
import com.mcosta.mybooks.brainshelf.Status

fun attempt(status: Status = Status.PLAYING, score: Int = 0) =
    AttemptView(status = status, practice = false, score = score, hintUsed = false)

/** The three puzzles of a day from before the book games (practice days), with the given scores. */
fun trio(vararg scores: Int): List<PuzzleView> = listOf(
    PuzzleView.SecretRule(3, SecretRulePublic("word", emptyList(), emptyList()), attempt(score = scores.getOrElse(0) { 0 })),
    PuzzleView.Glyph(6, GlyphPublic(emptyList(), emptyList(), emptyList()), attempt(score = scores.getOrElse(1) { 0 })),
    PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), attempt(score = scores.getOrElse(2) { 0 })),
)

/** A finished five game day: solved, failed, gave up, solved, solved; 10 + 20 + 30 + 40 + 50 points. */
fun fiveDone(): List<PuzzleView> = listOf(
    PuzzleView.SecretRule(3, SecretRulePublic("word", emptyList(), emptyList()), attempt(Status.SOLVED, 10)),
    PuzzleView.Glyph(6, GlyphPublic(emptyList(), emptyList(), emptyList()), attempt(Status.FAILED, 20)),
    PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), attempt(Status.GAVE_UP, 30)),
    PuzzleView.FirstLine(2, FirstLinePublic("It was the best of times", emptyList()), attempt(Status.SOLVED, 40)),
    PuzzleView.ShelfOrder(3, ShelfPublic(emptyList()), attempt(Status.SOLVED, 50)),
)

/** The five puzzles of a day, in the backend's order, with the given scores. */
fun five(vararg scores: Int): List<PuzzleView> = trio(*scores) + listOf(
    PuzzleView.FirstLine(2, FirstLinePublic("It was the best of times", emptyList()), attempt(score = scores.getOrElse(3) { 0 })),
    PuzzleView.ShelfOrder(3, ShelfPublic(emptyList()), attempt(score = scores.getOrElse(4) { 0 })),
)

class FakePlay(
    private val events: MutableList<String> = mutableListOf(),
    var day: () -> DayView = { DayView("2026-12-14", five()) },
    var failure: Throwable? = null,
    var stats: MyStats? = null,
    var statsFailure: Throwable? = null,
    var pastDay: (String) -> DayView = { DayView(it, trio()) },
) : BrainshelfApi {
    var todayCalls = 0
        private set

    override suspend fun today(): DayView {
        events += "today"
        todayCalls++
        failure?.let { throw it }
        return day()
    }

    override suspend fun day(date: String): DayView = pastDay(date)
    override suspend fun ruleTest(date: String, item: String): ActionResult = error("unused")
    override suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult = error("unused")
    override suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult = error("unused")
    override suspend fun bridgeLink(date: String, from: String, to: String): ActionResult = error("unused")
    override suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult = error("unused")
    override suspend fun hint(date: String, kind: Kind): ActionResult = error("unused")
    override suspend fun firstLineGuess(date: String, book: String): ActionResult = error("unused")
    override suspend fun shelfSubmit(date: String, order: List<String>): ActionResult = error("unused")
    override suspend fun quizNext(date: String): ActionResult = error("unused")
    override suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult = error("unused")
    override suspend fun giveUp(date: String, kind: Kind): ActionResult = error("unused")
    override suspend fun boardToday(limit: Int): List<BoardRow> = error("unused")
    override suspend fun boardAllTime(limit: Int): List<BoardRow> = error("unused")
    override suspend fun myStats(): MyStats? {
        statsFailure?.let { throw it }
        return stats
    }

    /** Dates posted with [publishDay]; [publishFailure] makes it throw instead. */
    val published = mutableListOf<String>()
    var publishFailure: Throwable? = null

    override suspend fun publishDay(date: String): Long {
        publishFailure?.let { throw it }
        published += date
        return 1L
    }
}

fun brainshelfServices(sharer: TextSharer? = null) = PlatformServices(
    scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Cancelled },
    camera = object : CoverCamera { override suspend fun takePhoto(): ByteArray? = null },
    shrinker = object : PhotoShrinker { override fun shrink(photo: ByteArray, maxSide: Int) = photo },
    documents = object : DocumentPicker {
        override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
        override suspend fun open(mimeTypes: List<String>): ByteArray? = null
    },
    textSharer = sharer,
)

/** Libravio's theme and platform services around a Brainshelf screen under test. */
@Composable
fun BrainshelfFrame(look: Look = Look.LIBRAVIO, sharer: TextSharer? = null, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPlatformServices provides brainshelfServices(sharer)) {
        MyBooksTheme(look) { content() }
    }
}
