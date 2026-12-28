package com.mcosta.mybooks.ui.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mcosta.mybooks.AppContainer
import com.mcosta.mybooks.library.LibraryId
import com.mcosta.mybooks.library.OnSignOut
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.look.OutlinedButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.mcosta.mybooks.ui.theme.WithoutBars

/**
 * Nothing of the app without a signed-in account: the sign-in screen alone while signed out, the app's paper while the
 * stored session loads (never the sign-in screen), and [content] once the account's own library is the active one.
 * Decided by the session alone, never by the network: offline, a stored session stays signed in.
 */
@Composable
fun SignInGate(container: AppContainer, content: @Composable () -> Unit) {
    val social = container.social ?: return Message("This build has no server settings.")
    val session by social.auth.session.collectAsStateWithLifecycle()
    val active by container.libraries.active.collectAsStateWithLifecycle()
    val openFailed by container.libraries.openFailed.collectAsStateWithLifecycle()
    val idle = container.idleSession
    val signedOutForIdle = idle?.expired?.collectAsStateWithLifecycle()?.value == true
    val signingOut = container.sessions?.signingOut?.collectAsStateWithLifecycle()?.value == true
    // Read once, from this phone (no network): the account whose session is kept here.
    val stored = remember { container.storedAccount() }
    when (val state = session) {
        // A kept session still loading (its token may be refreshing over a slow network): its library shows at once.
        SessionState.Loading -> if (stored != null && active.id == stored) content() else Paper()
        SessionState.SignedOut -> GateSignIn(
            social,
            container,
            notice = when {
                // The session ended without the user asking (rejected, revoked): the account's library waits for it.
                active.id is LibraryId.Account && !signingOut -> "Sign in again to sync"
                signedOutForIdle -> "You were signed out after 90 days without use. Sign in to open your library again. It's still on this device."
                else -> null
            },
        )
        is SessionState.SignedIn -> {
            if (signedOutForIdle) LaunchedEffect(Unit) { idle?.dismissExpired() }
            val account = LibraryId.Account(state.userId)
            when {
                active.id == account -> content()
                openFailed == account -> Message(OPEN_FAILED) {
                    OutlinedButton(onClick = {
                        container.applicationScope.launch {
                            try {
                                // endSession: offline too (the session then ends on this phone only).
                                container.sessions?.signOut(OnSignOut.KEEP) { social.auth.endSession() } ?: social.auth.endSession()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // Still signed in, with the same message on screen: trying again is safe.
                            }
                        }
                    }) { Text("Sign out") }
                }
                // Signing in switches to the account's library: a moment of paper, then the app.
                else -> Paper()
            }
        }
    }
}

/** The sign-in screen in front of the app: its own view models, gone once signed in (a later sign-in starts afresh). */
@Composable
private fun GateSignIn(social: SocialServices, container: AppContainer, notice: String?) {
    val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        val signIn = viewModel {
            SignInViewModel(
                social.auth, social.profiles,
                onProfileCreated = { container.sharingStatus?.refresh() },
                beforeVerify = { container.idleSession?.signingIn() },
            )
        }
        // No way back into the app: Back leaves it.
        WithoutBars { SignInScreen(signIn, onBack = null, onDone = {}, notice = notice) }
    }
}

@Composable
private fun Paper() = Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))

@Composable
private fun Message(text: String, action: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            action()
        }
    }
}
