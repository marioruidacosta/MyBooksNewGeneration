package com.mcosta.mybooks.ui.brainshelf.firstline

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.game.BookSearch
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.BookChoice
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.Verdict
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.brainshelf.PlayApi
import com.mcosta.mybooks.ui.brainshelf.today.toGameError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Guesses in total; "4 of 6 left" is this minus the wrong guesses. Mirrors the server's MAX_FIRST_LINE_GUESSES
 * (supabase/functions/_shared/engine/first_line/judge.ts).
 */
const val FIRST_LINE_GUESSES = 6

data class FirstLineUiState(
    val puzzle: PuzzleView.FirstLine? = null,
    val query: String = "",
    /** Matching books not guessed yet; empty unless the puzzle is being played. */
    val results: List<BookChoice> = emptyList(),
    val busy: Boolean = false,
    val error: GameError? = null,
    /** Counts live wrong guesses; the screen shakes and buzzes when it changes. */
    val wrongPulse: Int = 0,
    /** Counts live PLAYING to SOLVED changes; an already solved puzzle never raises it. */
    val solvedPulse: Int = 0,
) {
    val playing: Boolean get() = puzzle?.attempt?.status == Status.PLAYING
    val wrongGuesses: List<String> get() = puzzle?.attempt?.guesses.orEmpty()
    val guessesLeft: Int get() = (FIRST_LINE_GUESSES - wrongGuesses.size).coerceAtLeast(0)
    val canGuess: Boolean get() = playing && !busy
}

/** Only the typed query is kept in [savedState]; the guesses and clues come back from the server. */
class FirstLineViewModel(
    private val play: PlayApi,
    val date: String,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(FirstLineUiState(query = savedState.get<String>(QUERY).orEmpty()))
    val state: StateFlow<FirstLineUiState> = _state.asStateFlow()

    private var retry: () -> Unit = ::load

    init {
        load()
    }

    fun load() {
        if (!begin()) return
        retry = ::load
        viewModelScope.launch {
            guarded {
                val puzzle = play.day(date).puzzles.filterIsInstance<PuzzleView.FirstLine>().firstOrNull()
                    ?: throw GameError.NoPuzzle
                _state.update { withResults(it.copy(puzzle = puzzle, busy = false, error = null)) }
            }
        }
    }

    fun query(text: String) {
        savedState[QUERY] = text
        _state.update { withResults(it.copy(query = text)) }
    }

    fun guess(book: BookChoice) {
        if (!_state.value.canGuess) return
        act({ guess(book) }) { play.firstLineGuess(date, book.id) }
    }

    fun hint() = act(::hint) { play.hint(date, Kind.FIRST_LINE) }

    fun giveUp() = act(::giveUp) { play.giveUp(date, Kind.FIRST_LINE) }

    /** The error banner's button: repeat whatever failed, or reload a finished attempt. */
    fun retry() {
        when (_state.value.error) {
            GameError.InvalidItem -> _state.update { it.copy(error = null) }
            // The attempt is over on the server; repeating the call would fail again, so show the real state.
            GameError.Finished -> load()
            else -> retry.invoke()
        }
    }

    private fun act(again: () -> Unit, call: suspend () -> ActionResult) {
        if (!begin()) return
        retry = again
        viewModelScope.launch { guarded { applyResult(call()) } }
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

    private fun applyResult(result: ActionResult) {
        val wrong = (result.verdict as? Verdict.Correct)?.correct == false
        // A finished or wrong-guess answer empties the box: the guess is spent, and the book leaves the list.
        val clear = wrong || result.attempt.status != Status.PLAYING
        if (clear) savedState[QUERY] = ""
        _state.update {
            val solved = it.puzzle?.attempt?.status == Status.PLAYING && result.attempt.status == Status.SOLVED
            withResults(
                it.copy(
                    puzzle = it.puzzle?.copy(attempt = result.attempt), busy = false, error = null,
                    query = if (clear) "" else it.query,
                    wrongPulse = it.wrongPulse + if (wrong) 1 else 0,
                    solvedPulse = it.solvedPulse + if (solved) 1 else 0,
                ),
            )
        }
    }

    private fun withResults(s: FirstLineUiState): FirstLineUiState {
        val puzzle = s.puzzle
        if (puzzle == null || !s.playing) return s.copy(results = emptyList())
        val guessed = s.wrongGuesses.toSet()
        val open = puzzle.public.choices.filter { it.id !in guessed }
        return s.copy(results = BookSearch.filter(open, s.query))
    }

    private companion object {
        const val QUERY = "query"
    }
}
