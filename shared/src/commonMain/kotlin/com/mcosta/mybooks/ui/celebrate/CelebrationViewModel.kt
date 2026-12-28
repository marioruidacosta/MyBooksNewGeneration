package com.mcosta.mybooks.ui.celebrate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.ReadingEvents
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.domain.pace
import com.mcosta.mybooks.domain.readIn
import com.mcosta.mybooks.ui.activity.countText
import com.mcosta.mybooks.ui.activity.text
import com.mcosta.mybooks.ui.today as currentDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** A book just finished, and what it means for the year. */
data class Celebration(
    val book: Book,
    /** The year it was finished in; null when the day isn't known (it counts toward no year). */
    val year: Int?,
    /** Books finished that year, this one included. */
    val readThisYear: Int,
    /** That year's challenge, or null without a goal. */
    val challenge: ChallengeProgress?,
    val pace: Pace?,
    /** A goal can be set: this year has none yet. */
    val offersGoal: Boolean = challenge == null,
)

/** "19 of 30 books · 1 book ahead of schedule", or without a goal "That's 19 books in 2026"; null without a year. */
fun Celebration.line(): String? {
    val c = challenge
    if (year == null) return null
    return if (c != null) "${c.countText()} · ${pace!!.text()}" else "That's ${if (readThisYear == 1) "1 book" else "$readThisYear books"} in $year"
}

/** Shows a celebration whenever a book is marked as Read, from any screen. */
class CelebrationViewModel(
    private val repo: BookRepository,
    private val challenges: ChallengeRepository,
    events: ReadingEvents,
    private val today: () -> LocalDate = { currentDate() },
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : ViewModel() {
    private val _celebration = MutableStateFlow<Celebration?>(null)
    val celebration: StateFlow<Celebration?> = _celebration.asStateFlow()

    init {
        viewModelScope.launch { events.finished.collect { show(it) } }
    }

    private suspend fun show(id: Long) {
        val book = repo.getBook(id) ?: return
        val date = today()
        val year = book.dateRead?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(timeZone).year }
        val read = if (year == null) 0 else repo.observeBooks(null, "").first().readIn(year, timeZone).size
        val goal = challenges.all().firstOrNull { it.year == year }
        val progress = goal?.let { ChallengeProgress(it.year, it.goal, read) }
        _celebration.value = Celebration(book, year, read, progress, progress?.pace(date), offersGoal = progress == null && year == date.year)
    }

    /** Scores the finished book from the celebration. */
    fun rate(rating: Int) {
        val c = _celebration.value ?: return
        _celebration.value = c.copy(book = c.book.copy(rating = rating))
        viewModelScope.launch { repo.setRating(c.book.id, rating) }
    }

    /** Closes the celebration; what the reader wants to [remember] of the book goes to its private notes. */
    fun finish(remember: String) {
        val c = _celebration.value ?: return
        _celebration.value = null
        viewModelScope.launch { repo.addToNotes(c.book.id, remember) }
    }
}
