package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.look.DropdownMenu
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.mcosta.mybooks.ui.look.GlassesRim
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.data.Look
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color

/** Up to two initials of a name ("Mario Costa" is "MC"); else the first letter of [fallback]. */
internal fun initials(name: String?, fallback: String): String {
    val words = name.orEmpty().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val letters = when {
        words.size > 1 -> "${words.first()[0]}${words.last()[0]}"
        words.size == 1 -> words[0].take(1)
        else -> fallback.trim().take(1).ifEmpty { "?" }
    }
    return letters.uppercase()
}

/** Who is signed in: their profile (null before a username is chosen) and their email. */
data class MeState(val email: String = "", val profile: Profile? = null) {
    /** "@username", or the email before a username is chosen. */
    val handle: String get() = profile?.let { "@${it.username}" } ?: email
    val initials: String get() = initials(profile?.displayName, email)
}

class MeViewModel(private val services: SocialServices) : ViewModel() {
    private val _state = MutableStateFlow(MeState())
    val state: StateFlow<MeState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            services.auth.session.collect { session ->
                _state.value = MeState(email = (session as? SessionState.SignedIn)?.email.orEmpty())
                if (session is SessionState.SignedIn) load()
            }
        }
    }

    /** Loads the profile again (a new photo or name from Account). */
    fun refresh() {
        if (services.auth.session.value is SessionState.SignedIn) viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val profile = try {
            services.profiles.myProfile()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return // Offline: the last one known stays.
        }
        _state.value = _state.value.copy(profile = profile)
    }
}

/** The signed-in person's picture at the right end of a main screen's top bar; null where there is no account. */
val LocalMeButton = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

/**
 * The signed-in person's picture (or initials); it opens a small card with their name and @username
 * (or the email, before a username is chosen), Account and Sign out.
 */
@Composable
fun MeButton(viewModel: MeViewModel, signOut: SignOutViewModel, onOpenAccount: () -> Unit) {
    val me by viewModel.state.collectAsStateWithLifecycle()
    val leaving by signOut.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refresh() }

    Box {
        MeAvatarButton(me, onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MeCard(me, leaving, onOpenAccount = { open = false; onOpenAccount() }, onSignOut = signOut::signOut)
        }
    }
    if (leaving.askKeepLibrary) {
        KeepLibraryDialog(
            leaving.signOutCheck,
            onKeep = { open = false; signOut.signOut(keepLibrary = true) },
            onRemove = { open = false; signOut.signOut(keepLibrary = false) },
            onDismiss = signOut::cancelSignOut,
        )
    }
}

/** The top bar's picture, or initials. */
@Composable
fun MeAvatarButton(me: MeState, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag("me-button").semantics { contentDescription = "Your account: ${me.handle}" },
    ) {
        val style = LocalLookStyle.current
        // Libravio's stands in the rim of the owl's glasses, Paperback's on the page's colour.
        val rim = if (style?.look == Look.LIBRAVIO) Modifier.border(3.dp, GlassesRim, CircleShape).padding(3.dp) else Modifier
        val printed = style?.look == Look.PAPERBACK
        val size = if (style?.look == Look.LIBRAVIO) 30.dp else 32.dp
        PersonAvatar(me.profile?.avatarUrl, rim, size, me.initials, if (printed) style.page else style?.face, if (printed) Color.White else style?.onFace)
    }
}

/** The card [MeButton] opens: who is signed in, Account and Sign out. */
@Composable
fun MeCard(me: MeState, leaving: SignOutState, onOpenAccount: () -> Unit, onSignOut: () -> Unit) {
    Column {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(me.profile?.avatarUrl, size = 48.dp, initials = me.initials)
            Spacer(Modifier.width(12.dp))
            Column {
                me.profile?.let { Text(it.displayName, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold) }
                Text(me.handle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Account") },
            leadingIcon = { Icon(Icons.Filled.ManageAccounts, null) },
            onClick = onOpenAccount,
        )
        DropdownMenuItem(
            text = { Text(if (leaving.preparingSignOut) "Syncing before signing out…" else "Sign out") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
            enabled = !leaving.preparingSignOut && !leaving.busy,
            onClick = onSignOut,
        )
        leaving.message?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error, textDecoration = errorLine) }
    }
}
