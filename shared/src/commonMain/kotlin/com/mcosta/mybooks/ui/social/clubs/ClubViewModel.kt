package com.mcosta.mybooks.ui.social.clubs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.domain.Book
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
    data object Suggest : ClubSheet
    data object ChooseBook : ClubSheet
    data class ChooseCopy(val reading: Reading) : ClubSheet

    /** Starting [book]; [mine] is its id in my library when it was chosen there. */
    data class Start(val book: FeedBook, val pick: ClubPick, val mine: Long? = null) : ClubSheet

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
    /** The titles of my linked copies this device has, by the reading's id. */
    val copyTitles: Map<Long, String> = emptyMap(),
    val copyProblem: CopyProblem? = null,
    /** To say once; cleared with [ClubViewModel.dismissMessage]. */
    val message: String? = null,
    /** I left or closed the club: there is nothing to show after it. */
    val left: Boolean = false,
)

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

    fun load() {
        if (_state.value.busy || _state.value.left) return
        loading?.cancel()
        loading = viewModelScope.launch { reload() }
    }

    /** True when the club is on screen as it is now. */
    private suspend fun reload(): Boolean {
        _state.update { it.copy(loading = true) }
        try {
            val club = openClub(clubs, library, id)
            val copyTitles = club.readings.mapNotNull { r -> r.copy?.let { library.titleOf(it) }?.let { r.id to it } }.toMap()
            _state.update { it.copy(club = club, copyTitles = copyTitles, copyProblem = null, loading = false, error = null, gone = false) }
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

    fun dismissMessage() = _state.update { it.copy(message = null) }

    suspend fun books(): List<Book> = library.books()

    suspend fun search(query: String): List<AuthorBook> = search.invoke(query)

    suspend fun friends(): List<Person> = friends.friends()

    /**
     * Runs an action, then shows the club after it. [run] answers what still stands in the way, or null when it is done,
     * which closes the sheet. When what it was about is gone, the page loads again and says that the club changed; other
     * failures go to [problem].
     */
    private fun attempt(
        doing: ClubAction,
        problem: (ClubState, String) -> ClubState = { state, text ->
            if (state.sheet == null) state.copy(message = text) else state.copy(sheetProblem = text)
        },
        run: suspend () -> String?,
    ) {
        if (_state.value.busy || _state.value.club == null) return
        // A page asked for before this action would show the club as it was.
        loading?.cancel()
        _state.update { it.copy(busy = true, loading = false, sheetProblem = null, copyProblem = null) }
        viewModelScope.launch {
            try {
                val left = run()
                if (left != null) {
                    _state.update { problem(it, left) }
                } else {
                    closeSheet()
                    if (!_state.value.left) reload()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is SocialException && e.kind == SocialException.Kind.NOT_AVAILABLE) {
                    closeSheet()
                    if (reload()) _state.update { it.copy(message = CLUB_CHANGED) }
                } else {
                    _state.update { problem(it, clubMessage(e, doing)) }
                }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun act(doing: ClubAction = ClubAction.OPEN, run: suspend () -> Unit) = attempt(doing, run = { run(); null })

    /** An action on my copy of the book of [reading]. */
    private fun copyAct(reading: Reading, run: suspend () -> String?) =
        attempt(ClubAction.LINK, problem = { state, text -> state.copy(copyProblem = CopyProblem(reading.id, text)) }, run)

    fun addToLibrary(reading: Reading) = copyAct(reading) {
        val added = library.add(reading.book)
        if (added == null) "Couldn't add the book. Try again." else link(reading, added)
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

    /** [book] as members get it: a cover photo of my library ([mine] is its id there) goes as its shared copy, or not at all. */
    private suspend fun toShare(book: FeedBook, mine: Long?): FeedBook =
        if (mine == null || book.coverUrl == null || book.coverUrl.startsWith("https://")) book else book.copy(coverUrl = library.coverCopy(mine))

    fun suggest(book: FeedBook, mine: Long?) = attempt(ClubAction.SUGGEST, run = {
        if (clubs.suggest(id, toShare(book, mine))) {
            null
        } else {
            // Someone else may have suggested it just now, and then this page doesn't show it yet.
            reload()
            ALREADY_LISTED
        }
    })

    fun removeSuggestion(bookId: Long) = act { clubs.removeSuggestion(bookId) }

    fun startBook(pick: ClubPick, finish: LocalDate?, mine: Long? = null) = attempt(ClubAction.READ, run = {
        // The server leaves a book being read as it is, and answers with its reading.
        val started = clubs.startBook(id, if (pick is ClubPick.Other) ClubPick.Other(toShare(pick.book, mine)) else pick, finish)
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
