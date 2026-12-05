package com.mcosta.mybooks.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.library.Libraries
import com.mcosta.mybooks.library.LibrarySessions
import com.mcosta.mybooks.library.OnSignOut
import com.mcosta.mybooks.share.SharingStatus
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.social.socialMessage
import com.mcosta.mybooks.sync.LibrarySync
import com.mcosta.mybooks.sync.SignOutCheck
import com.mcosta.mybooks.sync.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AccountState(
    val profile: Profile? = null,
    /** The server answered: [profile] null then means no community profile yet (it's optional), not a failure. */
    val profileLoaded: Boolean = false,
    val blocked: List<Person> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null,
    /** True once the community account was deleted; the screen then closes. */
    val deleted: Boolean = false,
    /** True after signing out; the screen then closes. */
    val signedOut: Boolean = false,
    /** "Sign out" was tapped while the library syncs: a last sync runs before asking about the library. */
    val preparingSignOut: Boolean = false,
    /** "Sign out" was tapped while the library syncs: ask whether to keep a copy of it on this phone. */
    val askKeepLibrary: Boolean = false,
    /** With [askKeepLibrary]: what "Remove" would lose. */
    val signOutCheck: SignOutCheck = SignOutCheck(),
    /** Where library sync stands; null where sync isn't set up. */
    val sync: SyncInfo? = null,
    /** The account's library couldn't be opened; nothing was deleted. */
    val openFailure: String? = null,
)

/** The "Library sync" line in Settings → Account. */
data class SyncInfo(
    val status: SyncStatus,
    /** (books done, books in all) while the first sign-in combines the libraries; null otherwise. */
    val merging: Pair<Int, Int>? = null,
    /** The cloud has no room for more cover photos. */
    val coversFull: Boolean = false,
    /** Changes the server refused since sync started (this phone keeps its values). */
    val setAside: Int = 0,
)

/** What removing the library from this device would lose; shown only once the person asks to remove it. */
fun SignOutCheck.warnings(): List<String> = buildList {
    when {
        waiting == 1 -> add("1 change hasn't reached your account yet. Removing now loses it.")
        waiting > 1 -> add("$waiting changes haven't reached your account yet. Removing now loses them.")
        unconfirmed -> add("Some changes may not have reached your account yet. Removing now loses them.")
    }
    if (ebookFiles) add("Ebook files are only on this phone and will be deleted.")
}

/** The sign-out dialog's button once "Also remove my library from this phone" is ticked. */
val SignOutCheck.removeLabel: String get() = if (anythingWaiting) "Remove anyway and sign out" else "Remove and sign out"

/** Shown in Settings → Account when the account's library couldn't be opened. */
const val OPEN_FAILED = "Couldn't open your library. Try signing in again."

