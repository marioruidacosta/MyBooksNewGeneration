package com.mcosta.mybooks.ui.notifications

import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.factStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.notifications.Notice
import com.mcosta.mybooks.notifications.NoticeKind
import com.mcosta.mybooks.notifications.NoticeTarget
import com.mcosta.mybooks.notifications.ago
import com.mcosta.mybooks.notifications.noticeParts
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.social.PersonAvatar
import com.mcosta.mybooks.ui.social.clubs.ClubIcons
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.data.Look
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size

/**
 * The notifications page: one row per notice, newest first, with who it is about, when, and the book's cover; unread
 * rows tinted with a dot. Tapping a row reads only it and opens what it is about (back comes here); Mark all read.
 * A page under More, as Quotes and Book news: a plain title, no back arrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticesScreen(
    viewModel: NoticesViewModel, onOpen: (NoticeTarget) -> Unit, onOpenFavouriteAuthors: () -> Unit,
    onOpenFavouritePublishers: () -> Unit,
    now: () -> Instant = { Clock.System.now() },
) {
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val read by viewModel.read.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    KeepNoticesFresh(viewModel)
    val at = remember(notices) { now() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val returned = { n: Notice ->
        viewModel.returned(n) { before ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val undo = snackbar.showSnackbar("“${before.title}” is back", actionLabel = "Undo", duration = SnackbarDuration.Short)
                if (undo == SnackbarResult.ActionPerformed) viewModel.lentStill(before)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notifications") },
                actions = { if (notices.any { it.id !in read }) TextButton(onClick = viewModel::markAllRead) { Text("Mark all read") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (loaded && notices.isEmpty()) item { Text("Nothing new", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
            items(notices, key = { it.id }) { n ->
                NoticeRow(
                    n, unread = n.id !in read, time = ago(n.at, maxOf(at, n.at)), onClick = { viewModel.read(n); onOpen(n.target) },
                    actions = if (n.kind != NoticeKind.LENT || !viewModel.canReturn) null else {
                        {
                            // On the unread tint, the ink made for it: the phone's own colours can hide the usual one.
                            val ink = if (n.id !in read) unreadInk() else MaterialTheme.colorScheme.primary
                            val colors = ButtonDefaults.textButtonColors(contentColor = ink)
                            TextButton(onClick = { returned(n) }, colors = colors) { Text("Returned") }
                            TextButton(onClick = { viewModel.later(n) }, colors = colors) { Text("Remind me later") }
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            }
            item {
                FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = onOpenFavouriteAuthors) { Text("Favourite authors") }
                    TextButton(onClick = onOpenFavouritePublishers) { Text("Favourite publishers") }
                }
            }
        }
    }
}

private fun NoticeKind.icon(): ImageVector = when (this) {
    NoticeKind.YEAR_REVIEW -> Icons.Filled.Celebration
    NoticeKind.STALLED -> Icons.Filled.AutoStories
    NoticeKind.LENT -> Icons.Outlined.Handshake
    NoticeKind.FAVOURITE_AUTHOR, NoticeKind.FAVOURITE_PUBLISHER, NoticeKind.EDITION -> Icons.Filled.NewReleases
    NoticeKind.CLUB_INVITE, NoticeKind.CLUB_STARTED -> ClubIcons.people
    else -> Icons.Outlined.Notifications
}

/** What an unread one stands on. Where the tint of what is chosen is black, a new one keeps its black words on white. */
@Composable
private fun unreadBack(): Color = when (LocalLookStyle.current?.look) {
    Look.PAPERBACK -> MaterialTheme.colorScheme.surfaceVariant
    Look.INK -> MaterialTheme.colorScheme.surface
    else -> MaterialTheme.colorScheme.primaryContainer
}

@Composable
private fun unreadInk(): Color =
    if (LocalLookStyle.current?.look.let { it == Look.PAPERBACK || it == Look.INK }) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer

@Composable
private fun NoticeRow(n: Notice, unread: Boolean, time: String, onClick: () -> Unit, actions: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val look = LocalLookStyle.current?.look
    val ink = if (unread) unreadInk() else colors.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth()
            // Unread: tinted, in full ink, with a dot; read: plain and a little grey.
            .background(if (unread) unreadBack() else if (look == null) colors.surface else Color.Transparent)
            // Ink has no tint: a heavy bar marks it.
            .then(if (unread && look == Look.INK) Modifier.drawBehind { drawRect(Color.Black, size = Size(8.dp.toPx(), size.height)) } else Modifier)
            .clickable(onClick = onClick)
            .padding(16.dp, 12.dp)
            .then(if (unread) Modifier.testTag("notice-unread") else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // The usual circle would vanish on an unread row, which has its colour, but for the looks whose rows stay pale.
            val onTint = unread && look != Look.PAPERBACK && look != Look.INK
            val circle = if (onTint) colors.surfaceContainerLow else colors.secondaryContainer
            val drawn = if (onTint) colors.onSurface else colors.onSecondaryContainer
            if (n.who != null) {
                PersonAvatar(n.who.avatarUrl, size = 48.dp, tint = circle, ink = drawn)
            } else {
                Box(Modifier.size(48.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
                    Icon(n.kind.icon(), contentDescription = null, tint = drawn)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    buildAnnotatedString {
                        for (p in noticeParts(n.text, n.who, n.book, n.club)) {
                            if (p.strong) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p.text) } else append(p.text)
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = ink,
                )
                Spacer(Modifier.size(2.dp))
                Text(time, style = factStyle(MaterialTheme.typography.bodySmall), color = ink)
            }
            if (n.book != null) {
                BookCover(n.book.cover, Modifier.size(40.dp, 60.dp).clip(coverShape()), title = n.book.title, authors = n.book.authors)
            }
            if (unread) Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape).background(colors.primary))
        }
        // Under the whole row, as there is no room for both beside the cover; their text starts under the row's own.
        if (actions != null) FlowRow(Modifier.padding(start = 48.dp)) { actions() }
    }
}
