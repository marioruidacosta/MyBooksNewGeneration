package com.mcosta.mybooks.ui.social.clubs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.share.ClubGone
import com.mcosta.mybooks.share.ClubPhotos
import com.mcosta.mybooks.social.AuthService
import com.mcosta.mybooks.social.ClubAction
import com.mcosta.mybooks.social.ClubsService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.clubMessage
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.SessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ClubsState(
    /** Null until they are loaded. */
    val mine: MyClubs? = null,
    val error: String? = null,
    val loading: Boolean = false,
    /** The invitations being answered. */
    val answering: Set<Long> = emptySet(),
    /** Why answering an invitation failed. */
    val problems: Map<Long, String> = emptyMap(),
    /** The sheet that starts a club is open. */
    val naming: Boolean = false,
    val starting: Boolean = false,
    val startProblem: String? = null,
    /** The club just started, to open; cleared with [ClubsViewModel.opened]. */
    val started: Long? = null,
)

/** The Book clubs page: my clubs, invitations, and starting one. Community counts its invitations. */
class ClubsViewModel(
    private val clubs: ClubsService,
    private val friends: FriendsService,
    auth: AuthService,
    /** Takes down the covers shown to clubs that are gone; see [ClubPhotos.tidyCovers]. */
    private val tidyCovers: suspend (account: String, gone: ClubGone) -> Unit = { _, _ -> },
) : ViewModel() {
    private val _state = MutableStateFlow(ClubsState())
    val state: StateFlow<ClubsState> = _state.asStateFlow()
    private var loading: Job? = null
    private var account: String? = null

    init {
        viewModelScope.launch {
            auth.session.collect { session ->
                val user = (session as? SessionState.SignedIn)?.userId
                if (user == account) return@collect
                // Another account's clubs are never shown.
                loading?.cancel()
                account = user
                _state.value = ClubsState()
                load()
            }
        }
    }

    fun load() {
        val me = account ?: return
        loading?.cancel()
        _state.update { it.copy(loading = true) }
        loading = viewModelScope.launch {
            try {
                val mine = clubs.mine()
                _state.update { it.copy(mine = mine, error = null, loading = false) }
                tidyCovers(me) { club, _ -> mine.clubs.none { it.id == club } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = clubMessage(e, ClubAction.OPEN), loading = false) }
            }
        }
    }

    fun answer(id: Long, join: Boolean) {
        if (id in _state.value.answering) return
        _state.update { it.copy(answering = it.answering + id, problems = it.problems - id) }
        viewModelScope.launch {
            try {
                clubs.answer(id, join)
                // Answered, also when the list can't be loaded now. A list asked for earlier would bring it back.
                loading?.cancel()
                _state.update { it.copy(mine = it.mine?.run { copy(invitations = invitations.filter { i -> i.id != id }) }) }
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(problems = it.problems + (id to clubMessage(e, ClubAction.JOIN))) }
            } finally {
                _state.update { it.copy(answering = it.answering - id) }
            }
        }
    }

    fun openStart() = _state.update { it.copy(naming = true, startProblem = null) }

    fun closeStart() = _state.update { it.copy(naming = false) }

    suspend fun friends(): List<Person> = friends.friends()

    fun start(name: String, invite: List<String>) {
        if (_state.value.starting) return
        _state.update { it.copy(starting = true, startProblem = null) }
        viewModelScope.launch {
            try {
                val id = clubs.start(name, invite)
                _state.update { it.copy(naming = false, started = id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(startProblem = clubMessage(e, ClubAction.START)) }
            } finally {
                _state.update { it.copy(starting = false) }
            }
        }
    }

    fun opened() = _state.update { it.copy(started = null) }
}
