package com.mcosta.mybooks.ui.home

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.ui.detail.DayPicker
import androidx.compose.material3.OutlinedTextField
import com.mcosta.mybooks.ui.social.clubs.ButtonPair
import com.mcosta.mybooks.ui.social.clubs.ClubBottomSheet
import com.mcosta.mybooks.ui.social.clubs.ClubButton
import com.mcosta.mybooks.ui.social.clubs.ClubCard
import com.mcosta.mybooks.ui.social.clubs.ClubChip
import com.mcosta.mybooks.ui.social.clubs.ClubCover
import com.mcosta.mybooks.ui.social.clubs.ClubType
import com.mcosta.mybooks.ui.social.clubs.DayBox
import com.mcosta.mybooks.ui.social.clubs.SheetButtons
import com.mcosta.mybooks.ui.social.clubs.Soft
import com.mcosta.mybooks.ui.social.clubs.clubFieldShape
import com.mcosta.mybooks.ui.social.clubs.half
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/** After a break, home asks once about the book last being read; any answer closes it (as the website's WelcomeBack.tsx). */
@Composable
internal fun WelcomeBackCard(asked: Asked, onStillReading: () -> Unit, onFinished: () -> Unit, onStopped: () -> Unit, modifier: Modifier = Modifier) {
    val book = asked.book
    ClubCard(modifier.widthIn(max = 512.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ClubCover(CoverBook(book.title, book.authors, book.coverUrl), 58.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "Still reading ${book.title}?", Modifier.semantics { heading() }, style = ClubType.section, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                    Soft(asked.text)
                }
            }
            // Side by side, very large words would break in the middle.
            if (LocalDensity.current.fontScale >= 1.5f) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ClubButton("Still reading", onStillReading, Modifier.fillMaxWidth(), primary = true)
                ClubButton("Finished", onFinished, Modifier.fillMaxWidth())
                ClubButton("Stopped", onStopped, Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClubButton("Still reading", onStillReading, Modifier.weight(1.25f).fillMaxHeight(), primary = true)
                ClubButton("Finished", onFinished, Modifier.weight(1f).fillMaxHeight())
                ClubButton("Stopped", onStopped, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/** "Still reading": the page it is at now. [onSave] says whether it could be saved. */
@Composable
internal fun PageNowSheet(book: Book, error: String?, onType: () -> Unit, onSave: (String, Boolean) -> Unit, onSame: () -> Unit, onDismiss: () -> Unit) {
    val byPages = (book.pageCount ?: 0) > 0
    var input by rememberSaveable(book.id, stateSaver = TextFieldValue.Saver) {
        // All of it chosen: typing replaces it.
        val text = (if (byPages) book.currentPage else book.progressPercent)?.toString().orEmpty()
        mutableStateOf(TextFieldValue(text, TextRange(0, text.length)))
    }
    val label = if (byPages) "Page now" else "Percent now"
    val save = { onSave(input.text, byPages) }
    // Ready to type, as on the website: a tap to begin would undo the choice of the whole number.
    val focus = remember { FocusRequester() }
    ClubBottomSheet(book.title, onDismiss) {
        // In the sheet, not beside it: the box doesn't exist until the sheet's own window is drawn.
        LaunchedEffect(Unit) { focus.requestFocus() }
        Soft(placeText(book) ?: "No progress yet")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = ClubType.label)
            OutlinedTextField(
                value = input,
                onValueChange = { typed ->
                    if (typed.text.length <= 5 && typed.text.all { it in '0'..'9' }) input = typed
                    onType()
                },
                isError = error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                shape = clubFieldShape,
                colors = with(MaterialTheme.colorScheme) {
                    OutlinedTextFieldDefaults.colors(focusedContainerColor = surfaceContainerLowest, unfocusedContainerColor = surfaceContainerLowest, errorContainerColor = surfaceContainerLowest)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).focusRequester(focus).semantics { contentDescription = label },
            )
            WhatIsWrong(error)
        }
        ButtonPair(Modifier.padding(top = 8.dp)) {
            ClubButton("No change", onSame, half())
            ClubButton("Save", save, half(), primary = true)
        }
    }
}

@Composable
private fun WhatIsWrong(text: String?) {
    if (text != null) Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = ClubType.small)
}

private enum class When(val label: String) { TODAY("Today"), ANOTHER("Another day"), UNKNOWN("Don't know") }

/** "Finished": the day, for [onFinished]: now, that day's midnight, or null when it isn't known. */
@Composable
internal fun WhenFinishedSheet(book: Book, now: () -> Long, onFinished: (Long?) -> Unit, onDismiss: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(When.TODAY) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val today = today()
    val day = picked?.let(LocalDate::parse)
    ClubBottomSheet("When did you finish ${book.title}?", onDismiss) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in When.entries) ClubChip(choice.label, choice == chosen) { chosen = choice; problem = null }
        }
        if (chosen == When.ANOTHER) DayBox("Finished on", day, onClick = { picking = true })
        WhatIsWrong(problem)
        SheetButtons("Finished", true, {
            when {
                chosen == When.TODAY -> onFinished(now())
                chosen == When.UNKNOWN -> onFinished(null)
                day == null -> problem = "Choose the day, or \"Don't know\"."
                day > today -> problem = "That day is still to come."
                else -> onFinished(day.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds())
            }
        }, onDismiss)
    }
    if (picking) DayPicker(day ?: today, 1900..today.year, { picked = it.toString(); problem = null; picking = false }, { picking = false })
}
