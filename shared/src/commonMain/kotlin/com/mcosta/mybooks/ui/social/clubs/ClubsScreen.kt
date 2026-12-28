package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.social.NO_CLUBS
import com.mcosta.mybooks.social.booksText
import com.mcosta.mybooks.social.invitationNote
import com.mcosta.mybooks.social.invitationText
import com.mcosta.mybooks.social.membersText
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.theme.headFamily
import com.mcosta.mybooks.ui.look.PageBlock
import com.mcosta.mybooks.ui.look.underBar
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.data.Look
import androidx.compose.material3.LocalContentColor

/** The Book clubs page, from Community: my clubs, invitations, and a way to start one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClubsScreen(viewModel: ClubsViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }
    // A club just started opens.
    LaunchedEffect(state.started) { state.started?.let { viewModel.opened(); onOpen(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    TextButton(onClick = onBack, colors = ButtonDefaults.textButtonColors(contentColor = if (LocalLookStyle.current == null) MaterialTheme.colorScheme.onSurface else LocalContentColor.current)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                        Text("Community", Modifier.padding(start = 8.dp), style = ClubType.strong)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        PullToRefreshBox(isRefreshing = state.loading, onRefresh = viewModel::load, modifier = Modifier.padding(padding).fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { MyClubsList(state, viewModel, onOpen) }
        }
    }
    if (state.naming) StartClubSheet(state, viewModel::friends, onStart = viewModel::start, onDismiss = viewModel::closeStart)
}

@Composable
private fun MyClubsList(state: ClubsState, viewModel: ClubsViewModel, onOpen: (Long) -> Unit) {
    val mine = state.mine
    val none = mine != null && mine.clubs.isEmpty()
    PageBlock(Modifier.padding(top = underBar), bleed = 16.dp) {
        Row(Modifier.padding(bottom = if (LocalLookStyle.current?.look == Look.PAPERBACK) 14.dp else 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClubHeading("Book clubs", Modifier.weight(1f), ClubType.clubName)
            if (mine != null && !none) ClubButton("Start a club", viewModel::openStart, small = true)
        }
    }
    state.error?.let { LoadProblem(it, viewModel::load) }
    if (mine == null) return
    if (none && mine.invitations.isEmpty()) Soft(NO_CLUBS)
    for (invitation in mine.invitations) {
        InvitationCard(invitation, invitation.id in state.answering, state.problems[invitation.id]) { join -> viewModel.answer(invitation.id, join) }
    }
    for (club in mine.clubs) ClubRow(club) { onOpen(club.id) }
    if (none) ClubButton("Start a club", viewModel::openStart, small = true)
}

@Composable
internal fun LoadProblem(message: String, onRetry: () -> Unit) {
    Text(message, color = MaterialTheme.colorScheme.error, textDecoration = errorLine)
    OutlinedButton(onClick = onRetry) { Text("Retry") }
}

@Composable
private fun InvitationCard(invitation: ClubInvitation, busy: Boolean, problem: String?, onAnswer: (Boolean) -> Unit) =
    ClubCard(border = MaterialTheme.colorScheme.primary) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            invitation.by?.let { Face(it, 40.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(invitationText(invitation), style = ClubType.strong)
                Soft(invitationNote(invitation))
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine) }
                ButtonPair(Modifier.padding(top = 9.dp)) {
                    ClubButton("Join", { onAnswer(true) }, half().named("Join ${invitation.name}"), !busy, primary = true)
                    ClubButton("No thanks", { onAnswer(false) }, half().named("No thanks to ${invitation.name}"), !busy)
                }
            }
        }
    }

@Composable
private fun ClubRow(club: ClubSummary, onClick: () -> Unit) = ClubCard(Modifier.clip(clubCardShape).clickable(role = Role.Button, onClick = onClick)) {
    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Fan(club.books)
        Column(Modifier.weight(1f)) {
            Text(club.name, style = ClubType.row)
            Text(
                booksText(club.books.map { it.title }), Modifier.padding(top = 2.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = ClubType.small,
                color = if (club.books.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
            )
            Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Faces(club.people, MaterialTheme.colorScheme.surfaceContainerLow)
                Soft(membersText(club.members), style = ClubType.tiny)
            }
        }
    }
}

private const val MAX_FANNED = 3
private val fannedCover = 58.dp

/** The covers of the books a club is reading, the first in front; a question mark when there is none. */
@Composable
private fun Fan(books: List<CoverBook>) {
    val fanned = books.take(MAX_FANNED)
    if (fanned.isEmpty()) {
        Box(Modifier.size(fannedCover, fannedCover * 1.5f).dashed(MaterialTheme.colorScheme.outline, 4.dp).clearAndSetSemantics {}, Alignment.Center) {
            Text("?", color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = headFamily, fontWeight = FontWeight.Medium, fontSize = 26.sp)
        }
    } else {
        Box(Modifier.size(fannedCover + 12.dp * fanned.lastIndex, fannedCover * 1.5f)) {
            for (i in fanned.indices.reversed()) ClubCover(fanned[i], fannedCover, Modifier.offset(x = 12.dp * i).rotate(4f * i))
        }
    }
}
