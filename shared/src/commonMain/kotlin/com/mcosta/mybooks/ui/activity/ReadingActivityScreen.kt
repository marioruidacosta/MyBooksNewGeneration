package com.mcosta.mybooks.ui.activity

import com.mcosta.mybooks.ui.look.errorLine
import com.mcosta.mybooks.ui.look.factStyle
import com.mcosta.mybooks.ui.look.AlertDialog
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.ElevatedCard
import com.mcosta.mybooks.ui.look.FilledTonalButton
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.OutlinedCard
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.look.segmentShape
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.TimeZone
import kotlinx.datetime.LocalDate
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import com.mcosta.mybooks.ui.today as currentDate
import com.mcosta.mybooks.ui.localDate
import com.mcosta.mybooks.ui.detail.DayPicker
import com.mcosta.mybooks.domain.shortText
import com.mcosta.mybooks.domain.datesText
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.domain.MAX_CHALLENGE_NAME
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.domain.ChallengeProgress
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.DoneOwl
import com.mcosta.mybooks.ui.components.animatedProgress
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.coverShadow
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.flushStart
import com.mcosta.mybooks.ui.look.progressHeight

/** Covers per row in the book grids. */
private const val GRID_COLUMNS = 4

/** The goal being edited: a year with a goal, or a new challenge (year chosen in the dialog). */
private data class GoalEdit(val year: Int, val goal: Int?, val isNew: Boolean)

