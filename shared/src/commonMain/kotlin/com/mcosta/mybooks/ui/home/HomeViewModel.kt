package com.mcosta.mybooks.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.challenges.DatedChallenges
import com.mcosta.mybooks.ui.activity.ActivityCard
import com.mcosta.mybooks.ui.activity.activityCards
import com.mcosta.mybooks.ui.activity.datedProgress
import com.mcosta.mybooks.ui.activity.yearChallenge
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.eachOnce
import com.mcosta.mybooks.domain.hasTag
import com.mcosta.mybooks.data.PinnedTags
import com.mcosta.mybooks.data.UP_NEXT_PLACES
import com.mcosta.mybooks.data.UpNext
import com.mcosta.mybooks.domain.ShelfIdea
import com.mcosta.mybooks.domain.ideasFromShelves
import kotlinx.coroutines.flow.flowOf
import com.mcosta.mybooks.ui.components.CoverRef
import com.mcosta.mybooks.ui.detail.ProgressInput
import com.mcosta.mybooks.ui.detail.parseProgress
import com.mcosta.mybooks.ui.today as currentDate
import com.mcosta.mybooks.sync.SyncStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/** The most covers a shelf row fans out. */
const val SHELF_COVERS = 5

/** A shelf row on the home screen ([status] null is All books); [covers] are its most recently added books'. */
data class Shelf(val status: ReadingStatus?, val count: Int, val covers: List<CoverRef>)

/** A row of books on the home screen that is not a shelf: a pinned tag, or the books lent out. */
data class BookGroup(val name: String, val count: Int, val covers: List<CoverRef>)

data class HomeState(
    val loaded: Boolean = false,
    /** Books being read, most recently started first. */
    val reading: List<Book> = emptyList(),
    /** The books to read next, in the order chosen. */
    val upNext: List<Book> = emptyList(),
    /** Up next has a free place, and To read a book for it. */
    val canChoose: Boolean = false,
    /** Books of To read worth a place in Up next; none while it has no free one. */
    val ideas: List<ShelfIdea> = emptyList(),
    /** To read, To buy, Read, then All books. */
    val shelves: List<Shelf> = emptyList(),
    val year: Int = 0,
    /** "Your reading activity": every current challenge, in order (see [activityCards]). */
    val cards: List<ActivityCard> = emptyList(),
    /** Tags pinned to the home screen, in the order pinned. */
    val tags: List<BookGroup> = emptyList(),
    /** Books lent to someone; null when every book is at home. */
    val lent: BookGroup? = null,
    /** No book in the library yet: Home helps to add the first ones. */
    val empty: Boolean = false,
)

