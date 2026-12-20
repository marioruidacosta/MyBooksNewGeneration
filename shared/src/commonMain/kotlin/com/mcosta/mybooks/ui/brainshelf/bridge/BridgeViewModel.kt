package com.mcosta.mybooks.ui.brainshelf.bridge

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.game.BridgeDraft
import com.mcosta.mybooks.brainshelf.game.WordIndex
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

/** What the last link or chain check said; the screen turns it into text. A rejection is free. */
sealed interface BridgeMessage {
    data class NoLink(val from: String, val to: String) : BridgeMessage
    data object UnknownWord : BridgeMessage
    /** The server answered something this app does not know, so nothing is assumed about the link. */
    data object CheckFailed : BridgeMessage
    data class AlreadyUsed(val word: String) : BridgeMessage
    data class ChainRejected(val reason: String?, val at: Int?) : BridgeMessage
}

data class BridgeUiState(
    val view: PuzzleView.Bridge? = null,
    /** Null until the puzzle has loaded (start and target come from it). */
    val draft: BridgeDraft? = null,
    val input: String = "",
    val suggestions: List<String> = emptyList(),
    val busy: Boolean = false,
    val message: BridgeMessage? = null,
    val error: GameError? = null,
    /** Counts live wrong answers; the screen shakes and buzzes when it changes (a repeat still counts). */
    val wrongPulse: Int = 0,
    /** Counts live PLAYING to SOLVED changes; an already solved puzzle never raises it. */
    val solvedPulse: Int = 0,
) {
    private val playing: Boolean get() = view?.attempt?.status == Status.PLAYING
    val canAdd: Boolean get() = playing && !busy && draft?.canAdd == true && input.isNotBlank()
    val canUndo: Boolean get() = playing && !busy && (draft?.links ?: 0) > 0
    val canEdit: Boolean get() = playing && !busy
    /** The chain is full but has not reached the target. */
    val needsUndo: Boolean get() = playing && draft?.let { !it.canAdd && !it.isComplete } == true
}

/**
 * Only the unsent chain and the typed word are kept in [savedState]; the rest comes back from the server.
 * [loadWords] runs off the main thread (the container reads the asset files there); until it returns there
 * are no suggestions, but links can still be added and the server judges them.
 */
