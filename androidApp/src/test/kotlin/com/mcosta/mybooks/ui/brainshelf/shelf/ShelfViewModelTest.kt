package com.mcosta.mybooks.ui.brainshelf.shelf

import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.game.ShelfDraft
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Hint
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.ShelfCard
import com.mcosta.mybooks.brainshelf.ShelfPublic
import com.mcosta.mybooks.brainshelf.ShelfTry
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

/** The true publication order is a, b, c, d, e. */
private val right = listOf("a", "b", "c", "d", "e")
private val start = listOf("c", "a", "e", "b", "d")
private val cards = start.map { ShelfCard(it, "Book $it", "Author $it") }

private fun attempt(
    status: Status = Status.PLAYING,
    tries: List<ShelfTry> = emptyList(),
    hint: Hint? = null,
) = AttemptView(status = status, practice = false, score = 0, hintUsed = hint != null, hint = hint, tries = tries)

private fun positionsOf(order: List<String>) = order.mapIndexed { i, id -> right[i] == id }

private class ShelfPlay : PlayApi {
    var failure: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null
    var hasPuzzle = true
    var tries = mutableListOf<ShelfTry>()
    var hint: Hint? = null
    val submitted = mutableListOf<List<String>>()
    val dayCalls = mutableListOf<String>()

    override suspend fun day(date: String): DayView {
        dayCalls += date
        val puzzle = PuzzleView.ShelfOrder(3, ShelfPublic(cards), attempt(tries = tries.toList(), hint = hint))
        return DayView(date, if (hasPuzzle) listOf(puzzle) else emptyList())
    }

    override suspend fun shelfSubmit(date: String, order: List<String>): ActionResult {
        submitted += order
        gate?.await()
        failure?.let { throw it }
        val positions = positionsOf(order)
        if (order == right) {
            // The server keeps only the wrong tries; the solving order is not stored.
            return ActionResult(attempt(Status.SOLVED, tries.toList(), hint).copy(score = 100), Verdict.Shelf(true, positions))
        }
        tries += ShelfTry(order, positions)
        return ActionResult(attempt(tries = tries.toList(), hint = hint), Verdict.Shelf(false, positions))
    }

    override suspend fun hint(date: String, kind: Kind): ActionResult {
        // The server locks the first wrong position of the last try; here that is position 0 holding "a".
        hint = Hint.Lock("a", 0)
        return ActionResult(attempt(tries = tries.toList(), hint = hint), null)
    }

    override suspend fun quizNext(date: String): ActionResult = error("unused")
    override suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult = error("unused")
    override suspend fun giveUp(date: String, kind: Kind): ActionResult = ActionResult(attempt(Status.GAVE_UP, tries.toList(), hint), null)

    override suspend fun today(): DayView = error("unused")
    override suspend fun ruleTest(date: String, item: String): ActionResult = error("unused")
    override suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult = error("unused")
    override suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult = error("unused")
    override suspend fun bridgeLink(date: String, from: String, to: String): ActionResult = error("unused")
    override suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult = error("unused")
    override suspend fun firstLineGuess(date: String, book: String): ActionResult = error("unused")
}

@OptIn(ExperimentalCoroutinesApi::class)
class ShelfViewModelTest {
    private val play = ShelfPlay()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = ShelfViewModel(play, "2026-12-14", saved)

    @Test
    fun `starts in the server's order`() = runTest {
        val vm = viewModel()
        assertNull(vm.state.value.puzzle)
        runCurrent()

        val state = vm.state.value
        assertEquals(start, state.draft.order)
        assertTrue(state.draft.locked.isEmpty())
        assertNull(state.lastPositions)
        assertEquals(4, state.triesLeft)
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
    fun `starts from the last try when there are tries`() = runTest {
        val tried = listOf("a", "c", "b", "d", "e")
        play.tries += ShelfTry(tried, positionsOf(tried))
        val vm = viewModel()
        runCurrent()

        assertEquals(tried, vm.state.value.draft.order)
        assertEquals(positionsOf(tried), vm.state.value.lastPositions)
        assertEquals(3, vm.state.value.triesLeft)
    }

    @Test
    fun `move reorders the draft`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        vm.move(0, 3)

        assertEquals(listOf("a", "e", "b", "c", "d"), vm.state.value.draft.order)
        assertEquals(listOf("a", "e", "b", "c", "d"), saved.get<ArrayList<String>>("order"))
    }

    @Test
    fun `a locked book stays put`() = runTest {
        play.hint = Hint.Lock("a", 0)
        val vm = viewModel()
        runCurrent()

        // "a" sat at position 1; the lock swaps it with the book that was at 0.
        assertEquals(listOf("a", "c", "e", "b", "d"), vm.state.value.draft.order)
        assertEquals(mapOf(0 to "a"), vm.state.value.draft.locked)

        vm.move(0, 3)
        vm.move(2, 0)
        assertEquals(listOf("a", "c", "e", "b", "d"), vm.state.value.draft.order)
        vm.move(1, 4)
        assertEquals(listOf("a", "e", "b", "d", "c"), vm.state.value.draft.order)
    }

