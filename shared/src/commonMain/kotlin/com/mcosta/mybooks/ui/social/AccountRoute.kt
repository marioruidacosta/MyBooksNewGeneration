package com.mcosta.mybooks.ui.social

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mcosta.mybooks.library.Libraries
import com.mcosta.mybooks.library.LibrarySessions
import com.mcosta.mybooks.share.SharingStatus
import com.mcosta.mybooks.social.IdleSession
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.sync.LibrarySync
import com.mcosta.mybooks.ui.LocalPlatformServices

/**
 * The signed-in account (the app shows only to one): its screen, with sign out and delete, whether or not it has a
 * community profile; "Create a community profile" opens the username step.
 */
@Composable
fun AccountRoute(
    services: SocialServices,
    sharing: SharingStatus?,
    onBack: () -> Unit,
    sync: LibrarySync? = null,
    sessions: LibrarySessions<*>? = null,
    libraries: Libraries<*>? = null,
    idle: IdleSession? = null,
    /** Saves the library's backup file (offered before deleting the account). */
    onSaveBackup: (() -> Unit)? = null,
    backupMessage: String? = null,
) {
    val signIn = viewModel { SignInViewModel(services.auth, services.profiles, onProfileCreated = { sharing?.refresh() }, beforeVerify = { idle?.signingIn() }) }
    val signInState by signIn.state.collectAsStateWithLifecycle()
    val shrinker = LocalPlatformServices.current.shrinker
    val account = viewModel { AccountViewModel(services, shrinker, sharing, sync = sync, sessions = sessions, libraries = libraries) }
    var creatingProfile by rememberSaveable { mutableStateOf(false) }
    // The profile exists now: back to the account, showing it.
    LaunchedEffect(signInState.step, creatingProfile) {
        if (creatingProfile && signInState.step == SignInStep.DONE) {
            creatingProfile = false
            account.refresh()
        }
    }
    if (creatingProfile) {
        SignInScreen(signIn, onBack = { creatingProfile = false }, onDone = {})
    } else {
        AccountScreen(
            account,
            onBack = onBack,
            onSaveBackup = onSaveBackup,
            backupMessage = backupMessage,
            onCreateProfile = { creatingProfile = true },
        )
    }
}
