package com.mcosta.mybooks.ui.brainshelf.glyph

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.ActionResult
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

/** The server ends the attempt on the 5th wrong answer (supabase/functions/play/handler.ts). */
const val MAX_WRONG_TRIES = 5

data class GlyphUiState(
    val view: PuzzleView.Glyph? = null,
    val answer: List<String> = emptyList(),
    val busy: Boolean = false,
    val error: GameError? = null,
    /** The last check was wrong; cleared as soon as the answer changes. */
    val lastWrong: Boolean = false,
    /** Counts live wrong answers; the screen shakes and buzzes when it changes (a repeat still counts). */
    val wrongPulse: Int = 0,
    /** Counts live PLAYING to SOLVED changes; an already solved puzzle never raises it. */
    val solvedPulse: Int = 0,
) {
    private val playing: Boolean get() = view?.attempt?.status == Status.PLAYING
    val canCheck: Boolean get() = playing && !busy && answer.isNotEmpty()
    val canEdit: Boolean get() = playing && !busy
    val triesLeft: Int get() = (MAX_WRONG_TRIES - (view?.attempt?.wrongTries ?: 0)).coerceAtLeast(0)
}

/** Only the unsent answer is kept in [savedState]; everything else comes back from the server. */
class GlyphViewModel(
    private val play: PlayApi,
    val date: String,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(GlyphUiState(answer = decode(savedState.get<String>(ANSWER).orEmpty())))
    val state: StateFlow<GlyphUiState> = _state.asStateFlow()

    private var retry: () -> Unit = ::load

    init {
        load()
    }

    fun load() {
        if (!begin()) return
        retry = ::load
        viewModelScope.launch {
            try {
                val view = play.day(date).puzzles.filterIsInstance<PuzzleView.Glyph>().firstOrNull()
                    ?: throw GameError.NoPuzzle
                _state.update { it.copy(view = view, busy = false, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    /** Tiles can be used more than once. */
    fun addTile(tile: String) = edit { it + tile }

    fun removeAt(index: Int) = edit { if (index in it.indices) it.toMutableList().also { l -> l.removeAt(index) } else it }

    private fun edit(change: (List<String>) -> List<String>) {
        _state.update { s ->
            if (!s.canEdit) return@update s
            val next = change(s.answer)
            if (next == s.answer) return@update s
            savedState[ANSWER] = encode(next)
            s.copy(answer = next, lastWrong = false, error = s.error.takeUnless { it == GameError.InvalidItem })
        }
    }

    fun check() {
        val tokens = _state.value.answer
        if (!_state.value.canCheck || !begin()) return
        retry = ::check
        viewModelScope.launch { guarded { applyResult(play.glyphSubmit(date, tokens)) } }
    }

    fun hint() = act(::hint) { play.hint(date, Kind.GLYPH) }

    fun giveUp() = act(::giveUp) { play.giveUp(date, Kind.GLYPH) }

    /** The error banner's button: repeat whatever failed, dismiss a rejected token, or reload a finished attempt. */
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
            fail(e)
        }
    }

    private fun applyResult(result: ActionResult) {
        val wrong = (result.verdict as? Verdict.Correct)?.correct == false
        _state.update { s ->
            s.copy(
                view = s.view?.copy(attempt = result.attempt),
                busy = false,
                error = null,
                lastWrong = if (result.verdict is Verdict.Correct) wrong else s.lastWrong,
                wrongPulse = s.wrongPulse + if (wrong) 1 else 0,
                solvedPulse = s.solvedPulse +
                    if (s.view?.attempt?.status == Status.PLAYING && result.attempt.status == Status.SOLVED) 1 else 0,
            )
        }
    }

    private fun fail(e: Throwable) {
        _state.update { it.copy(busy = false, error = e.toGameError()) }
    }

    private companion object {
        const val ANSWER = "answer"
        const val SEPARATOR = "\n"

        fun encode(tokens: List<String>) = tokens.joinToString(SEPARATOR)

        fun decode(text: String): List<String> = if (text.isEmpty()) emptyList() else text.split(SEPARATOR)
    }
}
