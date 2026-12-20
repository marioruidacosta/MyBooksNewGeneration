package com.mcosta.mybooks.ui.brainshelf.glyph

import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.GlyphExample
import com.mcosta.mybooks.brainshelf.GlyphPublic
import com.mcosta.mybooks.brainshelf.Hint
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.Verdict
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.brainshelf.PlayApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val publicGlyph = GlyphPublic(
    examples = listOf(GlyphExample(listOf(1, 2), listOf("red", "fox"))),
    target = listOf(1, 3),
    tiles = listOf("red", "fox", "owl"),
)

private fun attempt(status: Status = Status.PLAYING, wrongTries: Int = 0) =
    AttemptView(status = status, practice = false, score = 0, hintUsed = false, wrongTries = wrongTries)

private class GlyphPlay : PlayApi {
    var failure: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null
    var hasGlyph = true
    var wrongTries = 0
    var correct = false
    var finishedOnSubmit = false
    var startSolved = false
    val submitted = mutableListOf<List<String>>()
    val hints = mutableListOf<Kind>()
    val giveUps = mutableListOf<Kind>()
    val dayCalls = mutableListOf<String>()

    override suspend fun day(date: String): DayView {
        dayCalls += date
        return DayView(
            date,
            listOf(PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), attempt())) +
                listOfNotNull(PuzzleView.Glyph(6, publicGlyph, attempt(if (startSolved) Status.SOLVED else Status.PLAYING, wrongTries)).takeIf { hasGlyph }),
        )
    }

    override suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult {
        submitted += tokens
        gate?.await()
        failure?.let { throw it }
        if (finishedOnSubmit) throw GameError.Finished
        if (correct) return ActionResult(attempt(Status.SOLVED, wrongTries).copy(score = 80), Verdict.Correct(true))
        wrongTries++
        val status = if (wrongTries >= 5) Status.FAILED else Status.PLAYING
        return ActionResult(attempt(status, wrongTries), Verdict.Correct(false))
    }

    override suspend fun hint(date: String, kind: Kind): ActionResult {
        hints += kind
        return ActionResult(attempt(wrongTries = wrongTries).copy(hintUsed = true, hint = Hint.GlyphHint(3, "fox")), null)
    }

    override suspend fun firstLineGuess(date: String, book: String): ActionResult = error("unused")
    override suspend fun shelfSubmit(date: String, order: List<String>): ActionResult = error("unused")
    override suspend fun quizNext(date: String): ActionResult = error("unused")
    override suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult = error("unused")
    override suspend fun giveUp(date: String, kind: Kind): ActionResult {
        giveUps += kind
        return ActionResult(attempt(Status.GAVE_UP, wrongTries), null)
    }

    override suspend fun today(): DayView = error("unused")
    override suspend fun ruleTest(date: String, item: String): ActionResult = error("unused")
    override suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult = error("unused")
    override suspend fun bridgeLink(date: String, from: String, to: String): ActionResult = error("unused")
    override suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult = error("unused")
}

@OptIn(ExperimentalCoroutinesApi::class)
class GlyphViewModelTest {
    private val play = GlyphPlay()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = GlyphViewModel(play, "2026-12-14", saved)

    @Test
    fun `tiles append and answer words remove`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        vm.addTile("red")
        vm.addTile("fox")
        vm.addTile("red")
        assertEquals(listOf("red", "fox", "red"), vm.state.value.answer)