/** The signed-in user's community account: profile, avatar, visibility, blocked people, sign out, delete. */
class AccountViewModel(
    private val services: SocialServices,
    private val shrinker: PhotoShrinker,
    /** Activity sharing; null in tests that don't involve it (the switch then talks to the server only). */
    private val sharing: SharingStatus? = null,
    /** Cloud sync of the library; null where it isn't set up (sign out then never asks about the library). */
    private val sync: LibrarySync? = null,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Switches libraries on sign-out; null in tests without libraries (signing out then only ends the session). */
    private val sessions: LibrarySessions<*>? = null,
    /** The phone's libraries, for the account library's open failure; null in tests without libraries. */
    private val libraries: Libraries<*>? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state.asStateFlow()

    init {
        if (sync != null) {
            viewModelScope.launch {
                combine(sync.status, sync.mergeProgress, sync.coversFull, sync.setAside, ::SyncInfo)
                    .collect { info -> _state.update { it.copy(sync = info) } }
            }
        }
        if (libraries != null) {
            viewModelScope.launch {
                libraries.openFailed.collect { failed ->
                    _state.update { it.copy(openFailure = failed?.let { OPEN_FAILED }) }
                }
            }
        }
        refresh()
    }

    fun refresh() = launchAction {
        val profile = services.profiles.myProfile()
        val blocked = services.safety.blockedPeople()
        _state.update { it.copy(profile = profile, profileLoaded = true, blocked = blocked) }
    }

    fun saveDisplayName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(message = "Enter a name") }
            return
        }
        val visibility = _state.value.profile?.visibility ?: Visibility.FRIENDS
        launchAction { _state.update { it.copy(profile = services.profiles.updateProfile(trimmed.take(50), visibility)) } }
    }

    fun setVisibility(visibility: Visibility) {
        val name = _state.value.profile?.displayName ?: return
        launchAction { _state.update { it.copy(profile = services.profiles.updateProfile(name, visibility)) } }
    }

    /** Shrinks the photo to 512 px off the main thread, then uploads it. */
    fun setAvatar(photo: ByteArray) = launchAction {
        val small = withContext(workDispatcher) { shrinker.shrink(photo, maxSide = 512) }
        _state.update { it.copy(profile = services.profiles.uploadAvatar(small)) }
    }

    /** "Share my reading activity"; off also removes everything shared, on the server and on this phone. */
    fun setShareActivity(enabled: Boolean) = launchAction {
        val profile = sharing?.setShareActivity(enabled) ?: services.profiles.setShareActivity(enabled)
        _state.update { it.copy(profile = profile) }
    }

    fun unblock(userId: String) = launchAction {
        services.safety.unblock(userId)
        _state.update { s -> s.copy(blocked = s.blocked.filterNot { it.id == userId }) }
    }

    private var preparing: Job? = null

    /**
     * "Sign out" tapped: while the library syncs, a last sync first (20 s at most), then ask whether to keep the
     * library, saying what "Remove" would lose ([signOut] with the answer).
     */
    fun signOut() {
        val syncing = sync != null && sync.status.value != SyncStatus.Off
        if (syncing) {
            if (preparing?.isActive == true) return
            preparing = viewModelScope.launch {
                _state.update { it.copy(preparingSignOut = true, message = null) }
                try {
                    val check = try {
                        sync.prepareSignOut()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Nothing could be checked: warn rather than reassure.
                        SignOutCheck(unconfirmed = true)
                    }
                    _state.update { it.copy(askKeepLibrary = true, signOutCheck = check) }
                } finally {
                    _state.update { it.copy(preparingSignOut = false) }
                }
            }
            return
        }
        launchAction {
            // Nothing to lose by keeping it: the account's library stays on the phone, and the phone shows its own.
            leave(OnSignOut.KEEP) { services.auth.signOut() }
            _state.update { AccountState(signedOut = true) }
        }
    }

    /**
     * The answer to the sign-out dialog (keep the library on this device, or remove it): the phone then shows its own library, and "Remove"
     * deletes the account's.
     */
    fun signOut(keepLibrary: Boolean) = launchAction {
        preparing?.cancel()
        _state.update { it.copy(askKeepLibrary = false) }
        leave(if (keepLibrary) OnSignOut.KEEP else OnSignOut.REMOVE) { services.auth.signOut() }
        _state.update { AccountState(signedOut = true) }
    }

    /** "Retry" after "Couldn't sync": tries again now instead of waiting. */
    fun retrySync() {
        val sync = sync ?: return
        viewModelScope.launch { sync.refresh() }
    }

    /** The sign-out dialog was dismissed: still signed in. */
    fun cancelSignOut() {
        preparing?.cancel()
        _state.update { it.copy(askKeepLibrary = false, preparingSignOut = false) }
    }

    /** Deletes the account, and its library on this phone; the app then shows the sign-in screen. */
    fun deleteAccount() = launchAction {
        leave(OnSignOut.REMOVE) { services.profiles.deleteAccount() }
        _state.update { AccountState(deleted = true) }
    }

    /** Ends the session with [signOutOfServer], through [sessions] (which switches libraries) where there is one. */
    private suspend fun leave(after: OnSignOut, signOutOfServer: suspend () -> Unit) {
        if (sessions != null) return sessions.signOut(after, signOutOfServer)
        sync?.signOut()
        try {
            signOutOfServer()
        } finally {
            sync?.signOutFinished()
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun launchAction(action: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = socialMessage(e)) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
