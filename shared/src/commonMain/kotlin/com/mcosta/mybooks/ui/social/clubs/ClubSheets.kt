package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.ui.look.errorLine
import com.mcosta.mybooks.ui.look.pillShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.CLOSE_CLUB
import com.mcosta.mybooks.social.CLUB_FULL
import com.mcosta.mybooks.social.FINISH_READING
import com.mcosta.mybooks.social.NOT_SHARED
import com.mcosta.mybooks.social.READ_LATER
import com.mcosta.mybooks.social.SHOW_COVER
import com.mcosta.mybooks.social.goesOnText
import com.mcosta.mybooks.social.leaveText
import com.mcosta.mybooks.social.longDate
import com.mcosta.mybooks.social.membersText
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MAX_CLUB_PEOPLE
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.Reading
import com.mcosta.mybooks.social.removeText
import com.mcosta.mybooks.social.startedText
import com.mcosta.mybooks.ui.detail.DayPicker
import com.mcosta.mybooks.ui.social.FriendPicker
import com.mcosta.mybooks.ui.social.WithFriends
import com.mcosta.mybooks.ui.social.toggled
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** The years the server takes for a finish date. */
private val FINISH_YEARS = 2000..2199

internal val dateSaver = Saver<LocalDate?, String>(save = { it?.toString().orEmpty() }, restore = { it.ifEmpty { null }?.let(LocalDate::parse) })

/** Whatever is open over [club]'s page. */
@Composable
internal fun ClubSheets(viewModel: ClubViewModel, state: ClubState, club: Club, onOpenBook: (Long) -> Unit) {
    val sheet = state.sheet ?: return
    val close = viewModel::closeSheet
    val busy = state.busy
    val problem = state.sheetProblem
    when (sheet) {
        is ClubSheet.Details -> ClubBookDetails(viewModel, state, club, sheet.id, onOpenBook)
        ClubSheet.Suggest -> PickSheet("Suggest a book", viewModel, viewModel::pickToSuggest, close, all = true, busy = busy, problem = problem)
        is ClubSheet.SuggestPrivate -> SuggestPrivateSheet(sheet.book, busy, problem, { viewModel.suggest(sheet.book, sheet.mine, it) }, close)
        ClubSheet.ChooseBook -> PickSheet(
            if (club.readings.isEmpty()) "Start a book" else "Start another book", viewModel, viewModel::pickToStart, close,
        )
        is ClubSheet.ChooseCopy ->
            PickSheet("Choose my copy", viewModel, { _, id -> if (id != null) viewModel.useCopy(sheet.reading, id) }, close, details = true)
        // Each book has its own date: one kept while Android ended the app must not turn up for another book.
        is ClubSheet.Start -> key(sheet.pick) {
            StartSheet(sheet.book, club.readings, sheet.asksCover, busy, problem, { day, cover -> viewModel.startBook(sheet.pick, day, sheet.mine, cover) }, close)
        }
        is ClubSheet.EditReading -> key(sheet.reading.id) {
            val reading = sheet.reading
            EditSheet(
                reading, club.members.count { it.joined }, busy, problem, onSave = { viewModel.setFinish(reading.id, it) },
                onFinish = { viewModel.open(ClubSheet.Finish(reading)) }, onLater = { viewModel.open(ClubSheet.ReadLater(reading)) }, close,
            )
        }
        is ClubSheet.Finish -> sheet.reading.let {
            Ask("Finish reading ${it.book.title}?", FINISH_READING, "Finish reading", busy, problem, { viewModel.finishBook(it.id) }, close, danger = false)
        }
        is ClubSheet.ReadLater -> sheet.reading.let {
            Ask("Read ${it.book.title} later?", READ_LATER, "Read it later", busy, problem, { viewModel.readLater(it.id) }, close, danger = false)
        }
        ClubSheet.Invite -> InviteSheet(club, busy, problem, viewModel::friends, viewModel::invite, close)
        ClubSheet.Rename -> RenameSheet(club.name, busy, problem, viewModel::rename, close)
        is ClubSheet.Remove -> sheet.person.let { person ->
            Ask("Remove ${person.displayName}?", removeText(person.displayName), "Remove", busy, problem, { viewModel.remove(person.id) }, close)
        }
        ClubSheet.Leave -> Ask("Leave club?", leaveText(club, viewModel.me), "Leave club", busy, problem, viewModel::leave, close)
        ClubSheet.Close -> Ask("Close club?", CLOSE_CLUB, "Close club", busy, problem, viewModel::close, close)
    }
}

