package com.mcosta.mybooks.ui.brainshelf.bridge

import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.game.WordIndex
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.DayView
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

private fun attempt(status: Status = Status.PLAYING) =
    AttemptView(status = status, practice = false, score = 0, hintUsed = false)

private class BridgePlay : PlayApi {
    var failure: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null
    var hasBridge = true
    var linkResult = "valid"
    var chainVerdict: Verdict.Chain = Verdict.Chain(ok = true, links = 3, reason = null, at = null)
    var chainFailure: Throwable? = null
    var finishedOnLink = false
    val links = mutableListOf<Pair<String, String>>()
    val chains = mutableListOf<List<String>>()
    val hints = mutableListOf<Kind>()
    val giveUps = mutableListOf<Kind>()
    val dayCalls = mutableListOf<String>()

    override suspend fun day(date: String): DayView {
        dayCalls += date
        return DayView(
            date,
            listOf(PuzzleView.Glyph(6, GlyphPublic(emptyList(), emptyList(), emptyList()), attempt())) +
                listOfNotNull(PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), attempt()).takeIf { hasBridge }),
        )
    }

    override suspend fun bridgeLink(date: String, from: String, to: String): ActionResult {
        links += from to to
        gate?.await()
        failure?.let { throw it }
        if (finishedOnLink) throw GameError.Finished
        return ActionResult(attempt(), Verdict.Link(linkResult))
    }

    override suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult {
        chains += chain
        gate?.await()
        failure?.let { throw it }
        chainFailure?.let { throw it }
        val solved = chainVerdict.ok
        return ActionResult(attempt(if (solved) Status.SOLVED else Status.PLAYING).copy(score = if (solved) 70 else 0), chainVerdict)
    }

    override suspend fun hint(date: String, kind: Kind): ActionResult {
        hints += kind
        return ActionResult(attempt().copy(hintUsed = true, hint = Hint.Text("Think of the night sky")), null)
    }

    override suspend fun firstLineGuess(date: String, book: String): ActionResult = error("unused")
    override suspend fun shelfSubmit(date: String, order: List<String>): ActionResult = error("unused")
    override suspend fun quizNext(date: String): ActionResult = error("unused")
    override suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult = error("unused")
    override suspend fun giveUp(date: String, kind: Kind): ActionResult {
        giveUps += kind
        return ActionResult(attempt(Status.GAVE_UP), null)
    }

    override suspend fun today(): DayView = error("unused")
    override suspend fun ruleTest(date: String, item: String): ActionResult = error("unused")
    override suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult = error("unused")
    override suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult = error("unused")
}

private val index = WordIndex(listOf("cat", "car", "card", "care", "cart", "dog", "moon", "night"), setOf("car", "cat"))

