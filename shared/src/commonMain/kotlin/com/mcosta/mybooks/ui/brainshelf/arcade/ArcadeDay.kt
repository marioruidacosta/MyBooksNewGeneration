package com.mcosta.mybooks.ui.brainshelf.arcade

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PlayApi
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.ui.brainshelf.common.kind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the finish screen shows of the whole day: its score, its most, the bar's label and the next game. */
data class FinishInfo(val dayScore: Int, val dayMax: Int, val label: String, val next: Kind?)

/** The day a game belongs to, kept up to date as games end, for the finish screen's bar and Next button. */
class ArcadeDayViewModel(private val play: PlayApi, val date: String) : ViewModel() {
    private val _day = MutableStateFlow<DayView?>(null)
    val day: StateFlow<DayView?> = _day.asStateFlow()

    init {
        viewModelScope.launch {
            // No day, no bar: the game still shows its own result.
            _day.value = try { play.day(date) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }

    /** Puts [attempt] in place of [kind]'s, as the game's screen just got it from the server. */
    fun apply(kind: Kind, attempt: AttemptView) {
        _day.update { d -> d?.copy(puzzles = d.puzzles.map { if (it.kind == kind) it.withAttempt(attempt) else it }) }
    }

    fun finishInfo(practice: Boolean): FinishInfo? = _day.value?.let { d ->
        FinishInfo(d.puzzles.sumOf { it.attempt.score }, dayMax(d), if (practice) "Practice" else "Today", nextToPlay(d))
    }
}

fun PuzzleView.withAttempt(a: AttemptView): PuzzleView = when (this) {
    is PuzzleView.SecretRule -> copy(attempt = a)
    is PuzzleView.Glyph -> copy(attempt = a)
    is PuzzleView.Bridge -> copy(attempt = a)
    is PuzzleView.FirstLine -> copy(attempt = a)
    is PuzzleView.ShelfOrder -> copy(attempt = a)
    is PuzzleView.BooksQuiz -> copy(attempt = a)
}

/** The day and the ways out of a finished game; null in tests and previews (no Next, Back to board does nothing). */
data class ArcadeNav(val day: ArcadeDayViewModel, val onNext: (Kind) -> Unit, val onBoard: () -> Unit)

val LocalArcadeDay = staticCompositionLocalOf<ArcadeNav?> { null }
