package com.mcosta.mybooks.ui.brainshelf.rule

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

/** The server refuses a 51st test with a plain bad request. */
const val MAX_TESTS = 50

data class RuleUiState(
    val view: PuzzleView.SecretRule? = null,
    val itemDraft: String = "",
    val classifying: Boolean = false,
    val answers: List<Boolean?> = emptyList(),
    val busy: Boolean = false,
    val error: GameError? = null,
    /** Counts live wrong answers; the screen shakes and buzzes when it changes (a repeat still counts). */
    val wrongPulse: Int = 0,
    /** Counts live PLAYING to SOLVED changes; an already solved puzzle never raises it. */
    val solvedPulse: Int = 0,
) {
    private val playing: Boolean get() = view?.attempt?.status == Status.PLAYING
    val canSubmit: Boolean get() = playing && !busy && answers.isNotEmpty() && answers.all { it != null }
    val testsUsed: Int get() = view?.attempt?.tests?.size ?: 0
    val testsLeft: Boolean get() = testsUsed < MAX_TESTS
    val canTest: Boolean get() = playing && !busy && itemDraft.isNotBlank() && testsLeft
}

/** Only the unsent draft is kept in [savedState]; everything else comes back from the server. */
class RuleViewModel(
    private val play: PlayApi,
    val date: String,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(
        RuleUiState(
            itemDraft = savedState.get<String>(DRAFT).orEmpty(),
            classifying = savedState.get<Boolean>(CLASSIFYING) ?: false,
            answers = decode(savedState.get<String>(ANSWERS).orEmpty()),
        ),
    )
    val state: StateFlow<RuleUiState> = _state.asStateFlow()

    private var retry: () -> Unit = ::load

    init {
        load()
    }

    fun load() {
        if (!begin()) return
        retry = ::load
        viewModelScope.launch {
            try {
                val view = play.day(date).puzzles.filterIsInstance<PuzzleView.SecretRule>().firstOrNull()
                    ?: throw GameError.NoPuzzle
                _state.update { it.copy(view = view, busy = false, error = null, answers = it.answers.fitTo(view)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    fun setItem(text: String) {
        savedState[DRAFT] = text
        _state.update { it.copy(itemDraft = text, error = it.error.takeUnless { e -> e == GameError.InvalidItem }) }
    }

    fun setClassifying(on: Boolean) {
        savedState[CLASSIFYING] = on
        _state.update { it.copy(classifying = on) }
    }

    fun setAnswer(index: Int, fits: Boolean) {
        _state.update { s ->
            if (index !in s.answers.indices) return@update s
            s.copy(answers = s.answers.toMutableList().also { it[index] = fits }).also { savedState[ANSWERS] = encode(it.answers) }
        }
    }

    fun test() {
        val item = _state.value.itemDraft.trim()
        if (!_state.value.canTest || !begin()) return
        retry = ::test
        viewModelScope.launch {
            guarded {
                val result = play.ruleTest(date, item)
                applyResult(result)
                // The draft is only dropped once the server took the item, and only if it was not edited meanwhile.
                if (_state.value.itemDraft.trim() == item) {
                    savedState[DRAFT] = ""
                    _state.update { it.copy(itemDraft = "") }
                }
            }
        }
    }

    fun classify() {
        val answers = _state.value.answers
        if (!_state.value.canSubmit || !begin()) return
        retry = ::classify
        viewModelScope.launch {
            guarded {
                val result = play.ruleClassify(date, answers.map { it == true })
                applyResult(result)
            }
        }
    }

    fun hint() = act(::hint) { play.hint(date, Kind.SECRET_RULE) }

    fun giveUp() = act(::giveUp) { play.giveUp(date, Kind.SECRET_RULE) }

    /** The error banner's button: repeat whatever failed, dismiss a rejected item, or reload a finished attempt. */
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
                view = s.view?.copy(attempt = result.attempt), busy = false, error = null,
                wrongPulse = s.wrongPulse + if (wrong) 1 else 0,
                solvedPulse = s.solvedPulse + if (s.justSolvedBy(result)) 1 else 0,
            )
        }
    }

    private fun fail(e: Throwable) {
        _state.update { it.copy(busy = false, error = e.toGameError()) }
    }

    private fun RuleUiState.justSolvedBy(result: ActionResult) =
        view?.attempt?.status == Status.PLAYING && result.attempt.status == Status.SOLVED

    private fun List<Boolean?>.fitTo(view: PuzzleView.SecretRule): List<Boolean?> {
        val size = view.public.checkItems.size
        return List(size) { getOrNull(it) }
    }

    private companion object {
        const val DRAFT = "itemDraft"
        const val CLASSIFYING = "classifying"
        const val ANSWERS = "answers"

        /** One character per check item: Y fits, N does not fit, - not answered yet. */
        fun encode(answers: List<Boolean?>) = answers.joinToString("") { if (it == null) "-" else if (it) "Y" else "N" }

        fun decode(text: String): List<Boolean?> = text.map { if (it == 'Y') true else if (it == 'N') false else null }
    }
}