        vm.removeAt(1)
        vm.removeAt(7)
        assertEquals(listOf("red", "red"), vm.state.value.answer)
        assertEquals("red\nred", saved.get<String>("answer"))
    }

    @Test
    fun `wrong answer keeps the answer and shows tries left`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.addTile("owl")
        vm.check()
        runCurrent()

        val state = vm.state.value
        assertEquals(listOf("owl"), vm.state.value.answer)
        assertTrue(state.lastWrong)
        assertEquals(4, state.triesLeft)
        assertEquals(Status.PLAYING, state.view!!.attempt.status)
        assertFalse(state.busy)

        vm.addTile("fox")
        assertFalse(vm.state.value.lastWrong)
    }

    @Test
    fun `the fifth wrong answer ends the attempt`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.addTile("owl")
        repeat(5) {
            vm.check()
            runCurrent()
        }

        val state = vm.state.value
        assertEquals(Status.FAILED, state.view!!.attempt.status)
        assertEquals(0, state.triesLeft)
        assertFalse(state.canCheck)
        vm.check()
        vm.addTile("fox")
        runCurrent()
        assertEquals(5, play.submitted.size)
        assertEquals(listOf("owl"), state.answer)
    }

    @Test
    fun `a right answer solves it`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.correct = true
        vm.addTile("red")
        vm.check()
        runCurrent()

        assertEquals(Status.SOLVED, vm.state.value.view!!.attempt.status)
        assertEquals(80, vm.state.value.view!!.attempt.score)
        assertFalse(vm.state.value.lastWrong)
        assertFalse(vm.state.value.canCheck)
    }

    @Test
    fun `keeps the draft when the call fails`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        play.failure = GameError.Network
        vm.addTile("red")
        vm.addTile("fox")
        vm.check()
        runCurrent()

        assertEquals(listOf("red", "fox"), vm.state.value.answer)
        assertEquals("red\nfox", saved.get<String>("answer"))
        assertEquals(GameError.Network, vm.state.value.error)
        assertFalse(vm.state.value.busy)

        play.failure = null
        play.correct = true
        vm.retry()
        runCurrent()
        assertNull(vm.state.value.error)
        assertEquals(Status.SOLVED, vm.state.value.view!!.attempt.status)
        assertEquals(listOf(listOf("red", "fox"), listOf("red", "fox")), play.submitted)
    }

    @Test
    fun `a rejected token costs nothing and can be dismissed`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.failure = GameError.InvalidItem
        vm.addTile("zzz")
        vm.check()
        runCurrent()

        assertEquals(GameError.InvalidItem, vm.state.value.error)
        assertEquals(0, vm.state.value.view!!.attempt.wrongTries)
        assertFalse(vm.state.value.lastWrong)
        vm.retry()
        assertNull(vm.state.value.error)
        assertEquals(1, play.submitted.size)
    }

    @Test
    fun `ignores a second submit while busy`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.gate = CompletableDeferred()
        vm.addTile("red")
        vm.check()
        vm.check()
        runCurrent()
        assertTrue(vm.state.value.busy)
        assertFalse(vm.state.value.canCheck)
        play.gate!!.complete(Unit)
        runCurrent()

        assertEquals(1, play.submitted.size)
    }

    @Test
    fun `tiles cannot be edited while a check is in flight`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.gate = CompletableDeferred()
        vm.addTile("red")
        vm.check()
        runCurrent()
        assertTrue(vm.state.value.busy)
        assertFalse(vm.state.value.canEdit)

        vm.addTile("fox")
        assertEquals(listOf("red"), vm.state.value.answer)
        play.gate!!.complete(Unit)
        runCurrent()
    }

    @Test
    fun `restores the draft from saved state`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("answer" to "red\nfox")))

        assertEquals(listOf("red", "fox"), vm.state.value.answer)
        runCurrent()
        assertEquals(listOf("red", "fox"), vm.state.value.answer)
        assertTrue(vm.state.value.canCheck)
    }

    @Test
    fun `check is disabled for an empty answer`() = runTest {
        val vm = viewModel()
        runCurrent()
        assertFalse(vm.state.value.canCheck)
        vm.check()
        runCurrent()
        assertTrue(play.submitted.isEmpty())

        vm.addTile("red")
        assertTrue(vm.state.value.canCheck)
        vm.removeAt(0)
        assertFalse(vm.state.value.canCheck)
    }

    @Test
    fun `hint shows the glyph meaning`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.hint()
        runCurrent()

        assertEquals(listOf(Kind.GLYPH), play.hints)
        assertEquals(Hint.GlyphHint(3, "fox"), vm.state.value.view!!.attempt.hint)
    }

    @Test
    fun `give up ends the attempt`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.giveUp()
        runCurrent()

        assertEquals(listOf(Kind.GLYPH), play.giveUps)
        assertEquals(Status.GAVE_UP, vm.state.value.view!!.attempt.status)
    }

    @Test
    fun `a missing glyph puzzle shows no puzzle`() = runTest {
        play.hasGlyph = false
        val vm = viewModel()
        runCurrent()

        assertEquals(GameError.NoPuzzle, vm.state.value.error)
        assertNull(vm.state.value.view)
    }

    @Test
    fun `finished error reloads the day instead of repeating`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.finishedOnSubmit = true
        vm.addTile("red")
        vm.check()
        runCurrent()
        assertEquals(GameError.Finished, vm.state.value.error)

        vm.retry()
        runCurrent()
        assertEquals(2, play.dayCalls.size)
        assertEquals(1, play.submitted.size)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `a repeated identical wrong guess pulses again`() = runTest {
        val vm = viewModel()
        runCurrent()
        assertEquals(0, vm.state.value.wrongPulse)
        vm.addTile("owl")
        vm.check()
        runCurrent()
        assertEquals(1, vm.state.value.wrongPulse)
        vm.check()
        runCurrent()
        assertEquals(2, vm.state.value.wrongPulse)
        assertEquals(0, vm.state.value.solvedPulse)
    }

    @Test
    fun `a live solve pulses once and a network error does not pulse`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.addTile("red")
        play.failure = GameError.Network
        vm.check()
        runCurrent()
        assertEquals(0, vm.state.value.wrongPulse)
        assertEquals(0, vm.state.value.solvedPulse)

        play.failure = null
        play.correct = true
        vm.retry()
        runCurrent()
        assertEquals(1, vm.state.value.solvedPulse)
        assertEquals(0, vm.state.value.wrongPulse)
    }

    @Test
    fun `opening an already solved puzzle does not pulse`() = runTest {
        play.startSolved = true
        val vm = viewModel()
        runCurrent()
        assertEquals(Status.SOLVED, vm.state.value.view!!.attempt.status)
        assertEquals(0, vm.state.value.solvedPulse)
    }

    @Test
    fun `the final wrong try that fails the attempt still pulses`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.addTile("owl")
        repeat(5) {
            vm.check()
            runCurrent()
        }
        assertEquals(Status.FAILED, vm.state.value.view!!.attempt.status)
        assertEquals(5, vm.state.value.wrongPulse)
    }
}
