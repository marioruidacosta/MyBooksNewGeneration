package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.FIVE_BOOKS
import com.mcosta.mybooks.social.clubReadsText
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MAX_CLUB_READINGS
import com.mcosta.mybooks.social.suggestedText
import com.mcosta.mybooks.social.togetherText
import com.mcosta.mybooks.ui.library.label
import com.mcosta.mybooks.ui.today
import com.mcosta.mybooks.ui.theme.serifFamily

private val blurbType: TextStyle @Composable get() = TextStyle(fontFamily = serifFamily, fontSize = 15.5.sp, lineHeight = 24.sp)

/** One of [club]'s books, by its [id] there: what it is, what the club thinks of it while it is a suggestion, and my library. */
@Composable
internal fun ClubBookDetails(viewModel: ClubViewModel, state: ClubState, club: Club, id: Long, onOpenBook: (Long) -> Unit) {
    val book = club.book(id) ?: return
    val suggestion = club.suggestions.find { it.id == id }
    val enabled = !state.busy
    val note = suggestion?.let { s -> s.by?.let { suggestedText(it, viewModel.me) } }
        ?: club.readings.find { it.id == id }?.let { clubReadsText(it.finishBy, today()) }
        ?: club.earlier.find { it.id == id }?.let { togetherText(it.endedAt) }
    // Who suggested it may take it back, and doesn't vote on it; nor does the organiser, who chooses.
    val theirs = suggestion != null && (club.organiser || suggestion.isBy(viewModel.me))
    ClubBottomSheet(book.title, viewModel::closeSheet, head = { Head(book, note, viewModel::closeSheet) }) {
        book.blurb?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(top = 6.dp), style = blurbType) }
        if (suggestion != null) {
            Part(if (theirs) "What members think" else "Should the club read it?") {
                if (theirs) {
                    Totals(suggestion)
                } else {
                    val line = MaterialTheme.colorScheme.outline
                    VoteButtons(suggestion, enabled, { viewModel.vote(suggestion, it) }, Modifier.clip(clubFieldShape).border(1.dp, line, clubFieldShape), line)
                }
                if (club.organiser) {
                    val full = club.readings.size >= MAX_CLUB_READINGS
                    ClubButton(
                        "Start reading", { viewModel.open(ClubSheet.Start(book, ClubPick.Suggested(id))) }, Modifier.fillMaxWidth().padding(top = 6.dp),
                        enabled && !full, primary = true,
                    )
                    if (full) Soft(FIVE_BOOKS)
                }
            }
        }
        val mine = state.copyOf(id)
        if (mine != null) {
            InMyLibrary(mine) { onOpenBook(mine.id) }
        } else {
            Part("Add to my library") {
                ButtonPair {
                    ClubButton("To read", { viewModel.addBook(id, ReadingStatus.TO_READ) }, half(), enabled, primary = suggestion == null || !club.organiser)
                    ClubButton("To buy", { viewModel.addBook(id, ReadingStatus.WISHLIST) }, half(), enabled)
                }
            }
        }
        state.sheetProblem?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine) }
        if (theirs) {
            TextButton(
                { viewModel.removeSuggestion(id) }, Modifier.fillMaxWidth().heightIn(min = 46.dp), enabled, clubFieldShape,
                ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Remove suggestion", textDecoration = errorLine, style = ClubType.label) }
        }
    }
}

internal fun ClubSuggestion.isBy(me: String?): Boolean = by != null && by.id == me

/** The large cover, with what the book is standing beside its foot. */
@Composable
private fun Head(book: FeedBook, note: String?, onClose: () -> Unit) = Row(verticalAlignment = Alignment.Bottom) {
    ClubCover(book, 116.dp)
    Column(Modifier.weight(1f).padding(start = 16.dp)) {
        Text(book.title, Modifier.semantics { heading() }, style = ClubType.sheet.copy(lineHeight = 27.sp), maxLines = 5, overflow = TextOverflow.Ellipsis)
        if (book.authors.isNotBlank()) Soft(book.authors, Modifier.padding(top = 2.dp), ClubType.body, maxLines = 3)
        Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(2.dp)) {
            book.pages?.let { Soft("$it pages") }
            note?.let { Soft(it) }
        }
    }
    IconButton(onClose, Modifier.align(Alignment.Top).offset(12.dp, (-12).dp)) { Icon(ClubIcons.close, "Close", Modifier.size(20.dp)) }
}

/** A part of the sheet under a line, with its own heading. */
@Composable
private fun Part(title: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
    HorizontalDivider(Modifier.padding(bottom = 6.dp))
    Text(title, Modifier.semantics { heading() }, style = ClubType.strong)
    content()
}

@Composable
private fun InMyLibrary(copy: Book, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(clubFieldShape).background(colors.primaryContainer).padding(12.dp, 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ClubIcons.check, contentDescription = null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
        Text("In your library · ${copy.status.label()}", Modifier.weight(1f), color = colors.onPrimaryContainer, style = ClubType.strong)
        ClubButton("Open", onOpen, small = true, container = colors.background)
    }
}
