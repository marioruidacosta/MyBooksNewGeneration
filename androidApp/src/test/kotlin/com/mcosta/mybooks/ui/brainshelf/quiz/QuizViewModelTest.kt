package com.mcosta.mybooks.ui.brainshelf.quiz

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuizViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open(play: QuizPlay) = QuizViewModel(play, "2026-12-20", now = { testScheduler.currentTime }).also { runCurrent() }

    private fun midQuestion(seconds: Int) = QuizPlay(answered = listOf(right(0)), secondsLeft = 20).apply { current = question(1).copy(secondsLeft = seconds) }

    @Test
    fun theClockResumesFromTheServersSecondsLeft() = runTest(dispatcher) {
        val vm = open(midQuestion(14))
        assertEquals(14, vm.state.value.secondsLeft)
        advanceTimeBy(4_000)
        runCurrent()
        assertEquals(10, vm.state.value.secondsLeft)
        assertFalse(vm.state.value.timeUp)
    }

    @Test
    fun atZeroItIsTimeUpAndNextMovesOn() = runTest(dispatcher) {
        val play = midQuestion(14)
        val vm = open(play)
        advanceTimeBy(14_000)
        runCurrent()
        assertTrue(vm.state.value.timeUp)
        assertEquals(0, play.nextCalls)

        vm.next()
        runCurrent()
        assertEquals(1, play.nextCalls)
        assertFalse(vm.state.value.timeUp)
        assertEquals(20, vm.state.value.secondsLeft)
        assertEquals(2, vm.state.value.view?.attempt?.quiz?.current?.index)
        assertTrue(vm.state.value.view!!.attempt.quiz!!.answered.last().timedOut)
    }

    @Test
    fun answeringShowsTheResultAndFact() = runTest(dispatcher) {
        val play = QuizPlay(answers = listOf(2, 0, 0, 0, 0))
        val vm = open(play)
        vm.next()
        runCurrent()
        vm.answer(2)
        runCurrent()
        assertEquals(listOf(0 to 2), play.answerCalls)
        assertEquals(true, vm.state.value.last?.correct)
        assertEquals("Fact 1.", vm.state.value.last?.fact)
        assertEquals(0, vm.state.value.wrongPulse)
    }

    @Test
    fun fiftyFiftyRemovesTwoAndOnlyOnce() = runTest(dispatcher) {
        val vm = open(QuizPlay())
        vm.next()
        runCurrent()
        assertTrue(vm.state.value.canFiftyFifty)
        vm.fiftyFifty()
        runCurrent()
        assertEquals(2, vm.state.value.view?.attempt?.quiz?.current?.removed?.size)
        assertFalse(vm.state.value.canFiftyFifty)
    }

    @Test
    fun comboCountsRightAnswersInARow() = runTest(dispatcher) {
        val vm = open(QuizPlay(answered = listOf(right(0), wrong(1), right(2), right(3))))
        assertEquals(2, vm.state.value.combo)
    }

    @Test
    fun aFinishedQuizBumpsSolvedPulseOnlyWhenItEndsHere() = runTest(dispatcher) {
        val done = open(QuizPlay(answered = (0..4).map(::right)))
        assertEquals(0, done.state.value.solvedPulse)

        val play = QuizPlay(answered = (0..3).map(::right))
        val vm = open(play)
        vm.next()
        runCurrent()
        vm.answer(0)
        runCurrent()
        assertEquals(1, vm.state.value.solvedPulse)
    }

    @Test
    fun rotationReloadsFromTheServer() = runTest(dispatcher) {
        val play = midQuestion(14)
        open(play)
        advanceTimeBy(3_000)
        play.current = play.current!!.copy(secondsLeft = 11)
        val again = open(play)
        assertEquals("Question 2?", again.state.value.view?.attempt?.quiz?.current?.prompt)
        assertEquals(11, again.state.value.secondsLeft)
    }
}
