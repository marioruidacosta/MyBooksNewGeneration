package com.mcosta.mybooks.ui.social.clubs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.social.ALREADY_LISTED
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
import com.mcosta.mybooks.social.model.CurrentBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.Person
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
    data object ChooseCopy : ClubSheet
    data class Start(val title: String, val pick: ClubPick) : ClubSheet
    data object FinishDate : ClubSheet
    data object Finish : ClubSheet
    data object Invite : ClubSheet
    data object Rename : ClubSheet
    data class Remove(val person: Person) : ClubSheet
    data object Leave : ClubSheet
    data object Close : ClubSheet
}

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
    /** The title of my copy of the current book; null without one, or when this device doesn't have it. */
    val copyTitle: String? = null,
    /** Why my copy couldn't be added or linked. */
    val copyProblem: String? = null,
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
            val copyTitle = club.current?.copy?.let { library.titleOf(it) }
            _state.update { it.copy(club = club, copyTitle = copyTitle, loading = false, error = null, gone = false) }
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

    /** An action on my copy of the current book. */
    private fun copyAct(run: suspend (CurrentBook) -> String?) {
        val current = _state.value.club?.current ?: return
        attempt(ClubAction.LINK, problem = { state, text -> state.copy(copyProblem = text) }) { run(current) }
    }

    fun addToLibrary() = copyAct { current ->
        val added = library.add(current.book)
        if (added == null) "Couldn't add the book. Try again." else link(current, added)
    }

    fun useCopy(bookId: Long) {
        closeSheet()
        copyAct { current -> link(current, bookId) }
    }

    private suspend fun link(current: CurrentBook, bookId: Long): String? {
        val copy = library.uuidOf(bookId) ?: return NOT_SAVED_YET
        linkCopy(clubs, library, current.id, copy)
        return null
    }

    fun showProgress(show: Boolean) {
        val current = _state.value.club?.current ?: return
        act { clubs.showProgress(current.id, show) }
    }

    fun suggest(book: FeedBook) = attempt(ClubAction.SUGGEST, run = {
        if (clubs.suggest(id, book)) {
            null
        } else {
            // Someone else may have suggested it just now, and then this page doesn't show it yet.
            reload()
            ALREADY_LISTED
        }
    })

    fun removeSuggestion(bookId: Long) = act { clubs.removeSuggestion(bookId) }

    fun startBook(pick: ClubPick, finish: LocalDate?) = act { clubs.startBook(id, pick, finish) }

    fun finishBook() {
        val current = _state.value.club?.current ?: return
        act { clubs.finishBook(current.id) }
    }

    fun setFinish(date: LocalDate?) {
        val current = _state.value.club?.current ?: return
        act { clubs.setFinish(current.id, date) }
    }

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
