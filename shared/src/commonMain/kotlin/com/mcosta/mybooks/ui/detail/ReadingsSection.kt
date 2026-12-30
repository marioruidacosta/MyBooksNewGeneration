package com.mcosta.mybooks.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.days
import com.mcosta.mybooks.domain.monthsRead
import com.mcosta.mybooks.domain.readTimes
import com.mcosta.mybooks.domain.readingForThe
import com.mcosta.mybooks.domain.readingProblem
import com.mcosta.mybooks.domain.shortText
import com.mcosta.mybooks.ui.localDate
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.social.clubs.AddRow
import com.mcosta.mybooks.ui.social.clubs.ClubBottomSheet
import com.mcosta.mybooks.ui.social.clubs.ClubLink
import com.mcosta.mybooks.ui.social.clubs.ClubType
import com.mcosta.mybooks.ui.social.clubs.DayBox
import com.mcosta.mybooks.ui.social.clubs.Problem
import com.mcosta.mybooks.ui.social.clubs.SheetButtons
import com.mcosta.mybooks.ui.social.clubs.Soft
import com.mcosta.mybooks.ui.social.clubs.dateSaver
import com.mcosta.mybooks.ui.social.clubs.named
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

private fun dayText(ms: Long) = localDate(ms).let { "${it.shortText()} ${it.year}" }

/** The readings the book page lists: for a Read book its own, the latest, and then the [earlier] ones. */
internal fun Book.readings(earlier: List<Reading>): List<Reading> =
    if (status == ReadingStatus.READ) listOf(Reading(dateStarted, dateRead)) + earlier else earlier

/** Under the author, for a book with [earlier] readings: how often it was read and when, or which time this is and how far. */
@Composable
internal fun HowOften(book: Book, earlier: List<Reading>) {
    val again = book.status == ReadingStatus.READING
    val all = book.readings(earlier)
    Column(Modifier.padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (again) readingForThe(earlier.size + 1) else readTimes(all.size),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
        val soft = @Composable { text: String ->
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        if (again) {
            LinearProgressIndicator(progress = { (book.progressPercent ?: 0) / 100f }, modifier = Modifier.padding(vertical = 4.dp).width(176.dp))
            soft(book.currentPage?.let { page -> book.pageCount?.let { "Page $page of $it" } ?: "Page $page" } ?: "${book.progressPercent ?: 0}%")
        } else {
            all.monthsRead(TimeZone.currentSystemDefault())?.let { soft(it) }
        }
    }
}

/** The sheet open over the page about a reading: [reading] to change, or null to add one. */
internal class ReadingSheet(val reading: Reading?)

/** Every time the book was read, each to change; while it is read again, that one first, to stop. */
@Composable
internal fun ReadingsSection(book: Book, earlier: List<Reading>, onStop: () -> Unit, onSheet: (ReadingSheet) -> Unit) {
    val again = book.status == ReadingStatus.READING
    val all = book.readings(earlier)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionCard("Readings") {
            Column {
                if (again) ReadingRow("Now", book.dateStarted?.let { "Started ${dayText(it)}" } ?: "Start date not known", "Stop", "Stop reading it again", onStop)
                all.forEachIndexed { i, reading ->
                    if (again || i > 0) HorizontalDivider()
                    val title = reading.finished?.let { "Finished ${dayText(it)}" } ?: "Finish date not known"
                    ReadingRow(title, if (again) null else startText(reading), "Change", "Change: $title") { onSheet(ReadingSheet(reading)) }
                }
            }
        }
        if (again) Soft("Stop puts the book back in Read, with its earlier readings as they were.", Modifier.padding(top = 4.dp))
        AddReading(onSheet)
    }
}

@Composable
internal fun AddReading(onSheet: (ReadingSheet) -> Unit) = AddRow("Add an earlier reading") { onSheet(ReadingSheet(null)) }

private fun startText(reading: Reading): String {
    val started = reading.started?.let { "Started ${dayText(it)}" } ?: "Start date not known"
    val days = reading.days(TimeZone.currentSystemDefault()) ?: return started
    return "$started, $days ${if (days == 1) "day" else "days"}"
}

@Composable
private fun ReadingRow(title: String, text: String?, action: String, actionName: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = ClubType.strong)
        if (text != null) Soft(text)
    }
    ClubLink(action, onClick, Modifier.named(actionName).padding(vertical = 5.dp))
}

/** Changes the days of a reading, or adds one; a reading whose last day isn't known counts as one too. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReadingDaysSheet(
    reading: Reading?, canDelete: Boolean, onSave: (Reading) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit,
) {
    val zone = TimeZone.currentSystemDefault()
    var started by rememberSaveable(stateSaver = dateSaver) { mutableStateOf(reading?.started?.let(::localDate)) }
    var finished by rememberSaveable(stateSaver = dateSaver) { mutableStateOf(reading?.finished?.let(::localDate)) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    // A day left as it was keeps its hour too.
    fun moment(day: LocalDate?, was: Long?): Long? =
        if (day == null) null else was?.takeIf { localDate(it) == day } ?: day.atStartOfDayIn(zone).toEpochMilliseconds()
    val next = Reading(moment(started, reading?.started), moment(finished, reading?.finished))
    val problem = readingProblem(next.started, next.finished, zone)
    ClubBottomSheet(if (reading == null) "Add an earlier reading" else "Change this reading", onDismiss) {
        DayBox("Started", started, onClick = { picking = true }) {
            if (started != null) ClubLink("Remove date", { started = null }, Modifier.padding(end = 14.dp))
        }
        DayBox("Finished", finished, onClick = { picking = false })
        if (finished == null) Soft("Without this day it counts as a time read, but toward no year's challenge.")
        Problem(problem)
        if (reading != null && canDelete) ClubLink("Delete this reading", onDelete)
        SheetButtons("Save", problem == null, { onSave(next) }, onDismiss)
    }
    picking?.let { start ->
        DayPicker(
            (if (start) started ?: finished else finished ?: started) ?: today(), DatePickerDefaults.YearRange,
            onPicked = { if (start) started = it else finished = it; picking = null }, onDismiss = { picking = null },
        )
    }
}