    @Test
    fun `move up and down skip a locked book`() = runTest {
        val draft = ShelfDraft(listOf("a", "b", "c", "d", "e"), mapOf(2 to "c"))
        assertEquals(1, draft.moveUpTarget(3))
        assertEquals(3, draft.moveDownTarget(1))
        assertNull(draft.moveUpTarget(0))
        assertNull(draft.moveDownTarget(4))
        // Moving across the lock leaves it in place.
        assertEquals(listOf("a", "d", "c", "b", "e"), draft.move(1, draft.moveDownTarget(1)!!).order)
        assertEquals(listOf("a", "d", "c", "b", "e"), draft.move(3, draft.moveUpTarget(3)!!).order)
        // Nothing to move to when everything on one side is locked.
        val edge = ShelfDraft(listOf("a", "b", "c"), mapOf(0 to "a"))
        assertNull(edge.moveUpTarget(1))
    }

    @Test
    fun `drop target walks each neighbour's own height`() {
        val draft = ShelfDraft(listOf("a", "b", "c", "d", "e"))
        // Card heights in px; the gap between cards is 10.
        val heights = listOf(100f, 300f, 100f, 100f, 100f)
        // Down from 0: past b's middle needs (300 + 10) / 2 = 155.
        assertEquals(0, draft.dropTarget(0, 150f, heights, 10f))
        assertEquals(1, draft.dropTarget(0, 160f, heights, 10f))
        // Past c needs 310 + 55 = 365.
        assertEquals(1, draft.dropTarget(0, 360f, heights, 10f))
        assertEquals(2, draft.dropTarget(0, 370f, heights, 10f))
        // Up from 2 over the tall b: 155 to pass it, then 310 + 55 to pass a.
        assertEquals(2, draft.dropTarget(2, -150f, heights, 10f))
        assertEquals(1, draft.dropTarget(2, -160f, heights, 10f))
        assertEquals(0, draft.dropTarget(2, -370f, heights, 10f))
        // Far past either end stops at the end.
        assertEquals(4, draft.dropTarget(0, 5000f, heights, 10f))
        assertEquals(0, draft.dropTarget(4, -5000f, heights, 10f))
    }

    @Test
    fun `a drop on a locked slot steps back toward the start`() {
        val draft = ShelfDraft(listOf("a", "b", "c", "d", "e"), mapOf(3 to "d", 4 to "e"))
        val heights = List(5) { 100f }
        // From 1 down to 3 or 4 (both locked): back to 2.
        assertEquals(2, draft.dropTarget(1, 220f, heights, 10f))
        assertEquals(2, draft.dropTarget(1, 5000f, heights, 10f))
        // From 2 with only locked slots below: no move.
        assertEquals(2, draft.dropTarget(2, 5000f, heights, 10f))
        val top = ShelfDraft(listOf("a", "b", "c"), mapOf(0 to "a"))
        assertEquals(1, top.dropTarget(1, -5000f, List(3) { 100f }, 10f))
    }

    @Test
    fun `submit is off while the draft is the last tried order`() = runTest {
        val vm = viewModel()
        runCurrent()
        assertTrue(vm.state.value.canSubmit)
        vm.submit()
        runCurrent()
        assertEquals(start, vm.state.value.draft.order)
        assertFalse(vm.state.value.canSubmit)
        vm.submit()
        runCurrent()
        assertEquals(1, play.submitted.size)
        assertEquals(1, vm.state.value.wrongPulse)

        vm.move(0, 1)
        assertTrue(vm.state.value.canSubmit)
    }

    @Test
    fun `submit is off on load when the draft is the last try`() = runTest {
        val tried = listOf("a", "c", "b", "d", "e")
        play.tries += ShelfTry(tried, positionsOf(tried))
        val vm = viewModel()
        runCurrent()
        assertFalse(vm.state.value.canSubmit)
    }

    @Test
    fun `a lock that conflicts with the last try on load is swapped in (marks dropped)`() = runTest {
        val tried = listOf("c", "a", "b", "d", "e")
        play.tries += ShelfTry(tried, positionsOf(tried))
        play.hint = Hint.Lock("a", 0)
        val vm = viewModel()
        runCurrent()

        val state = vm.state.value
        assertEquals(listOf("a", "c", "b", "d", "e"), state.draft.order)
        assertEquals(mapOf(0 to "a"), state.draft.locked)
        assertNull(state.lastPositions)
    }

    @Test
    fun `a hint reply while marks show drops the marks when the swap moves a book`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.submit()
        runCurrent()
        assertEquals(positionsOf(start), vm.state.value.lastPositions)

