package com.mcosta.mybooks.ui.brainshelf.quiz

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h2000dp")
class QuizScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(play: QuizPlay) {
        val vm = QuizViewModel(play, "2026-12-20", now = { 0L })
        compose.setContent { QuizScreen(vm) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Books Quiz")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun startShowsTheFirstQuestion() {
        show(QuizPlay())
        compose.onNodeWithText("5 questions about books, 20 seconds each. The clock starts when you tap Start.").assertExists()
        compose.onNodeWithText("Start").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Question 1?")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Alpha 1").assertExists()
    }

    @Test
    fun answersHaveLettersAndRemovedOnesAreDisabled() {
        val play = QuizPlay(answers = listOf(3, 0, 0, 0, 0))
        play.current = play.question(0).copy(removed = listOf(0, 1))
        show(play)
        compose.onNodeWithText("Delta 1").assertExists()
        compose.onNodeWithText("Alpha 1").assertIsNotEnabled()
        compose.onNodeWithText("Beta 1").assertIsNotEnabled()
        compose.onNodeWithText("D", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Delta 1").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Right!")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Fact 1.").assertExists()
        compose.onNodeWithText("Next").assertExists()
    }

    @Test
    fun talkBackHearsTenAndFiveSeconds() {
        val play = QuizPlay().apply { current = question(0) }
        val base = QuizUiState(view = play.puzzle())
        var state by mutableStateOf(base.copy(secondsLeft = 12))
        compose.setContent { QuizContent(state, onNext = {}, onAnswer = {}, onFiftyFifty = {}, onGiveUp = {}, onRetry = {}) }
        compose.onNodeWithTag("quiz-time-status", useUnmergedTree = true).assertTextEquals("")
        state = base.copy(secondsLeft = 10)
        compose.onNodeWithTag("quiz-time-status", useUnmergedTree = true).assertTextEquals("10 seconds left")
        state = base.copy(secondsLeft = 5)
        compose.onNodeWithTag("quiz-time-status", useUnmergedTree = true).assertTextEquals("5 seconds left")
    }

    @Test
    fun finishedWithoutExplanationListsYourAnswers() {
        show(QuizPlay(answered = listOf(right(0), wrong(1), right(2), right(3), right(4))))
        compose.onNodeWithText("Your answers").performScrollTo().assertExists()
        compose.onNodeWithText("Question 2?").assertExists()
        compose.onAllNodes(hasText("Answer: A")).assertCountEquals(5)
        compose.onNodeWithText("Fact 2.").assertExists()
        compose.onNodeWithText("+80").assertExists()
    }
}
