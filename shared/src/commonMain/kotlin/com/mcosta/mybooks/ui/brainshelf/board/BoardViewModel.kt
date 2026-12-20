package com.mcosta.mybooks.ui.brainshelf.board

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.BoardRow
import com.mcosta.mybooks.brainshelf.BrainshelfApi
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.ui.brainshelf.today.toGameError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

enum class BoardTab { TODAY, ALL_TIME }

data class BoardUiState(
    val tab: BoardTab = BoardTab.TODAY,
    val rows: List<BoardRow> = emptyList(),
    val loading: Boolean = true,
    val error: GameError? = null,
)

/** Today's or the all-time board of Libravio players with a community profile; today's reloads after 00:00 UTC. */
class BoardViewModel(private val api: BrainshelfApi, private val clock: () -> Instant) : ViewModel() {
    private val _state = MutableStateFlow(BoardUiState())
    val state: StateFlow<BoardUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            while (true) {
                waitForNextDay()
                if (_state.value.tab == BoardTab.TODAY) load()
            }
        }
        load()
    }

    /** Waits in short slices that re-read the wall clock, because the delay stops counting while the phone sleeps. */
    private suspend fun waitForNextDay() {
        val target = Days.nextTrioAt(clock()) + 2.seconds
        while (clock() < target) {
            delay(minOf(SLICE_MILLIS, (target - clock()).inWholeMilliseconds.coerceAtLeast(1)))
        }
    }

    fun selectTab(tab: BoardTab) {
        if (tab == _state.value.tab) return
        _state.update { it.copy(tab = tab, rows = emptyList(), error = null) }
        load()
    }

    fun refresh() = load()

    private fun load() {
        loadJob?.cancel()
        val tab = _state.value.tab
        _state.update { it.copy(loading = true) }
        loadJob = viewModelScope.launch {
            try {
                val rows = when (tab) {
                    BoardTab.TODAY -> api.boardToday()
                    BoardTab.ALL_TIME -> api.boardAllTime()
                }
                _state.update { it.copy(rows = rows, loading = false, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(loading = false, error = e.toGameError()) }
            }
        }
    }

    private companion object {
        const val SLICE_MILLIS = 30_000L
    }
}
