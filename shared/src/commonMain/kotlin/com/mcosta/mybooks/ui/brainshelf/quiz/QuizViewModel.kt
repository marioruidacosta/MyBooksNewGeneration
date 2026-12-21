package com.mcosta.mybooks.ui.brainshelf.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PlayApi
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.Verdict
import com.mcosta.mybooks.ui.brainshelf.today.toGameError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** Seconds a question stays open (QUIZ_SECONDS in brainshelf-play); the server adds its own grace. */
const val QUIZ_SECONDS = 20

private const val TICK_MILLIS = 250L

data class QuizUiState(
    val view: PuzzleView.BooksQuiz? = null,
    val secondsLeft: Int = 0,
    val timeUp: Boolean = false,
    /** The verdict of the answer just given; the result view itself reads the last answered question. */
    val last: Verdict.QuizResult? = null,
    val busy: Boolean = false,
    val error: GameError? = null,
    val solvedPulse: Int = 0,
    val wrongPulse: Int = 0,
) {
    /** Right answers in a row at the end of the answered list. */
    val combo: Int get() = view?.attempt?.quiz?.answered.orEmpty().takeLastWhile { it.correct }.size

    val canFiftyFifty: Boolean
        get() = view?.attempt?.quiz?.current?.removed?.isEmpty() == true && !busy && !timeUp
}

/**
 * Books Quiz play. The open question's clock starts from the server's `secondsLeft`, so a reload mid-question resumes
 * instead of restarting. At 0 it only shows "Time's up": the next server call (Next) records the timeout.
 */
class QuizViewModel(
    private val play: PlayApi,
    val date: String,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {
    private val _state = MutableStateFlow(QuizUiState())
    val state: StateFlow<QuizUiState> = _state.asStateFlow()

    private var retry: () -> Unit = ::load
    private var clockIndex: Int? = null
    private var ticker: Job? = null

    init {
        load()
    }

    fun load() {
        if (!begin()) return
        retry = ::load
        viewModelScope.launch {
            guarded {
                val quiz = play.day(date).puzzles.filterIsInstance<PuzzleView.BooksQuiz>().firstOrNull() ?: throw GameError.NoPuzzle
                show(quiz, _state.value.copy(busy = false, error = null))
            }
        }
    }

    /** Start, or the next question; after "Time's up" the server records the timeout and sends the next one. */
    fun next() = act(::next) { play.quizNext(date) }

    fun answer(choice: Int) {
        val s = _state.value
        val current = s.view?.attempt?.quiz?.current ?: return
        if (s.timeUp) return
        act({ answer(choice) }) { play.quizAnswer(date, current.index, choice) }
    }

    fun fiftyFifty() {
        if (!_state.value.canFiftyFifty) return
        act(::fiftyFifty) { play.hint(date, Kind.BOOKS_QUIZ) }
    }

    fun giveUp() = act(::giveUp) { play.giveUp(date, Kind.BOOKS_QUIZ) }

    /** The error banner's button: repeat whatever failed, or reload a finished attempt. */
    fun retry() {
        if (_state.value.error == GameError.Finished) load() else retry.invoke()
    }

    private fun act(again: () -> Unit, call: suspend () -> ActionResult) {
        if (!begin()) return
        retry = again
        viewModelScope.launch {
            guarded {
                val result = call()
                val s = _state.value
                val old = s.view ?: return@guarded
                val verdict = result.verdict as? Verdict.QuizResult
                val ended = old.attempt.status == Status.PLAYING && result.attempt.status != Status.PLAYING
                show(
                    old.copy(attempt = result.attempt),
                    s.copy(
                        busy = false, error = null,
                        // A new question clears the last verdict; an answer sets it.
                        last = verdict ?: s.last.takeIf { result.attempt.quiz?.current == null },
                        solvedPulse = s.solvedPulse + if (ended) 1 else 0,
                        wrongPulse = s.wrongPulse + if (verdict?.correct == false) 1 else 0,
                    ),
                )
            }
        }
    }

    /** Puts [view] into [s] and starts the clock when a question we have not timed yet is open. */
    private fun show(view: PuzzleView.BooksQuiz, s: QuizUiState) {
        val current = view.attempt.quiz?.current?.takeIf { view.attempt.status == Status.PLAYING }
        if (current == null) {
            ticker?.cancel()
            clockIndex = null
            _state.value = s.copy(view = view, secondsLeft = 0, timeUp = false)
            return
        }
        if (current.index == clockIndex) {
            _state.value = s.copy(view = view)
            return
        }
        clockIndex = current.index
        val deadline = now() + current.secondsLeft * 1000L
        _state.value = s.copy(view = view, secondsLeft = current.secondsLeft.coerceIn(0, QUIZ_SECONDS), timeUp = current.secondsLeft <= 0)
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                val left = ((deadline - now() + 999) / 1000).toInt().coerceIn(0, QUIZ_SECONDS)
                _state.update { it.copy(secondsLeft = left, timeUp = left == 0) }
                if (left == 0) break
                delay(TICK_MILLIS)
            }
        }
    }

    /** Marks the view model busy; false when a call is already in flight (double tap). */
    private fun begin(): Boolean {
        var started = false
        _state.update { s ->
            started = !s.busy
            if (started) s.copy(busy = true, error = null) else s
        }
        return started
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _state.update { it.copy(busy = false, error = e.toGameError()) }
        }
    }
}
