package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.INVITATION_NOTE
import com.mcosta.mybooks.social.NO_CLUBS
import com.mcosta.mybooks.social.invitationText
import com.mcosta.mybooks.social.membersText
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.rowText

internal val clubCardShape = RoundedCornerShape(12.dp)

/** What a button does, when its label alone doesn't say to whom or to which book. */
internal fun Modifier.named(name: String): Modifier = semantics { contentDescription = name }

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
    Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Book clubs", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (mine != null && !none) OutlinedButton(onClick = onStart) { Text("Start a club") }
        }
        state.error?.let { LoadProblem(it, onRetry) }
        if (mine != null) {
            if (none && mine.invitations.isEmpty()) {
                Text(NO_CLUBS, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            for (invitation in mine.invitations) {
                InvitationCard(invitation, invitation.id in state.answering, state.problems[invitation.id]) { join -> onAnswer(invitation.id, join) }
            }
            for (club in mine.clubs) ClubRow(club) { onOpen(club.id) }
            if (none) OutlinedButton(onClick = onStart) { Text("Start a club") }
        }
    }
    HorizontalDivider()
}

@Composable
internal fun LoadProblem(message: String, onRetry: () -> Unit) {
    Text(message, color = MaterialTheme.colorScheme.error)
    OutlinedButton(onClick = onRetry) { Text("Retry") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvitationCard(invitation: ClubInvitation, busy: Boolean, problem: String?, onAnswer: (Boolean) -> Unit) {
    Surface(
        shape = clubCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(invitationText(invitation), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(INVITATION_NOTE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAnswer(true) }, enabled = !busy, modifier = Modifier.named("Join ${invitation.name}")) { Text("Join") }
                TextButton(onClick = { onAnswer(false) }, enabled = !busy, modifier = Modifier.named("No thanks to ${invitation.name}")) { Text("No thanks") }
            }
        }
    }
}

@Composable
private fun ClubRow(club: ClubSummary, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = clubCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(club.name, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.titleMedium)
                Text(
                    membersText(club.members), Modifier.alignByBaseline(), maxLines = 1,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                rowText(club), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
