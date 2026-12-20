package com.mcosta.mybooks.ui.brainshelf.firstline

import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BookChoice
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.FirstLinePublic
import com.mcosta.mybooks.brainshelf.GlyphPublic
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

private val pride = BookChoice("pride", "Pride and Prejudice", "Jane Austen")
private val emma = BookChoice("emma", "Emma", "Jane Austen")
private val jane = BookChoice("jane-eyre", "Jane Eyre", "Charlotte Brontë")
private val moby = BookChoice("moby", "Moby-Dick", "Herman Melville")
private val choices = listOf(pride, emma, jane, moby)

private fun attempt(status: Status = Status.PLAYING, guesses: List<String> = emptyList(), clues: List<String> = listOf("P. a. P.")) =
    AttemptView(status = status, practice = false, score = 0, hintUsed = false, guesses = guesses, clues = clues)

private class FirstLinePlay : PlayApi {
    var failure: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null
    var hasPuzzle = true
    var correctId = "moby"
    val wrong = mutableListOf<String>()
    val calls = mutableListOf<String>()
    val dayCalls = mutableListOf<String>()

    override suspend fun day(date: String): DayView {
        dayCalls += date
        val puzzles = listOf<PuzzleView>(PuzzleView.Glyph(1, GlyphPublic(emptyList(), emptyList(), emptyList()), attempt())) +
            listOfNotNull(
                PuzzleView.FirstLine(2, FirstLinePublic("Call me Ishmael.", choices), attempt(guesses = wrong.toList()))
                    .takeIf { hasPuzzle },
            )
        return DayView(date, puzzles)
    }

    override suspend fun firstLineGuess(date: String, book: String): ActionResult {
        calls += book
        gate?.await()
        failure?.let { throw it }
        if (book == correctId) {
            return ActionResult(attempt(Status.SOLVED, wrong.toList()).copy(score = 100 - 15 * wrong.size), Verdict.Correct(true))
        }
        if (book !in wrong) wrong += book
        val clues = listOf("M. D.", "1850s", "United States").take(wrong.size + 1)
        return ActionResult(attempt(guesses = wrong.toList(), clues = clues), Verdict.Correct(false))
    }

    override suspend fun today(): DayView = error("unused")
    override suspend fun ruleTest(date: String, item: String): ActionResult = error("unused")
    override suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult = error("unused")
    override suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult = error("unused")
    override suspend fun bridgeLink(date: String, from: String, to: String): ActionResult = error("unused")
    override suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult = error("unused")
    override suspend fun shelfSubmit(date: String, order: List<String>): ActionResult = error("unused")
    override suspend fun hint(date: String, kind: Kind): ActionResult = ActionResult(attempt().copy(hintUsed = true), null)
    override suspend fun quizNext(date: String): ActionResult = error("unused")
    override suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult = error("unused")
    override suspend fun giveUp(date: String, kind: Kind): ActionResult = ActionResult(attempt(Status.GAVE_UP), null)
}

@OptIn(ExperimentalCoroutinesApi::class)
class FirstLineViewModelTest {
    private val play = FirstLinePlay()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = FirstLineViewModel(play, "2026-12-14", saved)

    @Test
    fun `loads the puzzle`() = runTest {
        val vm = viewModel()
        assertTrue(vm.state.value.puzzle == null)
        runCurrent()

        val state = vm.state.value
        assertEquals("Call me Ishmael.", state.puzzle!!.public.text)
        assertEquals(Status.PLAYING, state.puzzle!!.attempt.status)
        assertTrue(state.results.isEmpty())
        assertNull(state.error)
        assertFalse(state.busy)
    }

    @Test
    fun `a missing puzzle shows no puzzle`() = runTest {
        play.hasPuzzle = false
        val vm = viewModel()
        runCurrent()
        assertEquals(GameError.NoPuzzle, vm.state.value.error)
    }

    @Test
    fun `search filters the choices`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        vm.query("austen")
        assertEquals(listOf(pride, emma), vm.state.value.results)
        vm.query("bronte")
        assertEquals(listOf(jane), vm.state.value.results)
        vm.query("")
        assertTrue(vm.state.value.results.isEmpty())
        vm.query("zzz")
        assertTrue(vm.state.value.results.isEmpty())
        assertEquals("zzz", saved.get<String>("query"))
    }

    @Test
    fun `a wrong guess shows the new clue`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.query("emma")
        vm.guess(emma)
        runCurrent()

        val state = vm.state.value
        assertEquals(listOf("emma"), play.calls)
        assertEquals(listOf("emma"), state.puzzle!!.attempt.guesses)
        assertEquals(listOf("M. D.", "1850s"), state.puzzle!!.attempt.clues)
        assertEquals(Status.PLAYING, state.puzzle!!.attempt.status)
        assertEquals(1, state.wrongPulse)
        assertEquals(0, state.solvedPulse)
        assertEquals("", state.query)
        assertFalse(state.busy)
    }

    @Test
    fun `a right guess solves`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        vm.query("moby")
        vm.guess(moby)
        runCurrent()

        val state = vm.state.value
        assertEquals(Status.SOLVED, state.puzzle!!.attempt.status)
        assertEquals(100, state.puzzle!!.attempt.score)
        assertEquals(1, state.solvedPulse)
        assertEquals(0, state.wrongPulse)
        assertEquals("", state.query)
        assertEquals("", saved.get<String>("query"))
    }

    @Test
    fun `ignores a second guess while busy`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.gate = CompletableDeferred()
        vm.guess(emma)
        vm.guess(pride)
        runCurrent()
        assertTrue(vm.state.value.busy)
        play.gate!!.complete(Unit)
        runCurrent()

        assertEquals(listOf("emma"), play.calls)
    }

    @Test
    fun `keeps the query when the call fails`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.query("emma")
        play.failure = GameError.Network
        vm.guess(emma)
        runCurrent()

        var state = vm.state.value
        assertEquals("emma", state.query)
        assertEquals(listOf(emma), state.results)
        assertEquals(GameError.Network, state.error)
        assertFalse(state.busy)

        play.failure = null
        vm.retry()
        runCurrent()
        state = vm.state.value
        assertNull(state.error)
        assertEquals(listOf("emma", "emma"), play.calls)
        assertEquals(listOf("emma"), state.puzzle!!.attempt.guesses)
    }

    @Test
    fun `restores the query from saved state`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("query" to "jane")))
        runCurrent()

        val state = vm.state.value
        assertEquals("jane", state.query)
        assertEquals(listOf(pride, emma, jane), state.results)
    }

    @Test
    fun `already guessed books are not offered again`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.guess(emma)
        runCurrent()
        vm.query("austen")

        assertEquals(listOf(pride), vm.state.value.results)
    }

    @Test
    fun `hint and give up work and stop the search`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.hint()
        runCurrent()
        assertTrue(vm.state.value.puzzle!!.attempt.hintUsed)

        vm.query("emma")
        vm.giveUp()
        runCurrent()
        assertEquals(Status.GAVE_UP, vm.state.value.puzzle!!.attempt.status)
        assertTrue(vm.state.value.results.isEmpty())
    }

    @Test
    fun `finished error reloads the day instead of repeating`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.failure = GameError.Finished
        vm.guess(emma)
        runCurrent()
        assertEquals(GameError.Finished, vm.state.value.error)

        vm.retry()
        runCurrent()
        assertEquals(2, play.dayCalls.size)
        assertEquals(1, play.calls.size)
        assertNull(vm.state.value.error)
    }
}
