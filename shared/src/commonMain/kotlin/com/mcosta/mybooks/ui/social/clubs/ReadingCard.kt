package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.look.hatch
import com.mcosta.mybooks.data.Look
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mcosta.mybooks.social.NO_COPY
import com.mcosta.mybooks.social.NO_DATE
import com.mcosta.mybooks.social.PRIVATE_BOOK
import com.mcosta.mybooks.social.copyText
import com.mcosta.mybooks.social.daysLeftText
import com.mcosta.mybooks.social.finishText
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.social.model.Reading
import com.mcosta.mybooks.social.notStartedText
import com.mcosta.mybooks.social.pinPlaces
import com.mcosta.mybooks.social.progressText
import com.mcosta.mybooks.social.startedText
import com.mcosta.mybooks.ui.today

private class Reader(val person: Person, val name: String, val mine: Boolean, val progress: ClubProgress)

/**
 * One book the club is reading: its date, my copy, and where everyone is. [members] are those who joined, [me] is my id
 * and [copyTitle] the title of my linked copy, when this device has it. [alone]: it is the only book being read, so
 * everyone's list starts open. [problem] is why linking my copy failed. [onEdit] is null for a member who isn't the
 * organiser. [onOpen] shows the book's details.
 */
@Composable
internal fun ReadingCard(
    reading: Reading, members: List<ClubMember>, me: String?, copyTitle: String?, alone: Boolean, enabled: Boolean, problem: String?,
    onOpen: () -> Unit, onEdit: (() -> Unit)?, onAdd: () -> Unit, onChooseCopy: () -> Unit, onShow: (Boolean) -> Unit, modifier: Modifier = Modifier,
) = ClubCard(modifier) {
    var asked by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val open = asked ?: alone
    val title = reading.book.title
    val readers = members.map { member ->
        val mine = member.person.id == me
        Reader(member.person, if (mine) "You" else member.person.displayName, mine, reading.progress[member.person.id] ?: ClubProgress(ProgressKind.UNOPENED))
    }.sortedByDescending { it.mine }
    Column {
        Row(Modifier.clickable(onClickLabel = "Show details", role = Role.Button, onClick = onOpen).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            ClubCover(reading.book, 116.dp)
            About(reading, copyText(title, copyTitle), enabled, onChooseCopy)
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (reading.copy == null) {
                ClubNote {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(NO_COPY, style = ClubType.body)
                        ButtonPair {
                            ClubButton("Add to my library", onAdd, half(), enabled, primary = true)
                            ClubButton("Choose my copy", onChooseCopy, half(), enabled)
                        }
                    }
                }
            }
            if (reading.excluded) {
                ClubNote {
                    Column {
                        if (!reading.shown) Text(PRIVATE_BOOK, style = ClubType.body)
                        ClubLink(if (reading.shown) "Hide my progress" else "Show my progress", { onShow(!reading.shown) }, enabled = enabled)
                    }
                }
            }
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine) }
            Column {
                Text("Where everyone is", Modifier.semantics { heading() }, style = ClubType.part)
                Track(readers)
                if (open) {
                    Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) { for (reader in readers) ReaderRow(reader) }
                } else {
                    val waiting = readers.filter { it.progress.kind == ProgressKind.UNOPENED || it.progress.kind == ProgressKind.NOT_STARTED }
                    Soft(notStartedText(waiting.map { it.name }, readers.size).orEmpty(), Modifier.padding(top = 8.dp, bottom = 12.dp))
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.height(IntrinsicSize.Min)) {
            FootButton(if (open) "Hide list" else "Show everyone", title, ClubIcons.people) { asked = !open }
            if (onEdit != null) {
                VerticalDivider()
                FootButton("Edit reading", title, ClubIcons.pen, enabled, onEdit)
            }
        }
    }
}

