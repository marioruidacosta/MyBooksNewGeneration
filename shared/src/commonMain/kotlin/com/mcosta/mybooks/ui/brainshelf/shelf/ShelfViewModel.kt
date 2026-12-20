package com.mcosta.mybooks.ui.brainshelf.shelf

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.game.ShelfDraft
import com.mcosta.mybooks.brainshelf.ActionResult
import com.mcosta.mybooks.brainshelf.Hint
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
import kotlin.math.abs

/**
 * Tries in total; "3 of 4 left" is this minus the tries already made. Mirrors the server's MAX_SHELF_TRIES
 * (supabase/functions/_shared/engine/shelf_order/judge.ts).
 */
const val MAX_SHELF_TRIES = 4

/** The nearest unlocked slot above [index], or null when there is none; "Move up" goes there. */
fun ShelfDraft.moveUpTarget(index: Int): Int? = (index - 1 downTo 0).firstOrNull { it !in locked }

/** The nearest unlocked slot below [index], or null when there is none; "Move down" goes there. */
fun ShelfDraft.moveDownTarget(index: Int): Int? = (index + 1 until order.size).firstOrNull { it !in locked }

/**
 * Where a book dragged from [from] by [offset] pixels lands. It passes a neighbour once it is past that card's
 * middle, using each card's own height from [heights] plus [gap]. A locked target steps back toward [from], so the
 * result is [from] (no move) when every slot on the way is locked.
 */
fun ShelfDraft.dropTarget(from: Int, offset: Float, heights: List<Float>, gap: Float): Int {
    val dir = if (offset >= 0f) 1 else -1
    var target = from
    var passed = 0f
    var next = from + dir
    while (next in order.indices) {
        val span = heights.getOrElse(next) { 0f } + gap
        if (abs(offset) < passed + span / 2) break
        passed += span
        target = next
        next += dir
    }
    while (target != from && target in locked) target -= dir
    return target
}

data class ShelfUiState(
    val puzzle: PuzzleView.ShelfOrder? = null,
    /** The arrangement on screen: top is the oldest book. */
    val draft: ShelfDraft = ShelfDraft(emptyList()),
    /** Which positions of the last tried order were right; cleared as soon as the player moves a book. */
    val lastPositions: List<Boolean>? = null,
    val busy: Boolean = false,
    val error: GameError? = null,
    /** Counts live wrong tries; the screen shakes and buzzes when it changes. */
    val wrongPulse: Int = 0,
    /** Counts live PLAYING to SOLVED changes; an already solved puzzle never raises it. */
    val solvedPulse: Int = 0,
) {
    val playing: Boolean get() = puzzle?.attempt?.status == Status.PLAYING
    val triesLeft: Int get() = (MAX_SHELF_TRIES - puzzle?.attempt?.tries.orEmpty().size).coerceAtLeast(0)
    val canMove: Boolean get() = playing && !busy

    /** Off while the draft is the order just tried: sending it again would cost nothing and teach nothing. */
    val canSubmit: Boolean get() = playing && !busy && draft.order != puzzle?.attempt?.tries?.lastOrNull()?.order
}

/** Only the draft order is kept in [savedState]; the tries, hint and book details come back from the server. */
class ShelfViewModel(
    private val play: PlayApi,
    val date: String,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(ShelfUiState())
    val state: StateFlow<ShelfUiState> = _state.asStateFlow()

    private var retry: () -> Unit = ::load

    init {
        load()
    }

    fun load() {
        if (!begin()) return
        retry = ::load
        viewModelScope.launch {
            guarded {
                val puzzle = play.day(date).puzzles.filterIsInstance<PuzzleView.ShelfOrder>().firstOrNull()
                    ?: throw GameError.NoPuzzle
                _state.update { s ->
                    val ids = puzzle.public.books.map { it.id }
                    val tried = puzzle.attempt.tries?.lastOrNull()
                    val kept = savedState.get<ArrayList<String>>(ORDER)?.takeIf { isPermutation(it, ids) }
                        ?: s.draft.order.takeIf { isPermutation(it, ids) }
                    val order = kept ?: tried?.order?.takeIf { isPermutation(it, ids) } ?: ids
                    // Marks describe the last tried order, so they only show while the draft still is that order.
                    val marks = tried?.positions?.takeIf { order == tried.order }
                    withLock(s.copy(puzzle = puzzle, busy = false, error = null), ShelfDraft(order), marks)
                }
            }
        }
    }

    /** Moves the book at [from] to [to]; ignored once finished, during a call, and for locked slots. */
    fun move(from: Int, to: Int) {
        val s = _state.value
        if (!s.canMove) return
        val next = s.draft.move(from, to)
        if (next == s.draft) return
        savedState[ORDER] = ArrayList(next.order)
        _state.update { it.copy(draft = next, lastPositions = null) }
    }

    fun submit() {
        val s = _state.value
        if (!s.canSubmit) return
        act(::submit) { play.shelfSubmit(date, _state.value.draft.order) }
    }

    fun hint() = act(::hint) { play.hint(date, Kind.SHELF_ORDER) }

    fun giveUp() = act(::giveUp) { play.giveUp(date, Kind.SHELF_ORDER) }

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
        val shelf = result.verdict as? Verdict.Shelf
        _state.update { s ->
            val solved = s.puzzle?.attempt?.status == Status.PLAYING && result.attempt.status == Status.SOLVED
            val marks = shelf?.positions ?: s.lastPositions
            withLock(
                s.copy(
                    puzzle = s.puzzle?.copy(attempt = result.attempt), busy = false, error = null,
                    wrongPulse = s.wrongPulse + if (shelf?.correct == false) 1 else 0,
                    solvedPulse = s.solvedPulse + if (solved) 1 else 0,
                ),
                s.draft, marks,
            )
        }
    }

    /**
     * Puts [draft] into [s], first applying the attempt's hint lock: the locked book goes to its place by swapping
     * with whoever sits there. If that moves a book the marks no longer describe the draft, so they are dropped.
     * A finished puzzle keeps no lock, so no lock icon shows.
     */
    private fun withLock(s: ShelfUiState, draft: ShelfDraft, marks: List<Boolean>?): ShelfUiState {
        val lock = (s.puzzle?.attempt?.hint as? Hint.Lock)?.takeIf { s.playing }
        var next = if (s.playing) draft else ShelfDraft(draft.order)
        if (lock != null && lock.position in draft.order.indices && lock.book in draft.order) {
            val order = draft.order.toMutableList()
            val at = order.indexOf(lock.book)
            if (at != lock.position) {
                order[at] = order[lock.position]
                order[lock.position] = lock.book
            }
            next = ShelfDraft(order, mapOf(lock.position to lock.book))
        }
        if (next.order != draft.order || next.locked != draft.locked) savedState[ORDER] = ArrayList(next.order)
        return s.copy(draft = next, lastPositions = marks.takeIf { next.order == draft.order })
    }

    private fun isPermutation(order: List<String>, ids: List<String>) = order.size == ids.size && order.toSet() == ids.toSet()

    private companion object {
        const val ORDER = "order"
    }
}
