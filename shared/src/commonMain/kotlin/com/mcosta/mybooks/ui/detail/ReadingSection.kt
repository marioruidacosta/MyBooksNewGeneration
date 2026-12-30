package com.mcosta.mybooks.ui.detail

import com.mcosta.mybooks.ui.look.errorLine
import com.mcosta.mybooks.ui.components.ProgressField
import com.mcosta.mybooks.ui.components.SegmentLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.ui.formatDate
import com.mcosta.mybooks.ui.localDate
import com.mcosta.mybooks.ui.look.AlertDialog
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.DatePickerDialog
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.segmentShape
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import com.mcosta.mybooks.ui.components.animatedProgress
import com.mcosta.mybooks.ui.look.DayStamp
import com.mcosta.mybooks.ui.look.flushEnd

/** Start date and progress for a book being read; without the [progress] so far when the page's header says it. */
@Composable
fun ReadingSection(book: Book, viewModel: BookDetailViewModel, progress: Boolean = true) {
    val error by viewModel.progressError.collectAsStateWithLifecycle()
    val finishing by viewModel.finishPrompt.collectAsStateWithLifecycle()
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var byPages by rememberSaveable(book.id) { mutableStateOf(book.currentPage != null || book.progressPercent == null) }
    var input by rememberSaveable(book.id) { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val submit = {
        viewModel.updateProgress(input, byPages)
        input = ""
        focus.clearFocus()
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                book.dateStarted?.let { "Started on ${formatDate(it)}" } ?: "Start date not set",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { pickingDate = true }, modifier = Modifier.flushEnd()) { Text("Change") }
        }

        if (progress) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Progress", style = MaterialTheme.typography.labelLarge)
                Text(progressText(book) ?: "No progress yet", style = MaterialTheme.typography.bodyMedium)
            }
            book.dateStarted?.let { DayStamp("Started", formatDate(it)) }
        }
        if (progress) book.progressPercent?.let { val shown = animatedProgress(it / 100f); LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth()) }

        val field = @Composable { width: Modifier ->
            ProgressField(input, { input = it }, hint = if (byPages) "Page" else "%", isError = error != null, onDone = { submit() }, modifier = width)
        }
        val unit = @Composable { width: Modifier ->
            SingleChoiceSegmentedButtonRow(width) {
                SegmentedButton(selected = byPages, onClick = { byPages = true }, shape = segmentShape(0, 2), label = { SegmentLabel("Pages") })
                SegmentedButton(selected = !byPages, onClick = { byPages = false }, shape = segmentShape(1, 2), label = { SegmentLabel("%") })
            }
        }
        val update = @Composable { Button(onClick = submit, enabled = input.isNotEmpty()) { Text("Update") } }
        BoxWithConstraints {
            val narrow = maxWidth < 340.dp
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (narrow) unit(Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (narrow) field(Modifier.weight(1f)) else {
                        field(Modifier.width(72.dp))
                        unit(Modifier.weight(1f))
                    }
                    update()
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodySmall) }
    }

    if (finishing) {
        AlertDialog(
            onDismissRequest = viewModel::dismissFinish,
            title = { Text("Finished?") },
            text = { Text("You're at the end of “${book.title}”. Mark it as Read, finished today?") },
            confirmButton = { TextButton(onClick = viewModel::markFinished) { Text("Mark as Read") } },
            dismissButton = { TextButton(onClick = viewModel::dismissFinish) { Text("Not yet") } },
        )
    }

    if (pickingDate) {
        DayPicker(
            initial = book.dateStarted ?: Clock.System.now().toEpochMilliseconds(),
            onPicked = { viewModel.setDateStarted(it); pickingDate = false },
            onDismiss = { pickingDate = false },
        )
    }
}

/** Chooses a day, from and to local-midnight epoch millis. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayPicker(initial: Long, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val zone = TimeZone.currentSystemDefault()
    DayPicker(localDate(initial), DatePickerDefaults.YearRange, { onPicked(it.atStartOfDayIn(zone).toEpochMilliseconds()) }, onDismiss)
}

/** The date picker works in UTC midnights: a day is that day in UTC. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayPicker(initial: LocalDate, years: IntRange, onPicked: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(), yearRange = years)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { utc -> onPicked(Instant.fromEpochMilliseconds(utc).toLocalDateTime(TimeZone.UTC).date) } ?: onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { colors ->
        DatePicker(state = state, colors = colors)
    }
}
