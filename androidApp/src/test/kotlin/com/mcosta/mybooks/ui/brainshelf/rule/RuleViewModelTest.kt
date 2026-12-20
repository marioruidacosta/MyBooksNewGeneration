package com.mcosta.mybooks.ui.brainshelf.rule

import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.GlyphPublic
import com.mcosta.mybooks.brainshelf.Hint
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.RuleTest
import com.mcosta.mybooks.brainshelf.SecretRulePublic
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

private val checkItems = listOf("moss", "oak", "fern", "rock", "lily")

private fun attempt(
    status: Status = Status.PLAYING,
    tests: List<RuleTest>? = emptyList(),
    practice: Boolean = false,
) = AttemptView(status = status, practice = practice, score = 0, hintUsed = false, tests = tests)

private class RulePlay : PlayApi {
    var failure: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null
    var tests = emptyList<RuleTest>()
    var classifyStatus = Status.FAILED
    var hasRule = true
    val hints = mutableListOf<Kind>()
    val giveUps = mutableListOf<Kind>()
    var finishedOnTest = false
    val classified = mutableListOf<List<Boolean>>()
    val dayCalls = mutableListOf<String>()

    override suspend fun day(date: String): DayView {
        dayCalls += date
        return DayView(
            date,
            listOf(
                PuzzleView.Glyph(1, GlyphPublic(emptyList(), emptyList(), emptyList()), attempt()),
            ) + listOfNotNull(
                PuzzleView.SecretRule(3, SecretRulePublic("word", listOf(RuleTest("rose", true)), checkItems), attempt(tests = tests))
                    .takeIf { hasRule },
            ) + listOf(
                PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), attempt()),
            ),
        )
    }

    override suspend fun ruleTest(date: String, item: String): ActionResult {
        gate?.await()
        failure?.let { throw it }
        if (finishedOnTest) throw GameError.Finished
        tests = tests + RuleTest(item, true)
        return ActionResult(attempt(tests = tests), Verdict.RuleTested(item, true))
    }

    override suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult {
        classified += answers
        gate?.await()
        failure?.let { throw it }
        val score = if (classifyStatus == Status.SOLVED) 70 else 0
        return ActionResult(attempt(classifyStatus, tests).copy(score = score), Verdict.Correct(classifyStatus == Status.SOLVED))
    }

    override suspend fun hint(date: String, kind: Kind): ActionResult {
        hints += kind
        return ActionResult(attempt(tests = tests).copy(hintUsed = true, hint = Hint.Text("It is about plants")), null)
    }

    override suspend fun firstLineGuess(date: String, book: String): ActionResult = error("unused")
    override suspend fun shelfSubmit(date: String, order: List<String>): ActionResult = error("unused")
    override suspend fun quizNext(date: String): ActionResult = error("unused")
    override suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult = error("unused")
    override suspend fun giveUp(date: String, kind: Kind): ActionResult {
        giveUps += kind
        return ActionResult(attempt(Status.GAVE_UP, tests), null)
    }

    override suspend fun today(): DayView = error("unused")
    override suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult = error("unused")
    override suspend fun bridgeLink(date: String, from: String, to: String): ActionResult = error("unused")
    override suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult = error("unused")
}

@OptIn(ExperimentalCoroutinesApi::class)
class RuleViewModelTest {
    private val play = RulePlay()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = RuleViewModel(play, "2026-12-14", saved)

    @Test
    fun `test is disabled once the 50 test limit is reached`() = runTest {
        play.tests = (1..MAX_TESTS - 1).map { RuleTest("item$it", true) }
        val vm = viewModel()
        runCurrent()
        vm.setItem("one more")
        assertTrue(vm.state.value.canTest)

        vm.test()
        runCurrent()
        vm.setItem("too many")
        assertFalse(vm.state.value.testsLeft)
        assertFalse(vm.state.value.canTest)
        val calls = play.tests.size
        vm.test()
        runCurrent()
        assertEquals(calls, play.tests.size)
    }

    @Test
    fun `loads the secret rule puzzle of the day`() = runTest {
        val vm = viewModel()
        runCurrent()

        assertEquals(listOf("2026-12-14"), play.dayCalls)
        assertEquals(3, vm.state.value.view?.difficulty)
        assertEquals(List(5) { null }, vm.state.value.answers)
    }

    @Test
    fun `a tested item is added and the field clears`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setItem("moss")
        vm.test()
        runCurrent()

        assertEquals(listOf(RuleTest("moss", true)), vm.state.value.view?.attempt?.tests)
        assertEquals("", vm.state.value.itemDraft)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `invalid item keeps the text and costs nothing`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.failure = GameError.InvalidItem
        vm.setItem("zzzz")
        vm.test()
        runCurrent()

        assertEquals("zzzz", vm.state.value.itemDraft)
        assertEquals(emptyList<RuleTest>(), vm.state.value.view?.attempt?.tests)
        assertEquals(GameError.InvalidItem, vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `keeps the draft when the call fails`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        play.failure = GameError.Network
        vm.setItem("moss")
        vm.test()
        runCurrent()

        assertEquals("moss", vm.state.value.itemDraft)
        assertEquals("moss", saved.get<String>("itemDraft"))
        assertEquals(GameError.Network, vm.state.value.error)

        play.failure = null
        vm.retry()
        runCurrent()
        assertNull(vm.state.value.error)
        assertEquals(1, vm.state.value.view?.attempt?.tests?.size)
    }