/** The home screen: what's being read, this year's challenge, and a row per shelf. */
class HomeViewModel(
    private val repo: BookRepository,
    challenges: ChallengeRepository,
    /** Tags pinned to the home screen; null shows none. */
    pinnedTags: PinnedTags? = null,
    /** The library's challenges with dates; null where there are none (no library open). */
    dated: DatedChallenges? = null,
    today: () -> LocalDate = { currentDate() },
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    /** Asks, after a break, about the book that was being read; null never asks. */
    private val welcome: WelcomeBack? = null,
    /** The books to read next; null shows none. */
    private val upNext: UpNext? = null,
) : ViewModel() {
    val state: StateFlow<HomeState> = combine(
        repo.observeEveryReading(), challenges.observe(), pinnedTags?.tags ?: flowOf(emptyList()), dated?.challenges ?: flowOf(emptyList()),
        upNext?.chosen ?: flowOf(null),
    ) { readings, goals, pins, withDates, chosen ->
        // The challenges count every reading, the shelves each book once.
        val books = readings.eachOnce()
        val date = today()
        val waiting = books.filter { it.status == ReadingStatus.TO_READ }.associateBy { it.id }
        val next = chosen.orEmpty().mapNotNull { waiting[it] }
        val canChoose = chosen != null && next.size < UP_NEXT_PLACES && next.size < waiting.size
        val current = goals.firstOrNull { it.year == date.year }?.let { yearChallenge(readings, it.year, it.goal, date, timeZone) }
        val others = goals.filter { it.year != date.year }.map { yearChallenge(readings, it.year, it.goal, date, timeZone) }
        HomeState(
            loaded = true,
            reading = books.filter { it.status == ReadingStatus.READING }
                .sortedWith(compareByDescending<Book> { it.dateStarted ?: Long.MIN_VALUE }.thenByDescending { it.dateAdded }),
            upNext = next,
            canChoose = canChoose,
            ideas = if (canChoose) ideasFromShelves(books, next.map { it.id }, date.atStartOfDayIn(timeZone).toEpochMilliseconds(), timeZone) else emptyList(),
            shelves = SHELVES.filter { it != ReadingStatus.DID_NOT_FINISH || books.any { b -> b.status == it } }.map { status ->
                val shelf = if (status == null) books else books.filter { it.status == status }
                Shelf(
                    status,
                    shelf.size,
                    shelf.sortedByDescending { it.dateAdded }.take(SHELF_COVERS).map { CoverRef(it.coverUrl, it.title, it.authors) },
                )
            },
            year = date.year,
            cards = activityCards(date, current, others, withDates.map { datedProgress(readings, it, date, timeZone) }),
            tags = pins.map { tag -> group(tag, books.filter { it.hasTag(tag) }) },
            lent = books.filter { it.lentTo != null }.takeIf { it.isNotEmpty() }?.let { group("Lent out", it) },
            empty = books.isEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    /** The first answer from the cloud is in; a later sync doesn't take the question away again. */
    private var cloudAnswered = false

    /** The book asked about after a break ("Still reading Ulysses?"); null when there is nothing to ask. */
    val asking: StateFlow<Asked?> = if (welcome == null) MutableStateFlow(null) else combine(
        welcome.away, welcome.cloud, repo.observeBooks(null, ""),
    ) { away, cloud, _ ->
        if (cloud != SyncStatus.Off && cloud != SyncStatus.Syncing) cloudAnswered = true
        if (!away || !cloudAnswered) return@combine null
        // Read now: the books that came with this may be from before what the cloud just brought.
        val books = repo.observeBooks(null, "").first()
        val moved = repo.lastMoved()
        val now = welcome.clock()
        val book = bookToAskAbout(books, moved, now)
        if (book == null && cloud is SyncStatus.Synced) welcome.answered()
        book?.let { Asked(it, whereItStopped(it, moved[it.id] ?: 0L, now, timeZone)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Now, by the clock the question goes by. */
    fun now(): Long = welcome!!.clock()

    /** Closes the question with an answer about its book. */
    private fun answer(): Book? = asking.value?.book?.also { welcome?.answered?.invoke() }

    /** "Still reading", now at [input]; false when that is no page (or percentage): the question stays. */
    fun stillReading(input: String, byPages: Boolean): Boolean {
        val book = asking.value?.book ?: return true
        if (parseProgress(input, byPages) !is ProgressInput.Invalid) answer()
        return updateProgress(book.id, input, byPages)
    }

    /** "Still reading", at the same place. */
    fun noChange() {
        answer()
    }

    /** "Finished" on [day], or on a day that isn't known (null); the celebration follows. */
    fun finished(day: Long?) {
        val book = answer() ?: return
        viewModelScope.launch { repo.finish(book.id, day) }
    }

    /** "Stopped": Did not finish. Returns the book as it was, for [undo]. */
    fun stopped(): Book? {
        val before = answer() ?: return null
        viewModelScope.launch { repo.setStatus(before.id, ReadingStatus.DID_NOT_FINISH) }
        return before
    }

    /** Puts a book whose status was just changed back as it was. */
    fun undo(before: Book) {
        viewModelScope.launch { repo.putBack(before) }
    }

    /** The books of To read that aren't in Up next yet, to choose from. */
    suspend fun toChoose(): List<Book> {
        val chosen = state.value.upNext.map { it.id }
        return repo.observeBooks(ReadingStatus.TO_READ, "").first().filter { it.id !in chosen }
    }

    /** Gives a book of To read the next free place. */
    fun addToUpNext(id: Long) = changeUpNext { it.add(id) }

    fun removeFromUpNext(id: Long) = changeUpNext { it.remove(id) }

    /** One place up (-1) or down (1). */
    fun moveInUpNext(id: Long, by: Int) = changeUpNext { it.move(id, by) }

    private fun changeUpNext(change: suspend (UpNext) -> Unit) {
        val list = upNext ?: return
        viewModelScope.launch { change(list) }
    }

    /** Starts a book: its place in Up next is free again. Returns it as it was, for [undo]. */
    fun startReading(book: Book): Book {
        viewModelScope.launch { repo.setStatus(book.id, ReadingStatus.READING) }
        return book
    }

    private val _progressError = MutableStateFlow<String?>(null)
    /** What's wrong with the progress typed in the quick-update sheet. */
    val progressError: StateFlow<String?> = _progressError.asStateFlow()

    private val _finishPrompt = MutableStateFlow<Book?>(null)
    /** A book whose progress just reached the end: "Finished? Mark as Read". */
    val finishPrompt: StateFlow<Book?> = _finishPrompt.asStateFlow()

    /**
     * Quick update from the Reading strip: a page, or a percentage when [byPages] is false. Returns whether it was
     * saved (the sheet closes); reaching the last page or 100% asks whether the book is finished.
     */
    fun updateProgress(id: Long, input: String, byPages: Boolean): Boolean {
        val progress = parseProgress(input, byPages)
        if (progress is ProgressInput.Invalid) {
            _progressError.value = progress.message
            return false
        }
        _progressError.value = null
        viewModelScope.launch {
            when (progress) {
                is ProgressInput.Page -> repo.setProgressPages(id, progress.page)
                is ProgressInput.Percent -> repo.setProgressPercent(id, progress.percent)
                is ProgressInput.Invalid -> Unit
            }
            val book = repo.getBook(id)
            if (book != null && book.status == ReadingStatus.READING && book.progressPercent == 100) _finishPrompt.value = book
        }
        return true
    }

    fun clearProgressError() {
        _progressError.value = null
    }

    /** "Mark as Read": the read date is today, and the celebration follows. */
    fun markFinished() {
        val book = _finishPrompt.value ?: return
        _finishPrompt.value = null
        viewModelScope.launch { repo.setStatus(book.id, ReadingStatus.READ) }
    }

    fun dismissFinish() {
        _finishPrompt.value = null
    }

    private companion object {
        /** Did not finish shows only while it has books. */
        val SHELVES = listOf(ReadingStatus.TO_READ, ReadingStatus.WISHLIST, ReadingStatus.READ, ReadingStatus.DID_NOT_FINISH, null)

        /** The newest covers first, like the shelves. */
        fun group(name: String, books: List<Book>) = BookGroup(
            name, books.size, books.sortedByDescending { it.dateAdded }.take(SHELF_COVERS).map { CoverRef(it.coverUrl, it.title, it.authors) },
        )
    }
}