        vm.hint()
        runCurrent()
        val state = vm.state.value
        assertEquals(listOf("a", "c", "e", "b", "d"), state.draft.order)
        assertNull(state.lastPositions)
    }

    @Test
    fun `a hint reply that moves nothing keeps the marks`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.move(1, 0)
        vm.submit()
        runCurrent()
        val marks = positionsOf(listOf("a", "c", "e", "b", "d"))
        assertEquals(marks, vm.state.value.lastPositions)

        vm.hint()
        runCurrent()
        assertEquals(marks, vm.state.value.lastPositions)
        assertEquals(mapOf(0 to "a"), vm.state.value.draft.locked)
    }

    @Test
    fun `a finished puzzle shows no lock`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.hint()
        runCurrent()
        assertEquals(mapOf(0 to "a"), vm.state.value.draft.locked)

        vm.giveUp()
        runCurrent()
        assertEquals(Status.GAVE_UP, vm.state.value.puzzle!!.attempt.status)
        assertTrue(vm.state.value.draft.locked.isEmpty())
        assertEquals("a", vm.state.value.draft.order[0])
    }

    @Test
    fun `a wrong try marks positions`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.move(1, 0)
        vm.submit()
        runCurrent()

        val state = vm.state.value
        assertEquals(listOf(listOf("a", "c", "e", "b", "d")), play.submitted)
        assertEquals(positionsOf(listOf("a", "c", "e", "b", "d")), state.lastPositions)
        assertEquals(3, state.triesLeft)
        assertEquals(1, state.wrongPulse)
        assertEquals(0, state.solvedPulse)
        assertEquals(listOf("a", "c", "e", "b", "d"), state.draft.order)
        assertFalse(state.busy)
    }

    @Test
    fun `moving a book clears the check marks`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.submit()
        runCurrent()
        assertTrue(vm.state.value.lastPositions != null)

        vm.move(0, 1)
        assertNull(vm.state.value.lastPositions)
    }

    @Test
    fun `the right order solves`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.move(1, 0)
        vm.move(3, 1)
        vm.move(4, 3)
        assertEquals(right, vm.state.value.draft.order)
        vm.submit()
        runCurrent()

        val state = vm.state.value
        val puzzle = state.puzzle!!
        assertEquals(Status.SOLVED, puzzle.attempt.status)
        assertEquals(100, puzzle.attempt.score)
        assertTrue(puzzle.attempt.tries!!.isEmpty())
        assertEquals(1, state.solvedPulse)
        assertEquals(0, state.wrongPulse)
        // A finished puzzle cannot be rearranged.
        vm.move(0, 1)
        assertEquals(right, vm.state.value.draft.order)
    }

    @Test
    fun `ignores a second submit while busy`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.gate = CompletableDeferred()
        vm.submit()
        vm.submit()
        runCurrent()
        assertTrue(vm.state.value.busy)
        vm.move(0, 1)
        play.gate!!.complete(Unit)
        runCurrent()

        assertEquals(listOf(start), play.submitted)
        assertEquals(start, vm.state.value.draft.order)
    }

    @Test
    fun `keeps the draft when the call fails`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.move(0, 4)
        play.failure = GameError.Network
        vm.submit()
        runCurrent()

        var state = vm.state.value
        assertEquals(listOf("a", "e", "b", "d", "c"), state.draft.order)
        assertEquals(GameError.Network, state.error)
        assertFalse(state.busy)

        play.failure = null
        vm.retry()
        runCurrent()
        state = vm.state.value
        assertNull(state.error)
        assertEquals(2, play.submitted.size)
        assertEquals(1, state.puzzle!!.attempt.tries!!.size)
    }

    @Test
    fun `restores the draft from saved state`() = runTest {
        val order = listOf("e", "d", "c", "b", "a")
        val vm = viewModel(SavedStateHandle(mapOf("order" to ArrayList(order))))
        runCurrent()
        assertEquals(order, vm.state.value.draft.order)
    }

    @Test
    fun `a saved order that is not a permutation is ignored`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("order" to arrayListOf("a", "a", "c", "d", "e"))))
        runCurrent()
        assertEquals(start, vm.state.value.draft.order)
    }

    @Test
    fun `hint locks the book from the reply`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.hint()
        runCurrent()

        val state = vm.state.value
        assertTrue(state.puzzle!!.attempt.hintUsed)
        assertEquals(mapOf(0 to "a"), state.draft.locked)
        assertEquals("a", state.draft.order[0])
        assertEquals(listOf("a", "c", "e", "b", "d"), state.draft.order)
    }

    @Test
    fun `give up ends the puzzle and freezes the draft`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.giveUp()
        runCurrent()
        assertEquals(Status.GAVE_UP, vm.state.value.puzzle!!.attempt.status)
        vm.move(0, 1)
        assertEquals(start, vm.state.value.draft.order)
    }

    @Test
    fun `finished error reloads the day instead of repeating`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.failure = GameError.Finished
        vm.submit()
        runCurrent()
        assertEquals(GameError.Finished, vm.state.value.error)

        vm.retry()
        runCurrent()
        assertEquals(2, play.dayCalls.size)
        assertEquals(1, play.submitted.size)
        assertNull(vm.state.value.error)
    }
}
