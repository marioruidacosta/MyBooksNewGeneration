package com.mcosta.mybooks.ui.social.clubs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.ALREADY_LISTED
import com.mcosta.mybooks.social.ALREADY_READING
import com.mcosta.mybooks.social.CLUB_CHANGED
import com.mcosta.mybooks.social.ClubAction
import com.mcosta.mybooks.social.ClubsService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.NOT_SAVED_YET
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.clubMessage
import com.mcosta.mybooks.social.invitedText
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.Reading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** What is open over the club's page. */
sealed interface ClubSheet {
    /** What any of the club's books is, by its id there. */
    data class Details(val id: Long) : ClubSheet
    data object Suggest : ClubSheet

    /** Suggesting [book], [mine] in my library and marked "Don't share": does the club see its cover? */
    data class SuggestPrivate(val book: FeedBook, val mine: Long) : ClubSheet
    data object ChooseBook : ClubSheet
    data class ChooseCopy(val reading: Reading) : ClubSheet

    /** Starting [book]; [mine] is its id in my library when it was chosen there. [asksCover]: as [SuggestPrivate]. */
    data class Start(val book: FeedBook, val pick: ClubPick, val mine: Long? = null, val asksCover: Boolean = false) : ClubSheet

    /** The organiser's choices about a reading: its date, or ending it. Never the book itself. */
    data class EditReading(val reading: Reading) : ClubSheet
    data class Finish(val reading: Reading) : ClubSheet
    data class ReadLater(val reading: Reading) : ClubSheet
    data object Invite : ClubSheet
    data object Rename : ClubSheet
    data class Remove(val person: Person) : ClubSheet
    data object Leave : ClubSheet
    data object Close : ClubSheet
}

/** Why my copy of the book of [reading] (its id) couldn't be added or linked. */
data class CopyProblem(val reading: Long, val text: String)

data class ClubState(
    val club: Club? = null,
    val loading: Boolean = false,
    /** Why it couldn't be loaded. */
    val error: String? = null,
    /** The club is closed, or I am no longer in it. */
    val gone: Boolean = false,
    /** An action is under way: another one waits for it. */
    val busy: Boolean = false,
    val sheet: ClubSheet? = null,
    /** Why the open sheet's action failed. */
    val sheetProblem: String? = null,
    /** My linked copies this device has, by the reading's id. */
    val copies: Map<Long, Book> = emptyMap(),
    /** My library. */
    val books: List<Book> = emptyList(),
    val copyProblem: CopyProblem? = null,
    /** To say once; cleared with [ClubViewModel.dismissMessage]. */
    val message: String? = null,
    /** I left or closed the club: there is nothing to show after it. */
    val left: Boolean = false,
) {
    /** My library's copy of the club's book [id]. */
    fun copyOf(id: Long): Book? = copies[id] ?: club?.book(id)?.let { books.clubCopy(it) }
}

private const val ADD_FAILED = "Couldn't add the book. Try again."

/** Where nobody could miss it: in the sheet it is about, [from], while that is open; else over the page. */
private fun ClubState.withProblem(text: String, from: ClubSheet?) =
    if (from != null && sheet == from) copy(sheetProblem = text) else copy(message = text)