@Composable
internal fun Problem(text: String?) {
    if (text != null) Text(text, color = MaterialTheme.colorScheme.error, textDecoration = errorLine)
}

/** Chooses a book: one of mine or, with [all], any other too. */
@Composable
private fun PickSheet(
    title: String, viewModel: ClubViewModel, onPick: (FeedBook, Long?) -> Unit, onDismiss: () -> Unit,
    all: Boolean = false, details: Boolean = false, busy: Boolean = false, problem: String? = null,
) = ClubBottomSheet(title, onDismiss, scrolls = true) {
    Problem(problem)
    val search = viewModel::search.takeIf { all }
    BookPicker(viewModel::books, onPick, search, details, enabled = !busy, listModifier = Modifier.weight(1f, fill = false))
    ClubButton("Cancel", onDismiss, Modifier.fillMaxWidth())
}

/** Asks before something that can't simply be undone. */
@Composable
private fun Ask(
    title: String, body: String, confirm: String, busy: Boolean, problem: String?, onConfirm: () -> Unit, onDismiss: () -> Unit,
    danger: Boolean = true,
) = ClubBottomSheet(title, onDismiss) {
    Text(body, style = ClubType.body)
    Problem(problem)
    SheetButtons(confirm, !busy, onConfirm, onDismiss, danger)
}

@Composable
private fun SheetBook(book: FeedBook, width: Dp, vararg lines: String?) = SheetBook(CoverBook(book.title, book.authors, book.coverUrl), width, *lines)

/** The book a sheet is about, with [lines] under its title. */
@Composable
internal fun SheetBook(book: CoverBook, width: Dp, vararg lines: String?) =
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        ClubCover(book, width)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(book.title, style = ClubType.section, maxLines = 4, overflow = TextOverflow.Ellipsis)
            for (line in lines) if (!line.isNullOrBlank()) Soft(line)
        }
    }

/** A book marked "Don't share" keeps its cover photo to itself, unless its reader lets the club see it. */
@Composable
private fun AskCover(show: Boolean, onChange: (Boolean) -> Unit) = ClubNote {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(NOT_SHARED, style = ClubType.small)
        Row(
            Modifier.fillMaxWidth().toggleable(show, role = Role.Switch, onValueChange = onChange),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(SHOW_COVER, Modifier.weight(1f), style = ClubType.strong)
            Switch(show, onCheckedChange = null, Modifier.padding(vertical = 8.dp))
        }
    }
}

/** Suggests a "Don't share" book of mine, once it is said whether the club sees its cover. */
@Composable
private fun SuggestPrivateSheet(book: FeedBook, busy: Boolean, problem: String?, onSuggest: (showCover: Boolean) -> Unit, onDismiss: () -> Unit) {
    var showCover by rememberSaveable { mutableStateOf(true) }
    ClubBottomSheet("Suggest a book", onDismiss) {
        SheetBook(book, 84.dp, book.authors)
        AskCover(showCover) { showCover = it }
        Problem(problem)
        SheetButtons("Suggest", !busy, { onSuggest(showCover) }, onDismiss)
    }
}

/** A day in a box under its [label]; a tap opens the calendar ([onClick]). [more] is at the end of the box. */
@Composable
internal fun DayBox(label: String, date: LocalDate?, onClick: () -> Unit, more: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = ClubType.label)
        val value = date?.let(::longDate) ?: "Choose a date"
        Surface(shape = clubFieldShape, color = colors.surfaceContainerLowest, border = BorderStroke(1.dp, colors.outline)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).heightIn(min = 50.dp).clickable(role = Role.Button, onClick = onClick).named("$label: $value").padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(ClubIcons.calendar, contentDescription = null, Modifier.size(20.dp))
                    Text(value, color = if (date == null) colors.onSurfaceVariant else Color.Unspecified, style = ClubType.body)
                }
                more()
            }
        }
    }
}

/** What a button sets the date to; one that is a choice, not a step, says when it is the one chosen. */
private class DateStep(val label: String, val date: LocalDate, val chosen: Boolean? = null)

