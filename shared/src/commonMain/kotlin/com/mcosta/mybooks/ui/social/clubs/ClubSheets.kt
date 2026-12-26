package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.CLOSE_CLUB
import com.mcosta.mybooks.social.CLUB_FULL
import com.mcosta.mybooks.social.finishBookText
import com.mcosta.mybooks.social.finishText
import com.mcosta.mybooks.social.leaveText
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.MAX_CLUB_PEOPLE
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.removeText
import com.mcosta.mybooks.social.startOverText
import com.mcosta.mybooks.ui.detail.DayPicker
import com.mcosta.mybooks.ui.social.FriendPicker
import com.mcosta.mybooks.ui.social.WithFriends
import com.mcosta.mybooks.ui.social.toggled
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.LocalDate

/** The years the server takes for a finish date. */
private val FINISH_YEARS = 2000..2199

private val dateSaver = Saver<LocalDate?, String>(save = { it?.toString().orEmpty() }, restore = { it.ifEmpty { null }?.let(LocalDate::parse) })

/** Whatever is open over [club]'s page. */
@Composable
internal fun ClubSheets(viewModel: ClubViewModel, state: ClubState, club: Club) {
    val sheet = state.sheet ?: return
    val close = viewModel::closeSheet
    val busy = state.busy
    val problem = state.sheetProblem
    val current = club.current
    when (sheet) {
        ClubSheet.Suggest -> ClubBottomSheet("Suggest a book", close) {
            Problem(problem)
            BookPicker(viewModel::books, onPick = { book, _ -> viewModel.suggest(book) }, search = viewModel::search, enabled = !busy)
        }
        ClubSheet.ChooseBook -> ClubBottomSheet(if (current == null) "Start a book" else "Start another book", close) {
            BookPicker(viewModel::books, onPick = { book, _ -> viewModel.open(ClubSheet.Start(book.title, ClubPick.Other(book))) })
        }
        ClubSheet.ChooseCopy -> ClubBottomSheet("Choose my copy", close) {
            BookPicker(viewModel::books, onPick = { _, id -> if (id != null) viewModel.useCopy(id) }, details = true)
        }
        is ClubSheet.Start -> StartDialog(sheet.title, current?.book?.title, busy, problem, { viewModel.startBook(sheet.pick, it) }, close)
        ClubSheet.FinishDate -> FinishDateDialog(current?.finishBy, busy, problem, viewModel::setFinish, close)
        ClubSheet.Finish -> Ask(
            "Finish reading?", finishBookText(current?.book?.title.orEmpty()), "Finish reading", busy, problem, viewModel::finishBook, close,
            danger = false,
        )
        ClubSheet.Invite -> InviteSheet(club, busy, problem, viewModel::friends, viewModel::invite, close)
        ClubSheet.Rename -> RenameDialog(club.name, busy, problem, viewModel::rename, close)
        is ClubSheet.Remove -> sheet.person.let { person ->
            Ask("Remove ${person.displayName}?", removeText(person.displayName), "Remove", busy, problem, { viewModel.remove(person.id) }, close)
        }
        ClubSheet.Leave -> Ask("Leave club?", leaveText(club, viewModel.me), "Leave club", busy, problem, viewModel::leave, close)
        ClubSheet.Close -> Ask("Close club?", CLOSE_CLUB, "Close club", busy, problem, viewModel::close, close)
    }
}

@Composable
private fun Problem(text: String?) {
    if (text != null) Text(text, color = MaterialTheme.colorScheme.error)
}

/** Asks before something that can't simply be undone. */
@Composable
private fun Ask(
    title: String, body: String, confirm: String, busy: Boolean, problem: String?, onConfirm: () -> Unit, onDismiss: () -> Unit,
    danger: Boolean = true,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(body)
            Problem(problem)
        }
    },
    confirmButton = {
        TextButton(onClick = onConfirm, enabled = !busy) {
            if (danger && !busy) Text(confirm, color = MaterialTheme.colorScheme.error) else Text(confirm)
        }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)

/** The finish date, or [none] without one, and a button to choose it. */
@Composable
private fun DayRow(date: LocalDate?, none: String, onDate: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(date?.let { finishText(it, today()) } ?: none, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { picking = true }) { Text(if (date == null) "Set" else "Change") }
    }
    if (picking) DayPicker(date ?: today(), FINISH_YEARS, onPicked = { onDate(it); picking = false }, onDismiss = { picking = false })
}

/** Starts reading [title], with a date if wanted; says so when it takes [current]'s place. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartDialog(title: String, current: String?, busy: Boolean, problem: String?, onStart: (LocalDate?) -> Unit, onDismiss: () -> Unit) {
    var date by rememberSaveable(stateSaver = dateSaver) { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start reading") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current == null) Text(title, style = MaterialTheme.typography.titleMedium) else Text(startOverText(current, title))
                DayRow(date, "Finish by (optional)") { date = it }
                Problem(problem)
            }
        },
        confirmButton = { TextButton(onClick = { onStart(date) }, enabled = !busy) { Text("Start reading") } },
        dismissButton = {
            FlowRow {
                if (date != null) TextButton(onClick = { date = null }) { Text("Remove date") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishDateDialog(old: LocalDate?, busy: Boolean, problem: String?, onSave: (LocalDate?) -> Unit, onDismiss: () -> Unit) {
    var date by rememberSaveable(stateSaver = dateSaver) { mutableStateOf(old) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Finish date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DayRow(date, "Finish by") { date = it }
                Problem(problem)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(date) }, enabled = !busy && date != null) { Text("Save") } },
        dismissButton = {
            FlowRow {
                if (old != null) TextButton(onClick = { onSave(null) }, enabled = !busy) { Text("Remove date") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun RenameDialog(old: String, busy: Boolean, problem: String?, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(old) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename club") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ClubNameField(name) { name = it }
                Problem(problem)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim()) }, enabled = !busy && name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Invites friends who are neither in the club nor invited. */
@Composable
private fun InviteSheet(
    club: Club, busy: Boolean, problem: String?, loadFriends: suspend () -> List<Person>, onInvite: (List<String>) -> Unit, onDismiss: () -> Unit,
) {
    var chosen by rememberSaveable(stateSaver = chosenSaver) { mutableStateOf(emptySet()) }
    val room = (MAX_CLUB_PEOPLE - club.members.size).coerceAtLeast(0)
    ClubBottomSheet("Invite friends", onDismiss) {
        WithFriends(loadFriends, none = "Add friends in Community to invite them.") { all ->
            val here = club.members.map { it.person.id }.toSet()
            val friends = all.filter { it.id !in here }
            if (friends.isEmpty()) {
                Text("All your friends are already here.", style = MaterialTheme.typography.bodyMedium)
            } else {
                FriendPicker(friends, chosen, onToggle = { chosen = chosen.toggled(it) }, max = room)
            }
        }
        if (chosen.size >= room) Text(CLUB_FULL, style = MaterialTheme.typography.bodySmall)
        Problem(problem)
        Button(onClick = { onInvite(chosen.toList()) }, enabled = !busy && chosen.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Sending…" else "Send invitations")
        }
    }
}