/** One club's page. The screen calls [load] each time it is shown. */
class ClubViewModel(
    private val clubs: ClubsService,
    private val friends: FriendsService,
    private val library: ClubLibrary,
    private val search: suspend (String) -> List<AuthorBook>,
    /** My id. */
    val me: String?,
    private val id: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(ClubState())
    val state: StateFlow<ClubState> = _state.asStateFlow()
    private var loading: Job? = null
    private var voting: Job? = null

    /** My votes that aren't at the server yet, by the book's id: what it has, and what I want. */
    private val votes = linkedMapOf<Long, Vote>()

    private class Vote(var there: Boolean?, var wanted: Boolean?)

    /** The page is to be loaded once my vote is there: until then it would come without it. */
    private var loadAfterVote = false

    fun load() {
        if (voting?.isActive == true) loadAfterVote = true else startLoad()
    }

    private fun startLoad() {
        if (_state.value.busy || _state.value.left) return
        loading?.cancel()
        loading = viewModelScope.launch { reload() }
    }

    /** True when the club is on screen as it is now. */
    private suspend fun reload(): Boolean {
        _state.update { it.copy(loading = true) }
        try {
            // Before the server answers: a book added just now is in my library already.
            library.books().let { books -> _state.update { it.copy(books = books) } }
            val club = openClub(clubs, library, id)
            val copies = club.readings.mapNotNull { r -> r.copy?.let { library.copyOf(it) }?.let { r.id to it } }.toMap()
            val books = library.books()
            _state.update {
                it.copy(
                    club = club, copies = copies, books = books, copyProblem = null, loading = false, error = null, gone = false,
                    sheet = it.sheet.takeUnless { open -> open is ClubSheet.Details && club.book(open.id) == null },
                )
            }
            if (me != null) viewModelScope.launch { library.tidyCovers(me, club.lacks()) }
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val gone = e is SocialException && e.kind == SocialException.Kind.NOT_AVAILABLE
            _state.update {
                it.copy(
                    club = if (gone) null else it.club, loading = false, gone = gone,
                    error = clubMessage(e, ClubAction.OPEN), sheet = if (gone) null else it.sheet,
                )
            }
            return false
        }
    }

    fun open(sheet: ClubSheet) = _state.update { it.copy(sheet = sheet, sheetProblem = null) }

    fun closeSheet() = _state.update { it.copy(sheet = null, sheetProblem = null) }

    /** Not another one, opened meanwhile. */
    private fun close(sheet: ClubSheet?) = _state.update { if (it.sheet == sheet) it.copy(sheet = null, sheetProblem = null) else it }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    suspend fun books(): List<Book> = library.books()

    suspend fun search(query: String): List<AuthorBook> = search.invoke(query)

    suspend fun friends(): List<Person> = friends.friends()

    /**
     * Runs an action, then shows the club after it. [run] answers what still stands in the way, or null when it is done,
     * which closes the sheet it was started from unless [keepSheet]. When what it was about is gone, the page loads again and
     * says that the club changed; other failures go to [problem], or else to that sheet or over the page.
     */
    private fun attempt(
        doing: ClubAction,
        problem: ((ClubState, String) -> ClubState)? = null,
        keepSheet: Boolean = false,
        run: suspend () -> String?,
    ) {
        if (_state.value.busy || _state.value.club == null) return
        val from = _state.value.sheet
        fun failed(text: String) = _state.update { problem?.invoke(it, text) ?: it.withProblem(text, from) }
        // A page asked for before this action would show the club as it was.
        loading?.cancel()
        _state.update { it.copy(busy = true, loading = false, sheetProblem = null, copyProblem = null) }
        viewModelScope.launch {
            try {
                voting?.join()
                val left = run()
                if (left != null) {
                    failed(left)
                } else {
                    if (!keepSheet) close(from)
                    if (!_state.value.left) reload()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is SocialException && e.kind == SocialException.Kind.NOT_AVAILABLE) {
                    close(from)
                    if (reload()) _state.update { it.copy(message = CLUB_CHANGED) }
                } else {
                    failed(clubMessage(e, doing))
                }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun act(doing: ClubAction = ClubAction.OPEN, run: suspend () -> Unit) = attempt(doing, run = { run(); null })

    /** An action on my copy of the book of [reading]. */
    private fun copyAct(reading: Reading, run: suspend () -> String?) =
        attempt(ClubAction.LINK, problem = { state, text -> state.copy(copyProblem = CopyProblem(reading.id, text)) }, run = run)

    fun addToLibrary(reading: Reading) = copyAct(reading) {
        val added = library.add(reading.book, ReadingStatus.TO_READ)
        if (added == null) ADD_FAILED else link(reading, added)
    }

    /** Adds the club's book [id] to my library from its details, which stay open. Loading the page then links the copy of one being read. */
    fun addBook(id: Long, status: ReadingStatus) {
        val book = _state.value.club?.book(id) ?: return
        attempt(ClubAction.LINK, keepSheet = true) { if (library.add(book, status) == null) ADD_FAILED else null }
    }

    fun useCopy(reading: Reading, bookId: Long) {
        closeSheet()
        copyAct(reading) { link(reading, bookId) }
    }

    private suspend fun link(reading: Reading, bookId: Long): String? {
        val copy = library.uuidOf(bookId) ?: return NOT_SAVED_YET
        linkCopy(clubs, library, reading.id, copy)
        return null
    }

    fun showProgress(reading: Long, show: Boolean) = act { clubs.showProgress(reading, show) }

    /**
     * [book] as members get it: a cover photo of my library ([mine] is its id there) goes as its shared copy, or not at all.
     * That of a "Don't share" book goes only when I said so with [showCover].
     */
    private suspend fun toShare(book: FeedBook, mine: Long?, showCover: Boolean): FeedBook = when {
        mine == null || book.coverUrl == null || book.coverUrl.startsWith("https://") -> book
        !library.holdsCoverBack(mine) -> book.copy(coverUrl = library.coverCopy(mine))
        else -> book.copy(coverUrl = if (showCover) library.privateCoverCopy(mine, id) else null)
    }

    /** A book was chosen in the open sheet: [then] learns whether to ask about its cover, unless that sheet is closed by then. */
    private fun chosen(mine: Long?, then: (asksCover: Boolean) -> Unit) {
        val from = _state.value.sheet
        viewModelScope.launch {
            val asks = mine != null && library.holdsCoverBack(mine)
            if (_state.value.sheet == from) then(asks)
        }
    }

    fun pickToSuggest(book: FeedBook, mine: Long?) =
        chosen(mine) { asks -> if (asks && mine != null) open(ClubSheet.SuggestPrivate(book, mine)) else suggest(book, mine) }

    fun pickToStart(book: FeedBook, mine: Long?) =
        chosen(mine) { asks -> open(ClubSheet.Start(book, ClubPick.Other(book), mine, asks)) }

    fun suggest(book: FeedBook, mine: Long?, showCover: Boolean = false) = attempt(ClubAction.SUGGEST, run = {
        if (clubs.suggest(id, toShare(book, mine, showCover))) {
            null
        } else {
            // Someone else may have suggested it just now, and then this page doesn't show it yet.
            reload()
            ALREADY_LISTED
        }
    })

    /** Shows my vote at once. They are sent one after the other, so that the last tap on a book is the vote that counts. */
    fun vote(suggestion: ClubSuggestion, like: Boolean?) {
        if (_state.value.busy) return
        // A page asked for before my vote would show the club without it.
        if (loading?.isActive == true) loadAfterVote = true
        loading?.cancel()
        _state.update { it.copy(loading = false, sheetProblem = null) }
        showVote(suggestion.id, like)
        votes.getOrPut(suggestion.id) { Vote(suggestion.myVote, like) }.wanted = like
        if (voting?.isActive != true) voting = viewModelScope.launch { sendVotes() }
    }

    private fun showVote(book: Long, like: Boolean?) = _state.update { state ->
        state.copy(club = state.club?.let { club -> club.copy(suggestions = club.suggestions.map { if (it.id == book) it.withVote(like) else it }) })
    }

    private suspend fun sendVotes() {
        while (votes.isNotEmpty()) {
            val (book, vote) = votes.entries.first()
            val sent = vote.wanted
            try {
                clubs.vote(book, sent)
                vote.there = sent
                showVote(book, vote.wanted)
                if (vote.wanted == sent) votes.remove(book)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                votes.remove(book)
                showVote(book, vote.there)
                val details = ClubSheet.Details(book)
                if (e is SocialException && e.kind == SocialException.Kind.NOT_AVAILABLE) {
                    close(details)
                    if (reload()) _state.update { it.copy(message = CLUB_CHANGED) }
                } else {
                    _state.update { it.withProblem(clubMessage(e, ClubAction.OPEN), details) }
                }
            }
        }
        if (loadAfterVote) {
            loadAfterVote = false
            startLoad()
        }
    }

    fun removeSuggestion(bookId: Long) = act { clubs.removeSuggestion(bookId) }

    fun startBook(pick: ClubPick, finish: LocalDate?, mine: Long? = null, showCover: Boolean = false) = attempt(ClubAction.READ, run = {
        // The server leaves a book being read as it is, and answers with its reading.
        val started = clubs.startBook(id, if (pick is ClubPick.Other) ClubPick.Other(toShare(pick.book, mine, showCover)) else pick, finish)
        if (_state.value.club?.readings.orEmpty().any { it.id == started }) ALREADY_READING else null
    })

    fun finishBook(reading: Long) = act { clubs.finishBook(reading) }

    fun readLater(reading: Long) = act { clubs.readLater(reading) }

    fun setFinish(reading: Long, date: LocalDate?) = act { clubs.setFinish(reading, date) }

    fun invite(people: List<String>) = act(ClubAction.INVITE) {
        val sent = clubs.invite(id, people)
        _state.update { it.copy(message = invitedText(sent, people.size)) }
    }

    /** Removes a member, or takes back an open invitation. */
    fun remove(personId: String) = act { clubs.remove(id, personId) }

    fun rename(name: String) = act { clubs.rename(id, name) }

    fun leave() = act {
        clubs.leave(id)
        _state.update { it.copy(left = true) }
    }

    fun close() = act {
        clubs.close(id)
        _state.update { it.copy(left = true) }
    }
}