/** The day to finish by, with ways to set it without the calendar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishField(label: String, date: LocalDate?, onDate: (LocalDate?) -> Unit, steps: List<DateStep>) {
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DayBox(label, date, onClick = { picking = true }) {
            if (date != null) ClubLink("Remove", { onDate(null) }, Modifier.padding(end = 14.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (step in steps) {
                if (step.chosen == null) {
                    SuggestionChip({ onDate(step.date) }, { Text(step.label, style = ClubType.small) }, Modifier.heightIn(min = 36.dp), shape = pillShape())
                } else {
                    ClubChip(step.label, step.chosen) { onDate(step.date) }
                }
            }
        }
    }
    if (picking) DayPicker(date ?: today(), FINISH_YEARS, onPicked = { onDate(it); picking = false }, onDismiss = { picking = false })
}

/** Starts reading [book], with a date if wanted, beside the [others] being read. With [asksCover], it also asks whether the club sees its cover. */
@Composable
private fun StartSheet(
    book: FeedBook, others: List<Reading>, asksCover: Boolean, busy: Boolean, problem: String?,
    onStart: (LocalDate?, showCover: Boolean) -> Unit, onDismiss: () -> Unit,
) {
    var showCover by rememberSaveable { mutableStateOf(true) }
    var date by rememberSaveable(stateSaver = dateSaver) { mutableStateOf(null) }
    val today = today()
    fun choice(label: String, day: LocalDate) = DateStep(label, day, chosen = day == date)
    ClubBottomSheet("Start reading", onDismiss) {
        SheetBook(book, 84.dp, book.authors, book.pages?.let { "$it pages" })
        FinishField(
            "Finish by (optional)", date, { date = it },
            listOf(
                choice("2 weeks", today.plus(2, DateTimeUnit.WEEK)), choice("1 month", today.plus(1, DateTimeUnit.MONTH)),
                choice("2 months", today.plus(2, DateTimeUnit.MONTH)),
            ),
        )
        goesOnText(others.map { it.book.title })?.let { goesOn ->
            ClubNote {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ClubCover(others[0].book, 28.dp)
                    Text(goesOn, style = ClubType.small, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (asksCover) AskCover(showCover) { showCover = it }
        Problem(problem)
        SheetButtons("Start reading", !busy, { onStart(date, asksCover && showCover) }, onDismiss)
    }
}

/** The organiser's choices about a reading: its date, or ending it. Never the book itself. */
@Composable
private fun EditSheet(
    reading: Reading, members: Int, busy: Boolean, problem: String?,
    onSave: (LocalDate?) -> Unit, onFinish: () -> Unit, onLater: () -> Unit, onDismiss: () -> Unit,
) {
    var date by rememberSaveable(stateSaver = dateSaver) { mutableStateOf(reading.finishBy) }
    val today = today()
    val from = date ?: today
    val title = reading.book.title
    ClubBottomSheet("Edit reading", onDismiss) {
        SheetBook(reading.book, 58.dp, "${startedText(reading.startedAt, today)}, ${membersText(members)}")
        FinishField(
            "Finish by", date, { date = it },
            listOf(
                DateStep("+ 1 week", from.plus(1, DateTimeUnit.WEEK)), DateStep("+ 2 weeks", from.plus(2, DateTimeUnit.WEEK)),
                DateStep("+ 1 month", from.plus(1, DateTimeUnit.MONTH)),
            ),
        )
        Problem(problem)
        SheetButtons("Save", !busy, { if (date == reading.finishBy) onDismiss() else onSave(date) }, onDismiss)
        Column(Modifier.padding(top = 4.dp)) {
            HorizontalDivider()
            Option(ClubIcons.check, "Finish reading", "$title goes to the \"Read together\" shelf.", !busy, onFinish)
            HorizontalDivider()
            Option(ClubIcons.undo, "Read it later", "$title goes back to \"Suggested books\".", !busy, onLater)
        }
    }
}

@Composable
private fun Option(icon: ImageVector, title: String, text: String, enabled: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = onClick).padding(2.dp, 13.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, contentDescription = null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
    Column {
        Text(title, style = ClubType.strong)
        Soft(text, maxLines = 2)
    }
}

@Composable
private fun RenameSheet(old: String, busy: Boolean, problem: String?, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(old) }
    ClubBottomSheet("Rename club", onDismiss) {
        ClubNameField(name) { name = it }
        Problem(problem)
        SheetButtons("Save", !busy && name.isNotBlank(), { onSave(name.trim()) }, onDismiss)
    }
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
        SheetButtons(if (busy) "Sending…" else "Send invitations", !busy && chosen.isNotEmpty(), { onInvite(chosen.toList()) }, onDismiss)
    }
}