class BridgeViewModel(
    private val play: PlayApi,
    private val loadWords: suspend () -> WordIndex,
    val date: String,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(BridgeUiState(input = savedState.get<String>(INPUT).orEmpty()))
    val state: StateFlow<BridgeUiState> = _state.asStateFlow()

    private var index: WordIndex? = null
    private var retry: () -> Unit = ::load

    init {
        load()
        viewModelScope.launch {
            index = try {
                loadWords()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
            _state.update { it.copy(suggestions = suggestionsFor(it.input)) }
        }
    }

    fun load() {
        if (!begin()) return
        retry = ::load
        viewModelScope.launch {
            try {
                val view = play.day(date).puzzles.filterIsInstance<PuzzleView.Bridge>().firstOrNull()
                    ?: throw GameError.NoPuzzle
                _state.update { s ->
                    val draft = s.draft?.takeIf { it.start == view.public.start && it.target == view.public.target }
                        ?: restore(view.public.start, view.public.target)
                    s.copy(view = view, draft = draft, busy = false, error = null, suggestions = suggestionsFor(s.input))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    fun setInput(text: String) = editIfAllowed { it.copy(input = text, suggestions = suggestionsFor(text), message = null) }
        .also { saveInput() }

    fun pickSuggestion(word: String) = setInput(normalise(word))

    fun undo() {
        editIfAllowed { s ->
            val draft = s.draft ?: return@editIfAllowed s
            if (!s.canUndo) return@editIfAllowed s
            s.copy(draft = draft.undo(), message = null, error = null)
        }
        _state.value.draft?.let { savedState[WORDS] = it.words.joinToString(SEPARATOR) }
    }

    /** Checks the typed word against the last word; a valid link is appended, and reaching the target sends the chain. */
    fun add() {
        val s = _state.value
        val draft = s.draft
        val word = normalise(s.input)
        if (draft == null || !s.canAdd || word.isEmpty()) return
        if (word in draft.words) {
            _state.update { it.copy(message = BridgeMessage.AlreadyUsed(word)) }
            return
        }
        if (!begin()) return
        retry = ::add
        viewModelScope.launch {
            guarded {
                val result = play.bridgeLink(date, draft.last, word)
                // Link checks are free and the draft cannot change while busy, so the answer applies to this draft.
                when ((result.verdict as? Verdict.Link)?.result) {
                    "valid" -> {
                        val next = draft.add(word)
                        savedState[WORDS] = next.words.joinToString(SEPARATOR)
                        savedState[INPUT] = ""
                        _state.update {
                            it.copy(
                                view = it.view?.copy(attempt = result.attempt), draft = next,
                                input = "", suggestions = emptyList(), message = null,
                            )
                        }
                        if (next.isComplete) {
                            retry = ::submit
                            applyResult(play.bridgeSubmit(date, next.words))
                        } else {
                            _state.update { it.copy(busy = false) }
                        }
                    }
                    "invalid" -> reject(result, BridgeMessage.NoLink(draft.last, word))
                    "unknown_word" -> reject(result, BridgeMessage.UnknownWord)
                    else -> reject(result, BridgeMessage.CheckFailed)
                }
            }
        }
    }

    private fun submit() {
        val draft = _state.value.draft
        if (draft == null || !draft.isComplete || !begin()) return
        retry = ::submit
        viewModelScope.launch { guarded { applyResult(play.bridgeSubmit(date, draft.words)) } }
    }

    fun hint() = act(::hint) { play.hint(date, Kind.BRIDGE) }

    fun giveUp() = act(::giveUp) { play.giveUp(date, Kind.BRIDGE) }

    /** The error banner's button: repeat whatever failed, dismiss a rejected word, or reload a finished attempt. */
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

    private fun reject(result: ActionResult, message: BridgeMessage) {
        // A link the server could not judge (CheckFailed) is not a wrong answer, so it does not shake.
        val wrong = message != BridgeMessage.CheckFailed
        _state.update {
            it.copy(
                view = it.view?.copy(attempt = result.attempt), busy = false, message = message,
                wrongPulse = it.wrongPulse + if (wrong) 1 else 0,
            )
        }
    }

    private fun applyResult(result: ActionResult) {
        val chain = result.verdict as? Verdict.Chain
        val message = if (chain != null && !chain.ok) BridgeMessage.ChainRejected(chain.reason, chain.at) else null
        _state.update {
            val solved = it.view?.attempt?.status == Status.PLAYING && result.attempt.status == Status.SOLVED
            it.copy(
                view = it.view?.copy(attempt = result.attempt), busy = false, error = null, message = message,
                wrongPulse = it.wrongPulse + if (message != null) 1 else 0,
                solvedPulse = it.solvedPulse + if (solved) 1 else 0,
            )
        }
    }

    private fun fail(e: Throwable) {
        _state.update { it.copy(busy = false, error = e.toGameError()) }
    }

    /** Applies [change] only when the player may edit (playing and no call in flight). */
    private inline fun editIfAllowed(crossinline change: (BridgeUiState) -> BridgeUiState) {
        _state.update { if (it.canEdit) change(it) else it }
    }

    private fun saveInput() {
        savedState[INPUT] = _state.value.input
    }

    private fun suggestionsFor(text: String): List<String> = index?.suggest(text).orEmpty().filter { it !in _state.value.draft?.words.orEmpty() }

    /** The saved chain, if it belongs to this puzzle and still fits the draft rules; otherwise just the start. */
    private fun restore(start: String, target: String): BridgeDraft {
        val saved = savedState.get<String>(WORDS).orEmpty().split(SEPARATOR).filter { it.isNotEmpty() }
        val fresh = BridgeDraft(start, target)
        if (saved.firstOrNull() != start) return fresh
        return runCatching { saved.drop(1).fold(fresh) { d, w -> d.add(w) } }.getOrDefault(fresh)
    }

    private companion object {
        const val WORDS = "words"
        const val INPUT = "input"
        const val SEPARATOR = "\n"

        fun normalise(word: String) = word.trim().lowercase()
    }
}
