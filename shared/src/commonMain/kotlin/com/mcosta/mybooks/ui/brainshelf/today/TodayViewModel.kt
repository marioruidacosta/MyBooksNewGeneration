package com.mcosta.mybooks.ui.brainshelf.today

import com.mcosta.mybooks.social.SocialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.brainshelf.BrainshelfApi
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.brainshelf.PlayApi
import io.github.jan.supabase.exceptions.HttpRequestException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Posting the finished day to the community feed. */
enum class PostState { IDLE, POSTING, POSTED, SHARING_OFF, FAILED }

data class TodayUiState(
    val date: String? = null,
    val puzzles: List<PuzzleView> = emptyList(),
    val dayScore: Int = 0,
    val streak: Int? = null,
    val nextTrioAt: Instant? = null,
    val loading: Boolean = true,
    val error: GameError? = null,
    val post: PostState = PostState.IDLE,
)

class TodayViewModel(
    private val play: BrainshelfApi,
    private val clock: () -> Instant,
) : ViewModel() {
    private val _state = MutableStateFlow(TodayUiState())
    val state: StateFlow<TodayUiState> = _state.asStateFlow()

    private val lock = Mutex()
    private var staleRetries = 0
    private var streakJob: Job? = null

    init {
        viewModelScope.launch {
            while (true) {
                load()
                waitBeforeNextLoad()
            }
        }
    }

    /** Reload now (retry button, app back in front). Does nothing while a load is already running. */
    fun refresh() {
        if (lock.isLocked) return
        viewModelScope.launch { load() }
    }

    /**
     * Waits until 2 s after the next 00:00 UTC; a failed load or a day that is still yesterday is retried sooner.
     * The delay counts uptime, which stops while the phone sleeps, so it runs in short slices that re-read the
     * wall clock and ends as soon as that clock passes the target.
     */
    /** Posts (or replaces) today's finished result in the community feed. */
    fun post() {
        val date = _state.value.date ?: return
        if (_state.value.post == PostState.POSTING) return
        _state.update { it.copy(post = PostState.POSTING) }
        viewModelScope.launch {
            val result = try {
                play.publishDay(date)
                PostState.POSTED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if ((e as? SocialException)?.kind == SocialException.Kind.SHARING_OFF) PostState.SHARING_OFF else PostState.FAILED
            }
            _state.update { if (it.date == date) it.copy(post = result) else it }
        }
    }

    private suspend fun waitBeforeNextLoad() {
        val start = clock()
        val planned = plannedWaitMillis(start)
        val target = start + planned.milliseconds
        var slept = 0L
        while (slept < planned && clock() < target) {
            val wallLeft = (target - clock()).inWholeMilliseconds.coerceAtLeast(1)
            val step = minOf(SLICE_MILLIS, wallLeft, planned - slept)
            delay(step)
            slept += step
        }
    }

    private fun plannedWaitMillis(now: Instant): Long {
        val untilMidnight = (Days.nextTrioAt(now) + 2.seconds - now).inWholeMilliseconds.coerceAtLeast(1_000)
        val date = _state.value.date
        if (date == Days.todayUtc(now)) staleRetries = 0
        // The server may still serve yesterday if the phone clock runs ahead; ask again soon, a few times, then every minute.
        if (date != null && date != Days.todayUtc(now)) {
            return if (staleRetries++ < MAX_STALE_RETRIES) STALE_RETRY_MILLIS else RETRY_MILLIS
        }
        return if (_state.value.error != null) minOf(untilMidnight, RETRY_MILLIS) else untilMidnight
    }

    private suspend fun load() = lock.withLock {
        _state.update { it.copy(loading = true) }
        try {
            val day = play.today()
            _state.value = TodayUiState(
                date = day.date,
                puzzles = day.puzzles,
                dayScore = day.puzzles.sumOf { it.attempt.score },
                streak = _state.value.streak.takeIf { _state.value.date == day.date },
                post = _state.value.post.takeIf { _state.value.date == day.date } ?: PostState.IDLE,
                nextTrioAt = Days.nextTrioAt(clock()),
                loading = false,
            )
            loadStreak()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            streakJob?.cancel()
            // Yesterday's puzzles must not stay on screen after midnight; a blip on the same day keeps it.
            val sameDay = _state.value.date == Days.todayUtc(clock())
            _state.update {
                (if (sameDay) it else TodayUiState()).copy(loading = false, error = e.toGameError())
            }
        }
    }

    /** Fetched beside the load, so a slow stats call never delays the cards. */
    private fun loadStreak() {
        streakJob?.cancel()
        streakJob = viewModelScope.launch {
            val streak = try {
                play.myStats()?.currentStreak
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null // a failure just hides the streak
            }
            _state.update { it.copy(streak = streak) }
        }
    }

    private companion object {
        const val RETRY_MILLIS = 60_000L
        const val STALE_RETRY_MILLIS = 5_000L
        const val SLICE_MILLIS = 30_000L
        const val MAX_STALE_RETRIES = 12
    }
}

internal fun Throwable.toGameError(): GameError = when (this) {
    is GameError -> this
    is HttpRequestException, is kotlinx.io.IOException -> GameError.Network
    else -> GameError.Unknown(0, null)
}
