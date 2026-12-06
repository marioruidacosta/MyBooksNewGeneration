package com.mcosta.mybooks.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.library.LibrarySessions
import com.mcosta.mybooks.library.OnSignOut
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.socialMessage
import com.mcosta.mybooks.sync.LibrarySync
import com.mcosta.mybooks.sync.SignOutCheck
import com.mcosta.mybooks.sync.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignOutState(
    val busy: Boolean = false,
    val message: String? = null,
    /** True after signing out (the sign-in screen then takes over). */
    val signedOut: Boolean = false,
    /** "Sign out" was tapped while the library syncs: a last sync runs before asking about the library. */
    val preparingSignOut: Boolean = false,
    /** "Sign out" was tapped while the library syncs: ask whether to keep a copy of it on this phone. */
    val askKeepLibrary: Boolean = false,
    /** With [askKeepLibrary]: what "Remove" would lose. */
    val signOutCheck: SignOutCheck = SignOutCheck(),
)

/** Signing out (More → Sign out): a last sync first while the library syncs, then keep or remove the library here. */
class SignOutViewModel(
    private val services: SocialServices,
    /** Cloud sync of the library; null where it isn't set up (sign out then never asks about the library). */
    private val sync: LibrarySync? = null,
    /** Switches libraries on sign-out; null in tests without libraries (signing out then only ends the session). */
    private val sessions: LibrarySessions<*>? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(SignOutState())
    val state: StateFlow<SignOutState> = _state.asStateFlow()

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
            leaveAccount(sessions, sync, OnSignOut.KEEP) { services.auth.signOut() }
            _state.update { SignOutState(signedOut = true) }
        }
    }

    /**
     * The answer to the sign-out dialog (keep the library on this device, or remove it): the phone then shows its own library, and "Remove"
     * deletes the account's.
     */
    fun signOut(keepLibrary: Boolean) = launchAction {
        preparing?.cancel()
        _state.update { it.copy(askKeepLibrary = false) }
        leaveAccount(sessions, sync, if (keepLibrary) OnSignOut.KEEP else OnSignOut.REMOVE) { services.auth.signOut() }
        _state.update { SignOutState(signedOut = true) }
    }

    /** The sign-out dialog was dismissed: still signed in. */
    fun cancelSignOut() {
        preparing?.cancel()
        _state.update { it.copy(askKeepLibrary = false, preparingSignOut = false) }
    }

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

/** Ends the session with [signOutOfServer], through [sessions] (which switches libraries) where there is one. */
internal suspend fun leaveAccount(sessions: LibrarySessions<*>?, sync: LibrarySync?, after: OnSignOut, signOutOfServer: suspend () -> Unit) {
    if (sessions != null) return sessions.signOut(after, signOutOfServer)
    sync?.signOut()
    try {
        signOutOfServer()
    } finally {
        sync?.signOutFinished()
    }
}
