package com.mcosta.mybooks.ui.activity

import kotlin.uuid.Uuid
import kotlin.uuid.ExperimentalUuidApi
import kotlinx.coroutines.flow.flowOf
import com.mcosta.mybooks.domain.datedProblem
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.challenges.DatedChallenges
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.MAX_GOAL
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.domain.readBetween
import com.mcosta.mybooks.domain.readIn
import com.mcosta.mybooks.domain.readWithoutDate
import com.mcosta.mybooks.domain.YearStats
import com.mcosta.mybooks.domain.readingStats
import com.mcosta.mybooks.domain.statsYears
import com.mcosta.mybooks.ui.today as currentDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** A year's challenge and where it stands. */
data class YearChallenge(val progress: ChallengeProgress, val pace: Pace)

/** A challenge with dates, the books read toward it and where it stands. */
data class DatedProgress(val challenge: DatedChallenge, val read: Int, val pace: Pace)

data class ReadingActivityState(
    val loaded: Boolean = false,
    /** The year shown: this year, or the year of the challenge opened from Home. */
    val year: Int = 0,
    /** The shown year's challenge, or null when it has no goal. */
    val current: YearChallenge? = null,
    /** Books finished in the shown year, most recent first. */
    val readThisYear: List<Book> = emptyList(),
    /** The other years with a goal, newest first. */
    val others: List<YearChallenge> = emptyList(),
    /** The challenges with dates (but the one opened), ending last first. */
    val dated: List<DatedProgress> = emptyList(),
    /** The challenge with dates opened from Home, shown first instead of the year's; null otherwise. */
    val focusedDated: DatedProgress? = null,
    /** The books read toward [focusedDated], most recent first. */
    val readInChallenge: List<Book> = emptyList(),
    /** Read books without a read date (they count toward no year). */
    val withoutDate: Int = 0,
    /** The years the statistics can show (with books read, and this year), newest first. */
    val statsYears: List<Int> = emptyList(),
    /** Statistics of the chosen year. */
    val stats: YearStats? = null,
)

/** "Your reading activity": yearly challenges and the books read toward them. */
class ReadingActivityViewModel(
    repo: BookRepository,
    private val challenges: ChallengeRepository,
    private val today: () -> LocalDate = { currentDate() },
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    /** The library's challenges with dates; null where there are none (no library open). */
    private val dated: DatedChallenges? = null,
    /** The challenge opened from Home; null is today's. */
    focus: ActivityFocus? = null,
) : ViewModel() {
    /** The statistics' year; null is this year. */
    private val statsYear = MutableStateFlow<Int?>(null)

    val state: StateFlow<ReadingActivityState> = combine(
        repo.observeBooks(null, ""), challenges.observe(), statsYear, dated?.challenges ?: flowOf(emptyList()),
    ) { books, goals, chosen, withDates ->
        val date = today()
        fun challenge(year: Int, goal: Int): YearChallenge = yearChallenge(books, year, goal, date, timeZone)
        // A challenge no longer there (removed, here or on another device) opens nothing special.
        val focusedDated = (focus as? ActivityFocus.Dated)?.let { f -> withDates.firstOrNull { it.id == f.id } }
        val year = (focus as? ActivityFocus.Year)?.year ?: date.year
        ReadingActivityState(
            loaded = true,
            year = year,
            current = goals.firstOrNull { it.year == year }?.let { challenge(it.year, it.goal) },
            readThisYear = books.readIn(year, timeZone),
            // On a challenge with dates no year is the one shown: every year's challenge is another one.
            others = goals.filter { focusedDated != null || it.year != year }.map { challenge(it.year, it.goal) },
            dated = withDates.filter { it != focusedDated }.map { c -> datedProgress(books, c, date, timeZone) },
            focusedDated = focusedDated?.let { datedProgress(books, it, date, timeZone) },
            readInChallenge = focusedDated?.let { books.readBetween(it, timeZone) }.orEmpty(),
            withoutDate = books.readWithoutDate().size,
            statsYears = statsYears(books, date.year, timeZone),
            // Year statistics belong to a year's challenge, not to one with dates.
            stats = if (focusedDated != null) null else readingStats(books, chosen ?: year, timeZone),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReadingActivityState())

    fun showStats(year: Int) {
        statsYear.value = year
    }

    /**
     * Sets [year]'s goal from what was typed; returns the problem to show, or null when saved. Years from 1900
     * to next year can have a goal.
     */
    fun setGoal(year: String, goal: String): String? {
        val y = year.trim().toIntOrNull()
        val g = goal.trim().toIntOrNull()
        val next = today().year + 1
        return when {
            y == null || y < 1900 || y > next -> "Enter a year up to $next"
            g == null || g !in 1..MAX_GOAL -> "Enter a number of books from 1 to $MAX_GOAL"
            else -> {
                viewModelScope.launch { challenges.setGoal(y, g) }
                null
            }
        }
    }

    fun removeGoal(year: Int) {
        viewModelScope.launch { challenges.remove(year) }
    }

    /** Saves a challenge with dates ([id] null: a new one); returns the problem to show, or null when saved. */
    @OptIn(ExperimentalUuidApi::class)
    fun saveDated(id: String?, name: String, goal: String, start: LocalDate?, end: LocalDate?): String? {
        datedProblem(name, goal, start, end)?.let { return it }
        val store = dated ?: return null
        val challenge = DatedChallenge(id ?: Uuid.random().toString(), name.trim(), goal.trim().toInt(), start!!, end!!)
        viewModelScope.launch { store.save(challenge) }
        return null
    }

    fun removeDated(id: String) {
        val store = dated ?: return
        viewModelScope.launch { store.remove(id) }
    }
}

/** The books read in one year (or, for a null [year], read without a date), most recent first. */
class ReadYearViewModel(repo: BookRepository, val year: Int?, timeZone: TimeZone = TimeZone.currentSystemDefault()) : ViewModel() {
    val books: StateFlow<List<Book>?> = repo.observeBooks(null, "").map { books ->
        if (year == null) books.readWithoutDate().sortedByDescending { it.dateAdded } else books.readIn(year, timeZone)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