/** A challenge with dates being edited, or a new one ([challenge] null). */
private data class DatedEdit(val challenge: DatedChallenge?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingActivityScreen(
    viewModel: ReadingActivityViewModel,
    onOpenBook: (Long) -> Unit,
    /** The books read in a year; null for read books without a read date. */
    onOpenYear: (Int?) -> Unit,
    /** The year in review of a year with books read. */
    onOpenReview: (Int) -> Unit = {},
    /** Another challenge's page, from the Challenges list. */
    onOpenChallenge: (ActivityFocus) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<GoalEdit?>(null) }
    var editingDates by remember { mutableStateOf<DatedEdit?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removed = { restore: () -> Unit ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar("Challenge removed", actionLabel = "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) restore()
        }
        Unit
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Your reading activity") },
            )
        },
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val focused = state.focusedDated
            item {
                if (focused != null) {
                    DatedChallengeCard(focused, onEdit = { editingDates = DatedEdit(focused.challenge) }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                } else {
                    CurrentChallenge(
                        state,
                        onSet = { editing = GoalEdit(state.year, state.current?.progress?.goal, isNew = false) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (focused != null) {
                item { Heading("Read in this challenge · ${state.readInChallenge.size}") }
                if (state.readInChallenge.isEmpty()) {
                    item { Hint("No books finished between these dates yet.") }
                } else {
                    items(state.readInChallenge.chunked(GRID_COLUMNS)) { row -> CoverRow(row, onOpenBook) }
                }
            }
            if (state.withoutDate > 0) {
                item {
                    OutlinedCard(onClick = { onOpenYear(null) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${state.withoutDate} read ${if (state.withoutDate == 1) "book has" else "books have"} no read " +
                                    "date, so ${if (state.withoutDate == 1) "it doesn't" else "they don't"} count toward any year. " +
                                    "Open one to set its date.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        }
                    }
                }
            }
            state.stats?.let { stats ->
                item { Heading("Statistics") }
                item { StatsSection(state.statsYears, stats, onYear = viewModel::showStats, modifier = Modifier.padding(top = 4.dp)) }
                if (stats.books > 0) item {
                    FilledTonalButton(
                        onClick = { onOpenReview(stats.year) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, null, Modifier.size(18.dp))
                        Text("Your ${stats.year} in review", Modifier.padding(start = 8.dp))
                    }
                }
            }
            if (focused == null) {
                item { Heading("Read in ${state.year} · ${state.readThisYear.size}") }
                if (state.readThisYear.isEmpty()) {
                    item { Hint("No books finished in ${state.year} yet.") }
                } else {
                    items(state.readThisYear.chunked(GRID_COLUMNS)) { row -> CoverRow(row, onOpenBook) }
                }
            }
            item { Heading("Challenges") }
            if (state.others.isEmpty() && state.dated.isEmpty()) item { Hint("Your other years' challenges will be listed here.") }
            items(state.dated, key = { "dated:" + it.challenge.id }) { progress ->
                DatedRow(progress, onOpen = { onOpenChallenge(ActivityFocus.Dated(it)) }, onEdit = { editingDates = DatedEdit(it) })
            }
            items(state.others, key = { it.progress.year }) { challenge ->
                YearRow(challenge, onOpen = { onOpenChallenge(ActivityFocus.Year(it)) }, onEdit = { y, g -> editing = GoalEdit(y, g, isNew = false) })
            }
            item {
                // Wraps: with large text the two don't fit side by side on a narrow phone.
                FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editing = GoalEdit(state.year + 1, null, isNew = true) }) {
                        Icon(Icons.Filled.Add, null)
                        Text("  New challenge")
                    }
                    // Challenges that are over wait here; the list starts hidden each time the screen opens.
                    if (state.archived.isNotEmpty()) {
                        OutlinedButton(onClick = { showArchived = !showArchived }) { Text("Archived (${state.archived.size})") }
                    }
                }
            }
            if (showArchived && state.archived.isNotEmpty()) {
                item { Heading("Archived") }
                items(state.archived, key = { "archived:" + it.key() }) { archived ->
                    when (archived) {
                        is ArchivedChallenge.Dated ->
                            DatedRow(archived.progress, onOpen = { onOpenChallenge(ActivityFocus.Dated(it)) }, onEdit = { editingDates = DatedEdit(it) })
                        is ArchivedChallenge.Year ->
                            YearRow(archived.challenge, onOpen = { onOpenChallenge(ActivityFocus.Year(it)) }, onEdit = { y, g -> editing = GoalEdit(y, g, isNew = false) })
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    editingDates?.let { edit ->
        DatedDialog(
            challenge = edit.challenge,
            onSave = { name, goal, start, end ->
                viewModel.saveDated(edit.challenge?.id, name, goal, start, end).also { if (it == null) editingDates = null }
            },
            onRemove = edit.challenge?.let { c -> { viewModel.removeDated(c.id); editingDates = null; removed { viewModel.restoreDated(c) } } },
            onYear = if (edit.challenge == null) ({ editingDates = null; editing = GoalEdit(state.year + 1, null, isNew = true) }) else null,
            onDismiss = { editingDates = null },
        )
    }
    editing?.let { edit ->
        GoalDialog(
            edit = edit,
            onDates = { editing = null; editingDates = DatedEdit(null) },
            onSave = { year, goal -> viewModel.setGoal(year, goal).also { if (it == null) editing = null } },
            onRemove = edit.goal?.let { goal ->
                { viewModel.removeGoal(edit.year); editing = null; removed { viewModel.restoreGoal(edit.year, goal) } }
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun CurrentChallenge(state: ReadingActivityState, onSet: () -> Unit, modifier: Modifier = Modifier) {
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${state.year} Reading Challenge", style = MaterialTheme.typography.titleLarge)
            val current = state.current
            if (current == null) {
                Text(
                    "Choose how many books you want to read in ${state.year}. Books you mark Read with a read date " +
                        "in ${state.year} count toward it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = onSet) { Text("Set ${state.year} goal") }
            } else {
                Text(current.progress.countText(), style = MaterialTheme.typography.headlineSmall)
                val shown = animatedProgress(current.progress.percent / 100f)
                LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth().height(progressHeight(8.dp)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (current.pace == Pace.Complete) DoneOwl(Modifier.padding(end = 8.dp).size(64.dp))
                    Text(current.pace.text(), style = factStyle(MaterialTheme.typography.bodyMedium), modifier = Modifier.weight(1f))
                    Text("${current.progress.percent}%", style = factStyle(MaterialTheme.typography.bodyMedium))
                }
                TextButton(onClick = onSet, modifier = Modifier.flushStart()) { Text("Edit goal") }
            }
        }
    }
}

/** A challenge with dates opened from Home, in [CurrentChallenge]'s place: its count, progress, dates and pace. */
@Composable
private fun DatedChallengeCard(progress: DatedProgress, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    val c = progress.challenge
    val count = ChallengeProgress(0, c.goal, progress.read)
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(c.name, style = MaterialTheme.typography.titleLarge)
            Text(count.countText(), style = MaterialTheme.typography.headlineSmall)
            val shown = animatedProgress(count.percent / 100f)
            LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth().height(progressHeight(8.dp)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (progress.pace == Pace.Complete) DoneOwl(Modifier.padding(end = 8.dp).size(64.dp))
                Text(
                    "${c.datesText()} · ${if (progress.pace == Pace.Upcoming) "Starts on ${c.start.shortText()}" else progress.pace.text()}",
                    style = factStyle(MaterialTheme.typography.bodyMedium),
                    modifier = Modifier.weight(1f),
                )
                Text("${count.percent}%", style = factStyle(MaterialTheme.typography.bodyMedium))
            }
            TextButton(onClick = onEdit, modifier = Modifier.flushStart()) { Text("Edit challenge") }
        }
    }
}

/** A new challenge is for a year or between two dates. */
@Composable
private fun KindChoice(dates: Boolean, onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(selected = !dates, onClick = { onChange(false) }, shape = segmentShape(0, 2), label = { Text("A year") })
        SegmentedButton(selected = dates, onClick = { onChange(true) }, shape = segmentShape(1, 2), label = { Text("Dates") })
    }
}

/** A challenge between two dates, new ([challenge] null) or edited; [onSave] returns the problem to show, or null when saved. */
@Composable
private fun DatedDialog(
    challenge: DatedChallenge?,
    onSave: (name: String, goal: String, start: LocalDate?, end: LocalDate?) -> String?,
    onRemove: (() -> Unit)?,
    onYear: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(challenge?.name.orEmpty()) }
    var goal by remember { mutableStateOf(challenge?.goal?.toString().orEmpty()) }
    var start by remember { mutableStateOf(challenge?.start) }
    var end by remember { mutableStateOf(challenge?.end) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(challenge?.let { "Edit ${it.name}" } ?: "New challenge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onYear != null) KindChoice(dates = true) { if (!it) onYear() }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_CHALLENGE_NAME); error = null },
                    label = { Text("Name") },
                    placeholder = { Text("Summer reading") },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                        Text(start?.let { "From ${it.shortText()} ${it.year}" } ?: "From…")
                    }
                    OutlinedButton(onClick = { picking = false }, modifier = Modifier.weight(1f)) {
                        Text(end?.let { "To ${it.shortText()} ${it.year}" } ?: "To…")
                    }
                }
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it.filter(Char::isDigit).take(3); error = null },
                    label = { Text("Books to read") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(name, goal, start, end) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
    picking?.let { first ->
        val zone = TimeZone.currentSystemDefault()
        val shown = (if (first) start else end) ?: start ?: currentDate()
        DayPicker(
            initial = shown.atStartOfDayIn(zone).toEpochMilliseconds(),
            onPicked = { ms ->
                val day = localDate(ms)
                if (first) start = day else end = day
                error = null
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

/** Sets or edits a year's goal; [onSave] returns the problem to show, or null when saved. */
@Composable
private fun GoalDialog(
    edit: GoalEdit,
    onSave: (year: String, goal: String) -> String?,
    onRemove: (() -> Unit)?,
    onDates: () -> Unit,
    onDismiss: () -> Unit,
) {
    var year by remember { mutableStateOf(edit.year.toString()) }
    var goal by remember { mutableStateOf(edit.goal?.toString().orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (edit.isNew) "New challenge" else "${edit.year} reading goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (edit.isNew) KindChoice(dates = false) { if (it) onDates() }
                if (edit.isNew) {
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it.filter(Char::isDigit).take(4); error = null },
                        label = { Text("Year") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it.filter(Char::isDigit).take(3); error = null },
                    label = { Text("Books to read") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(year, goal) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun ArchivedChallenge.key(): String = when (this) {
    is ArchivedChallenge.Dated -> "dated:" + progress.challenge.id
    is ArchivedChallenge.Year -> "year:" + challenge.progress.year
}

/** A challenge with dates in a list: opens on tap, with its Edit button. */
@Composable
private fun DatedRow(progress: DatedProgress, onOpen: (String) -> Unit, onEdit: (DatedChallenge) -> Unit) {
    val c = progress.challenge
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(c.id) }.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${c.name} · ${ChallengeProgress(0, c.goal, progress.read).countText()}", style = MaterialTheme.typography.titleSmall)
            Text(
                "${c.datesText()} · ${if (progress.pace == Pace.Upcoming) "Starts on ${c.start.shortText()}" else progress.pace.text()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onEdit(c) }) { Icon(Icons.Filled.Edit, "Edit ${c.name}") }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

/** A year's challenge in a list: opens on tap, with its Edit button. */
@Composable
private fun YearRow(challenge: YearChallenge, onOpen: (Int) -> Unit, onEdit: (Int, Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(challenge.progress.year) }.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${challenge.progress.year} · ${challenge.progress.countText()}", style = MaterialTheme.typography.titleSmall)
            Text(challenge.pace.text(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { onEdit(challenge.progress.year, challenge.progress.goal) }) {
            Icon(Icons.Filled.Edit, "Edit ${challenge.progress.year} goal")
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

/** A row of the cover grid (the last row may be short). */
@Composable
internal fun CoverRow(books: List<Book>, onOpenBook: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (book in books) {
            Surface(
                shape = coverShape(),
                modifier = Modifier.weight(1f).aspectRatio(2f / 3f).coverShadow(3.dp).clickable { onOpenBook(book.id) },
            ) {
                BookCover(book.coverUrl, Modifier.fillMaxSize(), title = book.title, authors = book.authors)
            }
        }
        repeat(GRID_COLUMNS - books.size) { Spacer(Modifier.weight(1f)) }
    }
}