    @Test
    fun `ignores a second submit while busy`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.gate = CompletableDeferred()
        repeat(5) { vm.setAnswer(it, true) }
        vm.classify()
        vm.classify()
        runCurrent()
        assertTrue(vm.state.value.busy)
        play.gate!!.complete(Unit)
        runCurrent()

        assertEquals(1, play.classified.size)
        assertEquals(List(5) { true }, play.classified.single())
    }

    @Test
    fun `classify needs all five answers`() = runTest {
        val vm = viewModel()
        runCurrent()
        repeat(4) { vm.setAnswer(it, it % 2 == 0) }
        assertFalse(vm.state.value.canSubmit)
        vm.classify()
        runCurrent()
        assertTrue(play.classified.isEmpty())

        vm.setAnswer(4, false)
        assertTrue(vm.state.value.canSubmit)
    }

    @Test
    fun `a wrong classification ends the attempt for good`() = runTest {
        val vm = viewModel()
        runCurrent()
        repeat(5) { vm.setAnswer(it, true) }
        vm.classify()
        runCurrent()

        val attempt = vm.state.value.view!!.attempt
        assertEquals(Status.FAILED, attempt.status)
        assertEquals(0, attempt.score)
        assertFalse(vm.state.value.canSubmit)
        assertFalse(vm.state.value.canTest)

        vm.classify()
        vm.setItem("oak")
        vm.test()
        runCurrent()
        assertEquals(1, play.classified.size)
        assertEquals(emptyList<RuleTest>(), vm.state.value.view?.attempt?.tests)
    }

    @Test
    fun `a right classification solves it and scores`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.classifyStatus = Status.SOLVED
        repeat(5) { vm.setAnswer(it, false) }
        vm.classify()
        runCurrent()

        val attempt = vm.state.value.view!!.attempt
        assertEquals(Status.SOLVED, attempt.status)
        assertEquals(70, attempt.score)
        assertFalse(vm.state.value.canSubmit)
        vm.classify()
        runCurrent()
        assertEquals(1, play.classified.size)
    }

    @Test
    fun `hint stores the hint from the server`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.hint()
        runCurrent()

        assertEquals(listOf(Kind.SECRET_RULE), play.hints)
        assertTrue(vm.state.value.view!!.attempt.hintUsed)
        assertEquals(Hint.Text("It is about plants"), vm.state.value.view!!.attempt.hint)
    }

    @Test
    fun `give up ends the attempt`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.giveUp()
        runCurrent()

        assertEquals(listOf(Kind.SECRET_RULE), play.giveUps)
        assertEquals(Status.GAVE_UP, vm.state.value.view!!.attempt.status)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `a missing secret rule puzzle shows no puzzle`() = runTest {
        play.hasRule = false
        val vm = viewModel()
        runCurrent()

        assertEquals(GameError.NoPuzzle, vm.state.value.error)
        assertNull(vm.state.value.view)
    }

    @Test
    fun `finished error reloads the day instead of repeating`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.finishedOnTest = true
        vm.setItem("moss")
        vm.test()
        runCurrent()
        assertEquals(GameError.Finished, vm.state.value.error)

        vm.retry()
        runCurrent()
        assertEquals(2, play.dayCalls.size)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `text typed while a test is in flight is kept`() = runTest {
        val vm = viewModel()
        runCurrent()
        play.gate = CompletableDeferred()
        vm.setItem("moss")
        vm.test()
        runCurrent()
        vm.setItem("oak")
        play.gate!!.complete(Unit)
        runCurrent()

        assertEquals("oak", vm.state.value.itemDraft)
    }

    @Test
    fun `restores the draft from saved state`() = runTest {
        val saved = SavedStateHandle(mapOf("itemDraft" to "moss", "classifying" to true, "answers" to "YN-Y-"))
        val vm = viewModel(saved)

        assertEquals("moss", vm.state.value.itemDraft)
        assertTrue(vm.state.value.classifying)
        assertEquals(listOf(true, false, null, true, null), vm.state.value.answers)
        runCurrent()
        assertEquals(listOf(true, false, null, true, null), vm.state.value.answers)
        assertEquals("moss", vm.state.value.itemDraft)
    }

    @Test
    fun `answers are written to saved state`() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        runCurrent()
        vm.setAnswer(0, true)
        vm.setAnswer(1, false)

        assertEquals("YN---", saved.get<String>("answers"))
    }

    @Test
    fun `a wrong classification pulses and a right one bursts`() = runTest {
        val vm = viewModel()
        runCurrent()
        repeat(5) { vm.setAnswer(it, true) }
        vm.classify()
        runCurrent()
        assertEquals(1, vm.state.value.wrongPulse)
        assertEquals(0, vm.state.value.solvedPulse)

        val other = viewModel()
        runCurrent()
        play.classifyStatus = Status.SOLVED
        repeat(5) { other.setAnswer(it, true) }
        other.classify()
        runCurrent()
        assertEquals(0, other.state.value.wrongPulse)
        assertEquals(1, other.state.value.solvedPulse)
    }

    @Test
    fun `tests hints and give up do not pulse`() = runTest {
        val vm = viewModel()
        runCurrent()
        vm.setItem("oak")
        vm.test()
        runCurrent()
        vm.hint()
        runCurrent()
        vm.giveUp()
        runCurrent()
        assertEquals(0, vm.state.value.wrongPulse)
        assertEquals(0, vm.state.value.solvedPulse)
    }
}
