package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.social.NO_CLUBS
import com.mcosta.mybooks.social.booksText
import com.mcosta.mybooks.social.invitationNote
import com.mcosta.mybooks.social.invitationText
import com.mcosta.mybooks.social.membersText
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.CoverBook

/** "Book clubs" on Community's Friends tab: my clubs, invitations, and a way to start one. */
@Composable
fun ClubsSection(
    state: ClubsState,
    onStart: () -> Unit,
    onOpen: (Long) -> Unit,
    onAnswer: (id: Long, join: Boolean) -> Unit,
    onRetry: () -> Unit = {},
) {
    val mine = state.mine
    val none = mine != null && mine.clubs.isEmpty()
    Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClubHeading("Book clubs", Modifier.weight(1f), ClubType.question)
            if (mine != null && !none) ClubButton("Start a club", onStart, small = true)
        }
        state.error?.let { LoadProblem(it, onRetry) }
        if (mine != null) {
            if (none && mine.invitations.isEmpty()) Soft(NO_CLUBS)
            for (invitation in mine.invitations) {
                InvitationCard(invitation, invitation.id in state.answering, state.problems[invitation.id]) { join -> onAnswer(invitation.id, join) }
            }
            for (club in mine.clubs) ClubRow(club) { onOpen(club.id) }
            if (none) ClubButton("Start a club", onStart, small = true)
        }
    }
    HorizontalDivider()
}

@Composable
internal fun LoadProblem(message: String, onRetry: () -> Unit) {
    Text(message, color = MaterialTheme.colorScheme.error)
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
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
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
            Text("?", color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 26.sp)
        }
    } else {
        Box(Modifier.size(fannedCover + 12.dp * fanned.lastIndex, fannedCover * 1.5f)) {
            for (i in fanned.indices.reversed()) ClubCover(fanned[i], fannedCover, Modifier.offset(x = 12.dp * i).rotate(4f * i))
        }
    }
}
