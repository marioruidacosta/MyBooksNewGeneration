package com.mcosta.mybooks.ui.brainshelf.arcade

import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BooksQuizPublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.today.FakePlay
import com.mcosta.mybooks.ui.brainshelf.today.attempt
import com.mcosta.mybooks.ui.brainshelf.today.five
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ArcadeDayViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun applyingAFinishedAttemptMovesNextAndScore() = runTest(dispatcher) {
        val p = five()
        val rule = (p[0] as PuzzleView.SecretRule).copy(attempt = attempt(Status.SOLVED, 80))
        val quiz = PuzzleView.BooksQuiz(4, BooksQuizPublic(5, emptyList()), attempt())
        val play = FakePlay(pastDay = { DayView(it, listOf(rule) + p.drop(1) + quiz) })
        val vm = ArcadeDayViewModel(play, "2026-12-20")
        advanceUntilIdle()
        assertEquals(FinishInfo(80, 600, "Today", Kind.GLYPH), vm.finishInfo(practice = false))

        vm.apply(Kind.GLYPH, AttemptView(Status.SOLVED, practice = false, score = 60, hintUsed = false))

        assertEquals(FinishInfo(140, 600, "Today", Kind.BRIDGE), vm.finishInfo(practice = false))
        assertEquals("Practice", vm.finishInfo(practice = true)?.label)
    }
}
