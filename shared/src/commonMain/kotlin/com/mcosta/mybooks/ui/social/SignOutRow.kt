package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** More's "Sign out": the last sync and the keep-or-remove question, as [SignOutViewModel] runs them. */
@Composable
fun SignOutRow(viewModel: SignOutViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val waiting = state.preparingSignOut || state.busy
    ListItem(
        headlineContent = { Text(if (state.preparingSignOut) "Syncing before signing out…" else "Sign out") },
        supportingContent = {
            val message = state.message
            if (message != null) Text(message, color = MaterialTheme.colorScheme.error, textDecoration = errorLine)
            else Text("Leave this account on this phone")
        },
        leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
        modifier = Modifier.clickable(enabled = !waiting) { viewModel.signOut() },
    )
    if (state.askKeepLibrary) {
        KeepLibraryDialog(
            state.signOutCheck,
            onKeep = { viewModel.signOut(keepLibrary = true) },
            onRemove = { viewModel.signOut(keepLibrary = false) },
            onDismiss = viewModel::cancelSignOut,
        )
    }
}