/** The title, the date to finish by and which copy is mine, beside the cover. */
@Composable
private fun RowScope.About(reading: Reading, myCopy: String?, enabled: Boolean, onChooseCopy: () -> Unit) = Column(Modifier.weight(1f)) {
    val book = reading.book
    Text(book.title, Modifier.semantics { heading() }, style = ClubType.book, maxLines = 4, overflow = TextOverflow.Ellipsis)
    if (book.authors.isNotBlank()) Soft(book.authors, Modifier.padding(top = 2.dp), maxLines = 3)
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(ClubIcons.calendar, contentDescription = null, Modifier.padding(top = 1.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column {
            val today = today()
            val finishBy = reading.finishBy
            Text(finishBy?.let { finishText(it, today) } ?: NO_DATE, style = ClubType.strong)
            Soft(finishBy?.let { daysLeftText(it, today) } ?: startedText(reading.startedAt, today))
        }
    }
    if (reading.copy != null) {
        Column(Modifier.padding(top = 10.dp)) {
            if (myCopy != null) Text(myCopy, style = ClubType.small)
            ClubLink("Change copy", onChooseCopy, Modifier.named("Change copy of ${book.title}"), enabled)
        }
    }
}

/** A line from the first page to the end, with the picture of each member whose place is known. */
@Composable
private fun Track(readers: List<Reader>) {
    val placed = readers.filter { it.progress.percent != null }.sortedBy { it.progress.percent }
    val places = pinPlaces(placed.map { it.progress.percent!! })
    val mine = placed.indexOfFirst { it.mine }.takeIf { it >= 0 }?.let { places[it] / 100f }
    val colors = MaterialTheme.colorScheme
    val line = colors.onSurface.copy(alpha = 0.17f)
    val style = LocalLookStyle.current
    val read = style?.progress ?: colors.primary
    val said = placed.joinToString(", ") { "${it.name}: ${progressText(it.progress)}" }
    Box(
        Modifier.fillMaxWidth().height(62.dp).drawBehind {
            val top = Offset(0f, 50.dp.toPx())
            val round = CornerRadius(3.dp.toPx())
            if (style?.look == Look.INK) {
                hatch(top, Size(size.width, 6.dp.toPx()))
                drawRect(Color.Black, top, Size(size.width, 6.dp.toPx()), style = Stroke(1.dp.toPx()))
            } else drawRoundRect(line, top, Size(size.width, 6.dp.toPx()), round)
            // A picture's middle is on its place: the first and the last stand wholly on the line.
            val pin = 32.dp.toPx()
            if (mine != null) drawRoundRect(read, top, Size(pin / 2 + (size.width - pin) * mine, 6.dp.toPx()), round)
        }.clearAndSetSemantics {
            if (said.isNotEmpty()) {
                contentDescription = said
                role = Role.Image
            }
        },
    ) {
        placed.forEachIndexed { i, reader ->
            val stem = if (reader.mine) colors.primary else colors.outline
            val around = Modifier.ringed(colors.surfaceContainerLow, 2.dp)
            Box(Modifier.align(BiasAbsoluteAlignment(places[i] / 50f - 1, -1f)).zIndex(if (reader.mine) 1f else 0f).padding(top = 10.dp)) {
                Box(Modifier.offset(15.dp, 32.dp).size(2.dp, 10.dp).background(stem))
                Face(reader.person, 32.dp, if (reader.mine) Modifier.ringed(colors.primary, 2.dp, gap = 2.dp).then(around) else around)
            }
        }
    }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
        for (end in listOf("First page", "The end")) Soft(end, style = ClubType.tiny)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderRow(reader: Reader) = Row(
    Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Face(reader.person, 28.dp)
    // The progress goes below a name that needs the whole line.
    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(reader.name, Modifier.padding(end = 10.dp), style = ClubType.strong)
        Soft(progressText(reader.progress))
    }
}

/** One of the buttons at the foot of the card of [title], as wide as the others. */
@Composable
private fun RowScope.FootButton(text: String, title: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) = Row(
    Modifier.weight(1f).fillMaxHeight().heightIn(min = 50.dp).clickable(enabled, role = Role.Button, onClick = onClick)
        .named("$text, $title").alpha(if (enabled) 1f else 0.5f).padding(4.dp),
    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, contentDescription = null, Modifier.padding(end = 8.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
    Text(text, color = MaterialTheme.colorScheme.primary, style = ClubType.label)
}