@OptIn(ExperimentalCoroutinesApi::class)
class BridgeViewModelTest {
    private val play = BridgePlay()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle(), words: suspend () -> WordIndex = { index }) =
        BridgeViewModel(play, words, "2026-12-14", saved)

    @Test
    fun `valid link appends the word`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        vm.setInput("dog")
        vm.add()
        runCurrent()

        val state = vm.state.value
        assertEquals(listOf("cat", "dog"), state.draft!!.words)
        assertEquals(listOf("cat" to "dog"), play.links)
        assertEquals("", state.input)
        assertTrue(state.suggestions.isEmpty())
        assertNull(state.message)
        assertEquals(1, state.draft!!.links)
        assertEquals("cat\ndog", saved.get<String>("words"))
        assertTrue(play.chains.isEmpty())
    }

    @Test
    fun `input and suggestions are trimmed and lower cased`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("  Dog ")
        vm.add()
        runCurrent()
        assertEquals(listOf("cat", "dog"), vm.state.value.draft!!.words)
        assertEquals("dog", play.links.single().second)

        vm.pickSuggestion(" Night ")
        assertEquals("night", vm.state.value.input)
    }

    @Test
    fun `rejected link costs nothing and keeps the input`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.linkResult = "invalid"
        vm.setInput("dog")
        vm.add()
        runCurrent()

        var state = vm.state.value
        assertEquals(BridgeMessage.NoLink("cat", "dog"), state.message)
        assertEquals("dog", state.input)
        assertEquals(listOf("cat"), state.draft!!.words)
        assertFalse(state.busy)

        play.linkResult = "unknown_word"
        vm.add()
        runCurrent()
        state = vm.state.value
        assertEquals(BridgeMessage.UnknownWord, state.message)
        assertEquals("dog", state.input)
        assertEquals(listOf("cat"), state.draft!!.words)

        vm.setInput("do")
        assertNull(vm.state.value.message)
    }

    @Test
    fun `an unexpected link result is treated as a failed check`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.linkResult = "maybe"
        vm.setInput("dog")
        vm.add()
        runCurrent()

        val state = vm.state.value
        assertEquals(BridgeMessage.CheckFailed, state.message)
        assertEquals(listOf("cat"), state.draft!!.words)
        assertEquals("dog", state.input)
        assertNull(state.error)
        assertFalse(state.busy)
    }

    @Test
    fun `a word already in the chain is refused without a call`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("cat")
        vm.add()
        runCurrent()

        assertEquals(BridgeMessage.AlreadyUsed("cat"), vm.state.value.message)
        assertTrue(play.links.isEmpty())
    }

    @Test
    fun `adding the target submits the chain`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("dog")
        vm.add()
        runCurrent()
        vm.setInput("moon")
        vm.add()
        runCurrent()

        assertEquals(listOf(listOf("cat", "dog", "moon")), play.chains)
        val state = vm.state.value
        assertEquals(Status.SOLVED, state.view!!.attempt.status)
        assertEquals(70, state.view!!.attempt.score)
        assertTrue(state.draft!!.isComplete)
        assertFalse(state.canAdd)
        assertFalse(state.busy)
    }

    @Test
    fun `rejected chain keeps the draft and shows the reason`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        play.chainVerdict = Verdict.Chain(ok = false, links = null, reason = "broken_link", at = 1)
        vm.setInput("moon")
        vm.add()
        runCurrent()

        val state = vm.state.value
        assertEquals(BridgeMessage.ChainRejected("broken_link", 1), state.message)
        assertEquals(listOf("cat", "moon"), state.draft!!.words)
        assertEquals("cat\nmoon", saved.get<String>("words"))
        assertEquals(Status.PLAYING, state.view!!.attempt.status)
        assertFalse(state.busy)

        vm.undo()
        assertEquals(listOf("cat"), vm.state.value.draft!!.words)
        assertNull(vm.state.value.message)
    }

    @Test
    fun `suggestions come from the word index`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("ca")
        assertEquals(listOf("car", "card", "care", "cart"), vm.state.value.suggestions) // "cat" is already the start

        vm.setInput("zz")
        assertTrue(vm.state.value.suggestions.isEmpty())
        vm.setInput("")
        assertTrue(vm.state.value.suggestions.isEmpty())
    }

    @Test
    fun `suggestions appear once the word list has loaded`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val vm = viewModel(words = {
            gate.await()
            index
        })
        runCurrent()
        vm.setInput("ca")
        assertTrue(vm.state.value.suggestions.isEmpty())

        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("car", "card", "care", "cart"), vm.state.value.suggestions)
    }

    @Test
    fun `keeps the draft when the call fails`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        vm.setInput("dog")
        vm.add()
        runCurrent()
        play.failure = GameError.Network
        vm.setInput("moon")
        vm.add()
        runCurrent()

        var state = vm.state.value
        assertEquals(listOf("cat", "dog"), state.draft!!.words)
        assertEquals("moon", state.input)
        assertEquals(GameError.Network, state.error)
        assertFalse(state.busy)

        play.failure = null
        vm.retry()
        runCurrent()
        state = vm.state.value
        assertNull(state.error)
        assertEquals(Status.SOLVED, state.view!!.attempt.status)
        assertEquals(listOf(listOf("cat", "dog", "moon")), play.chains)
    }

    @Test
    fun `a failed chain submit retries the submit not the link`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("moon")
        play.chainFailure = GameError.Network
        vm.add()
        runCurrent()

        assertEquals(GameError.Network, vm.state.value.error)
        assertEquals(listOf("cat", "moon"), vm.state.value.draft!!.words)

        play.chainFailure = null
        vm.retry()
        runCurrent()
        assertEquals(1, play.links.size)
        assertEquals(listOf(listOf("cat", "moon"), listOf("cat", "moon")), play.chains)
        assertEquals(Status.SOLVED, vm.state.value.view!!.attempt.status)
    }

    @Test
    fun `undo after a failed submit clears the error`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("moon")
        play.chainFailure = GameError.Network
        vm.add()
        runCurrent()
        assertEquals(GameError.Network, vm.state.value.error)

        vm.undo()
        assertNull(vm.state.value.error)
        assertEquals(listOf("cat"), vm.state.value.draft!!.words)
    }

    @Test
    fun `suggestions leave out words already in the chain`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("words" to "cat\ncar")))
        runCurrent()
        vm.setInput("ca")
        assertEquals(listOf("card", "care", "cart"), vm.state.value.suggestions)
    }

    @Test
    fun `ignores a second submit while busy`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.gate = CompletableDeferred()
        vm.setInput("dog")
        vm.add()
        vm.add()
        runCurrent()
        assertTrue(vm.state.value.busy)
        assertFalse(vm.state.value.canAdd)
        play.gate!!.complete(Unit)
        runCurrent()

        assertEquals(1, play.links.size)
        assertEquals(listOf("cat", "dog"), vm.state.value.draft!!.words)
    }

    @Test
    fun `input and undo are ignored while a call is in flight`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("dog")
        vm.add()
        runCurrent()
        vm.setInput("night")
        play.gate = CompletableDeferred()
        vm.add()
        runCurrent()
        assertTrue(vm.state.value.busy)

        vm.setInput("other")
        vm.undo()
        vm.pickSuggestion("car")
        assertEquals("night", vm.state.value.input)
        assertEquals(listOf("cat", "dog"), vm.state.value.draft!!.words)

        play.gate!!.complete(Unit)
        runCurrent()
        assertEquals(listOf("cat", "dog", "night"), vm.state.value.draft!!.words)
    }

    @Test
    fun `restores the draft from saved state`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("words" to "cat\ndog", "input" to "ni")))
        runCurrent()

        val state = vm.state.value
        assertEquals(listOf("cat", "dog"), state.draft!!.words)
        assertEquals("ni", state.input)
        assertEquals(listOf("night"), state.suggestions)
        assertTrue(state.canAdd)
    }

    @Test
    fun `a saved chain for another puzzle is dropped`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("words" to "owl\nfox")))
        runCurrent()
        assertEquals(listOf("cat"), vm.state.value.draft!!.words)
    }

    @Test
    fun `undo removes the last word and never the start`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("dog")
        vm.add()
        runCurrent()
        assertTrue(vm.state.value.canUndo)

        vm.undo()
        vm.undo()
        assertEquals(listOf("cat"), vm.state.value.draft!!.words)
        assertFalse(vm.state.value.canUndo)
    }

    @Test
    fun `a full chain asks the player to undo`() = runTest {
        val vm = viewModel()
        runCurrent()
        assertFalse(vm.state.value.needsUndo)
        for (word in listOf("dog", "car", "card", "care")) {
            vm.setInput(word)
            vm.add()
            runCurrent()
        }

        val state = vm.state.value
        assertEquals(4, state.draft!!.links)
        assertFalse(state.canAdd)
        assertTrue(state.needsUndo)
        vm.setInput("night")
        vm.add()
        runCurrent()
        assertEquals(4, play.links.size)
    }

    @Test
    fun `hint and give up work`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.hint()
        runCurrent()
        assertEquals(listOf(Kind.BRIDGE), play.hints)
        assertEquals(Hint.Text("Think of the night sky"), vm.state.value.view!!.attempt.hint)

        vm.giveUp()
        runCurrent()
        assertEquals(listOf(Kind.BRIDGE), play.giveUps)
        assertEquals(Status.GAVE_UP, vm.state.value.view!!.attempt.status)
        assertFalse(vm.state.value.canAdd)
    }

    @Test
    fun `a missing bridge puzzle shows no puzzle`() = runTest {
        play.hasBridge = false
        val vm = viewModel()
        runCurrent()

        assertEquals(GameError.NoPuzzle, vm.state.value.error)
        assertNull(vm.state.value.view)
    }

    @Test
    fun `finished error reloads the day instead of repeating`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.finishedOnLink = true
        vm.setInput("dog")
        vm.add()
        runCurrent()
        assertEquals(GameError.Finished, vm.state.value.error)

        vm.retry()
        runCurrent()
        assertEquals(2, play.dayCalls.size)
        assertEquals(1, play.links.size)
        assertNull(vm.state.value.error)
        assertEquals(listOf("cat"), vm.state.value.draft!!.words)
    }

    @Test
    fun `rejected links and chains pulse but a failed check does not`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.linkResult = "invalid"
        vm.setInput("dog")
        vm.add()
        runCurrent()
        assertEquals(1, vm.state.value.wrongPulse)
        vm.add()
        runCurrent()
        assertEquals(2, vm.state.value.wrongPulse)

        play.linkResult = "unknown_word"
        vm.add()
        runCurrent()
        assertEquals(3, vm.state.value.wrongPulse)

        play.linkResult = "maybe"
        vm.add()
        runCurrent()
        assertEquals(3, vm.state.value.wrongPulse)

        play.linkResult = "valid"
        play.chainVerdict = Verdict.Chain(ok = false, links = null, reason = "broken_link", at = 1)
        vm.setInput("moon")
        vm.add()
        runCurrent()
        assertEquals(4, vm.state.value.wrongPulse)
        assertEquals(0, vm.state.value.solvedPulse)
    }

    @Test
    fun `a live solve bursts once`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setInput("moon")
        vm.add()
        runCurrent()
        assertEquals(Status.SOLVED, vm.state.value.view!!.attempt.status)
        assertEquals(1, vm.state.value.solvedPulse)
        assertEquals(0, vm.state.value.wrongPulse)
    }
}
