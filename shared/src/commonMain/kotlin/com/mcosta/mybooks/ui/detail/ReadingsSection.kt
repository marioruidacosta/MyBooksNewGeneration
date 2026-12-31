package com.mcosta.mybooks.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.readingProblem
import com.mcosta.mybooks.ui.formatDate
import com.mcosta.mybooks.ui.localDate
import com.mcosta.mybooks.ui.look.factStyle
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

/** The sheet open over the page about a reading: [reading] to change, or null to add one. */
internal class ReadingSheet(val reading: Reading?)

/**
 * The times a book was read, each to change, and "Add an earlier reading": all a Read book's Reading section has, the last
 * of it for the others. Only the button for a book without [earlier] readings.
 */
@Composable
internal fun Readings(book: Book, earlier: List<Reading>, onSheet: (ReadingSheet) -> Unit) = Column {
    val read = book.status == ReadingStatus.READ
    // A Read book holds its latest reading itself.
    val all = if (read) listOf(Reading(book.dateStarted, book.dateRead)) + earlier else earlier
    val name = ClubType.label.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (all.isNotEmpty()) {
        if (!read) Text("Earlier readings", Modifier.padding(top = 8.dp).semantics { heading() }, style = ClubType.strong)
        ReadingLine(
            Modifier.padding(top = 4.dp, bottom = 6.dp), { Text("Started", it, style = name) }, { Text("Finished", it, style = name) },
            // Takes the room of the buttons under it, so the days stand under their names.
            { Text("Change", Modifier.alpha(0f).clearAndSetSemantics {}, style = ClubType.label) },
        )
        all.forEach { reading ->
            HorizontalDivider()
            ReadingLine(Modifier.heightIn(min = 48.dp).testTag("reading"), { Day("Started", reading.started, it) }, { Day("Finished", reading.finished, it) }) {
                ClubLink("Change", { onSheet(ReadingSheet(reading)) }, Modifier.named(reading.finished?.let { "Change: Finished ${formatDate(it)}" } ?: "Change: finish date not set").padding(vertical = 5.dp))
            }
        }
        HorizontalDivider()
    }
    AddRow("Add an earlier reading") { onSheet(ReadingSheet(null)) }
}

@Composable
private fun ReadingLine(modifier: Modifier, started: @Composable (Modifier) -> Unit, finished: @Composable (Modifier) -> Unit, change: @Composable () -> Unit) = Row(
    modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    started(Modifier.weight(1f))
    finished(Modifier.weight(1f))
    change()
}

/** A day under its [name], which is read out with it. */
@Composable
private fun Day(name: String, at: Long?, modifier: Modifier) {
    val text = at?.let(::formatDate) ?: "Not set"
    val colors = MaterialTheme.colorScheme
    val style = factStyle(ClubType.small)
    // Wide letters (Card Catalogue's typewriter, or a large font size) get smaller, so a day stays on one line.
    Text(
        text, modifier.semantics { contentDescription = "$name: $text" }, color = if (at == null) colors.onSurfaceVariant else colors.onSurface, style = style,
        maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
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
