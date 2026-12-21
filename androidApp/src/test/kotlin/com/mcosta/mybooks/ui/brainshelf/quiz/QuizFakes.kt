package com.mcosta.mybooks.ui.brainshelf.quiz

import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.BooksQuizPublic
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PlayApi
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.QuizAnswered
import com.mcosta.mybooks.brainshelf.QuizCurrent
import com.mcosta.mybooks.brainshelf.QuizProgress
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.Verdict

/**
 * A server-side quiz like web/src/brainshelf/test-fakes.ts `fakeQuiz`: questions "Question N?" with choices
 * "Alpha N" to "Delta N" and facts "Fact N."; quizNext while a question is open records it as timed out.
 */
class QuizPlay(
    private val answers: List<Int> = listOf(0, 1, 2, 3, 0),
    answered: List<QuizAnswered> = emptyList(),
    var current: QuizCurrent? = null,
    private val secondsLeft: Int = 20,
) : PlayApi {
    val answeredList = answered.toMutableList()
    var nextCalls = 0
    val answerCalls = mutableListOf<Pair<Int, Int>>()

    fun question(i: Int) = QuizCurrent(i, "Question ${i + 1}?", listOf("Alpha", "Beta", "Gamma", "Delta").map { "$it ${i + 1}" }, secondsLeft, emptyList())

    private fun record(i: Int, choice: Int?, timedOut: Boolean) {
        val q = question(i)
        answeredList += QuizAnswered(q.prompt, q.choices, choice, answers[i], choice == answers[i], timedOut, hinted = (current?.removed?.size ?: 0) > 0, fact = "Fact ${i + 1}.")
    }

    fun attempt(): AttemptView {
        val done = answeredList.size == answers.size
        val score = answeredList.sumOf { if (!it.correct) 0 else if (it.hinted) 10 else 20 }
        val hinted = answeredList.any { it.hinted } || (current?.removed?.isNotEmpty() ?: false)
        return AttemptView(if (done) Status.SOLVED else Status.PLAYING, false, if (done) score else 0, hinted, quiz = QuizProgress(answeredList.toList(), current))
    }

    fun puzzle() = PuzzleView.BooksQuiz(2, BooksQuizPublic(answers.size, answers.map { "author" }), attempt())

    override suspend fun day(date: String) = DayView(date, listOf(puzzle()))
    override suspend fun quizNext(date: String): ActionResult {
        nextCalls++
        current?.let { record(it.index, null, timedOut = true); current = null }
        if (answeredList.size < answers.size) current = question(answeredList.size)
        return ActionResult(attempt(), current?.let { Verdict.QuizQuestion(it) })
    }
    override suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult {
        answerCalls += index to choice
        record(index, choice, timedOut = false)
        current = null
        val a = answeredList.last()
        return ActionResult(attempt(), Verdict.QuizResult(a.correct, false, a.answer, a.fact))
    }
    override suspend fun hint(date: String, kind: Kind): ActionResult {
        current?.let { c -> if (c.removed.isEmpty()) current = c.copy(removed = (0..3).filter { it != answers[c.index] }.take(2)) }
        return ActionResult(attempt(), null)
    }
    override suspend fun giveUp(date: String, kind: Kind): ActionResult = error("unused")
    override suspend fun today(): DayView = error("unused")
    override suspend fun ruleTest(date: String, item: String): ActionResult = error("unused")
    override suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult = error("unused")
    override suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult = error("unused")
    override suspend fun bridgeLink(date: String, from: String, to: String): ActionResult = error("unused")
    override suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult = error("unused")
    override suspend fun firstLineGuess(date: String, book: String): ActionResult = error("unused")
    override suspend fun shelfSubmit(date: String, order: List<String>): ActionResult = error("unused")
}

fun right(i: Int) = QuizAnswered("Question ${i + 1}?", listOf("A", "B", "C", "D"), 0, 0, correct = true, timedOut = false, hinted = false, fact = "Fact ${i + 1}.")
fun wrong(i: Int) = right(i).copy(choice = 1, correct = false)
