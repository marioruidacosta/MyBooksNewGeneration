package com.mcosta.mybooks.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mcosta.mybooks.ui.social.LocalMeButton
import androidx.compose.ui.graphics.vector.ImageVector

/** The bottom bar's last tab: what doesn't need a tab of its own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    onOpenPhysical: () -> Unit,
    onOpenNews: () -> Unit,
    onOpenQuotes: () -> Unit,
    onOpenSettings: () -> Unit,
    /** The "Sign out" row, last; null where there is no account (no server settings). */
    signOut: (@Composable () -> Unit)?,
    onOpenNotifications: (() -> Unit)? = null,
    /** Brainshelf, the daily puzzles; null where it isn't available (no account or signed out). */
    onOpenBrainshelf: (() -> Unit)? = null,
) {
    Scaffold(topBar = { TopAppBar(title = { Text("More") }, actions = { LocalMeButton.current?.invoke() }) }) { padding ->
        Column(Modifier.padding(padding)) {
            if (onOpenNotifications != null) {
                MoreRow(Icons.Outlined.Notifications, "Notifications", "New for you: friends, likes and books", onOpenNotifications)
                HorizontalDivider()
            }
            MoreRow(Icons.AutoMirrored.Filled.MenuBook, "Physical library", "Your bookcases, and where each book is", onOpenPhysical)
            HorizontalDivider()
            MoreRow(Icons.Filled.Newspaper, "Book news", "Stories and events from the book world", onOpenNews)
            HorizontalDivider()
            MoreRow(Icons.Filled.FormatQuote, "Quotes", "Every quote you've saved", onOpenQuotes)
            HorizontalDivider()
            if (onOpenBrainshelf != null) {
                MoreRow(Icons.Filled.Extension, "Brainshelf", "Five daily puzzles and the board", onOpenBrainshelf)
                HorizontalDivider()
            }
            MoreRow(Icons.Filled.Settings, "Settings", "Account, appearance, notifications and backup", onOpenSettings)
            if (signOut != null) {
                HorizontalDivider()
                signOut()
            }
        }
    }
}

@Composable
private fun MoreRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
