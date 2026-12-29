package com.mcosta.mybooks.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.UP_NEXT_PLACES
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ShelfIdea
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.look.SectionName
import com.mcosta.mybooks.ui.look.coverShadow
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.flushEnd
import com.mcosta.mybooks.ui.look.ledge
import com.mcosta.mybooks.ui.look.sectionCard
import com.mcosta.mybooks.ui.look.sectionsAreCards
import com.mcosta.mybooks.ui.social.clubs.AddRow
import com.mcosta.mybooks.ui.social.clubs.BookPicker
import com.mcosta.mybooks.ui.social.clubs.ClubBottomSheet
import com.mcosta.mybooks.ui.social.clubs.ClubButton
import com.mcosta.mybooks.ui.social.clubs.ClubCover
import com.mcosta.mybooks.ui.social.clubs.ClubIcons
import com.mcosta.mybooks.ui.social.clubs.ClubType
import com.mcosta.mybooks.ui.social.clubs.SheetBook
import com.mcosta.mybooks.ui.social.clubs.Soft
import com.mcosta.mybooks.ui.social.clubs.dashed
import com.mcosta.mybooks.ui.social.clubs.named
import com.mcosta.mybooks.ui.theme.LocalLookStyle

/** On a wide screen the covers stay the size of covers. */
private val WIDEST = 560.dp

private val Book.cover get() = CoverBook(title, authors, coverUrl)

/** The sheet open over Home about Up next. */
internal enum class NextSheet { BOOK, EDIT, CHOOSE, CHOOSE_MORE }

/** The books to read next, in the order chosen, and the places still free. */
@Composable
internal fun UpNextSection(chosen: List<Book>, canChoose: Boolean, onBook: (Book) -> Unit, onEdit: () -> Unit, onChoose: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Row(
        Modifier.widthIn(max = WIDEST).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (chosen.isEmpty()) 16.dp else 4.dp),
        verticalAlignment = if (sectionsAreCards) Alignment.Bottom else Alignment.CenterVertically,
    ) {
        SectionName("Up next", sectionHeading, Modifier.padding(bottom = if (chosen.isEmpty() && !sectionsAreCards) 8.dp else 0.dp))
        Spacer(Modifier.weight(1f))
        if (chosen.isNotEmpty()) {
            Box(Modifier.sizeIn(48.dp, 48.dp).clickable(role = Role.Button, onClick = onEdit).named("Edit Up next"), Alignment.CenterEnd) {
                Text("Edit", color = MaterialTheme.colorScheme.primary, style = ClubType.label)
            }
        }
    }
    val back = when (LocalLookStyle.current?.look) {
        Look.CARD_CATALOGUE -> Modifier.padding(horizontal = 16.dp).sectionCard().padding(14.dp)
        // The covers stand on the shelf; its edge and shadow are below them.
        Look.READING_ROOM -> Modifier.padding(bottom = 28.dp).drawBehind { ledge(Offset(0f, size.height), size.width) }.padding(horizontal = 16.dp)
        else -> Modifier.padding(horizontal = 16.dp)
    }
    Row(Modifier.widthIn(max = WIDEST).then(back).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (sectionsAreCards) 8.dp else 10.dp)) {
        val place = Modifier.weight(1f).aspectRatio(2f / 3f)
        for (book in chosen) key(book.id) {
            Surface(onClick = { onBook(book) }, modifier = place.named(book.title).coverShadow(3.dp), shape = coverShape()) {
                BookCover(book.coverUrl, Modifier.fillMaxSize(), title = book.title, authors = book.authors)
            }
        }
        for (at in chosen.size + 1..UP_NEXT_PLACES) {
            if (canChoose) {
                Box(place.dashed(MaterialTheme.colorScheme.outline, 4.dp).clickable(role = Role.Button, onClick = onChoose).named("Choose a book for place $at"), Alignment.Center) {
                    Icon(ClubIcons.plus, contentDescription = null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                Spacer(place)
            }
        }
    }
}

/** Books of To read worth a place in Up next: each with its reason in words, and one button. */
@Composable
internal fun ShelfIdeas(ideas: List<ShelfIdea>, onOpen: (Book) -> Unit, onAdd: (Book) -> Unit) = Column(Modifier.widthIn(max = WIDEST).fillMaxWidth()) {
    SectionTitle("Ideas from your shelves")
    val cards = sectionsAreCards
    Column(Modifier.padding(horizontal = 16.dp).sectionCard().padding(horizontal = if (cards) 14.dp else 0.dp, vertical = if (cards) 4.dp else 0.dp)) {
        ideas.forEachIndexed { at, (book, reason) ->
            if (at > 0 || !cards) HorizontalDivider()
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clickable(role = Role.Button, onClick = { onOpen(book) }),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    ClubCover(book.cover, 46.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(book.title, style = ClubType.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Soft(reason)
                    }
                }
                ClubButton("Add", { onAdd(book) }, Modifier.named("Add ${book.title} to Up next"), small = true)
            }
        }
    }
}

/** Whatever is open over Home about Up next: the [tapped] book, the order, or the books to choose from. */
@Composable
internal fun NextSheets(
    sheet: NextSheet, tapped: Book?, chosen: List<Book>, canChoose: Boolean, viewModel: HomeViewModel,
    onOpen: (NextSheet?) -> Unit, onStart: (Book) -> Unit, onOpenBook: (Long) -> Unit,
) = when (sheet) {
    NextSheet.BOOK -> if (tapped != null) {
        BookSheet(
            tapped, onStart = { onOpen(null); onStart(tapped) }, onOpenBook = { onOpen(null); onOpenBook(tapped.id) },
            onRemove = { onOpen(null); viewModel.removeFromUpNext(tapped.id) }, onDismiss = { onOpen(null) },
        )
    } else Unit
    NextSheet.EDIT -> EditUpNextSheet(
        chosen, onMove = { book, by -> viewModel.moveInUpNext(book.id, by) }, onRemove = { viewModel.removeFromUpNext(it.id) },
        onChoose = if (canChoose) ({ onOpen(NextSheet.CHOOSE_MORE) }) else null, onDismiss = { onOpen(null) },
    )
    NextSheet.CHOOSE, NextSheet.CHOOSE_MORE -> {
        val back = { onOpen(if (sheet == NextSheet.CHOOSE_MORE) NextSheet.EDIT else null) }
        key("choose") {
            ClubBottomSheet("Choose from To read", back, scrolls = true) {
                BookPicker(
                    viewModel::toChoose, onPick = { _, id -> id?.let(viewModel::addToUpNext); back() },
                    none = "Nothing left in To read.", noMatch = "No book matches.", listModifier = Modifier.weight(1f, fill = false),
                )
                ClubButton("Cancel", back, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun BookSheet(book: Book, onStart: () -> Unit, onOpenBook: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val pages = book.pageCount?.takeIf { it > 0 }?.let { "$it pages" }
    ClubBottomSheet(book.title, onDismiss, head = { SheetBook(book.cover, 84.dp, listOfNotNull(book.authors.ifBlank { null }, pages).joinToString(", ")) }) {
        ClubButton("Start reading", onStart, Modifier.fillMaxWidth().padding(top = 6.dp), primary = true)
        Column {
            HorizontalDivider()
            Choice("Open the book's page", onOpenBook)
            HorizontalDivider()
            Choice("Remove from Up next", onRemove)
        }
    }
}

@Composable
private fun Choice(text: String, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(2.dp, 12.dp), Alignment.CenterStart) {
        Text(text, style = ClubType.strong)
    }

/** The order, by hand. [onChoose] is left out when no place is free, or nothing is left in To read. */
@Composable
private fun EditUpNextSheet(chosen: List<Book>, onMove: (Book, Int) -> Unit, onRemove: (Book) -> Unit, onChoose: (() -> Unit)?, onDismiss: () -> Unit) =
    ClubBottomSheet("Up next", onDismiss) {
        Soft("${chosen.size} of $UP_NEXT_PLACES books")
        BoxWithConstraints {
            // On a very narrow screen, or with very large text, the buttons go under the title.
            val narrow = maxWidth < 312.dp * LocalDensity.current.fontScale
            Column {
                chosen.forEachIndexed { at, book ->
                    key(book.id) {
                        val buttons = @Composable {
                            Row(Modifier.flushEnd()) {
                                ListButton(ClubIcons.up, "Move ${book.title} up", at > 0) { onMove(book, -1) }
                                ListButton(ClubIcons.down, "Move ${book.title} down", at < chosen.lastIndex) { onMove(book, 1) }
                                ListButton(ClubIcons.close, "Remove ${book.title}", true) { onRemove(book) }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            ClubCover(book.cover, 46.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    book.title, Modifier.semantics { contentDescription = "${book.title}, ${at + 1} of ${chosen.size}" },
                                    style = ClubType.body, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                )
                                if (narrow) buttons()
                            }
                            if (!narrow) buttons()
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
        if (onChoose != null) AddRow("Choose from To read", onClick = onChoose)
        ClubButton("Done", onDismiss, Modifier.fillMaxWidth().padding(top = 4.dp), primary = true)
    }

/** In Ink, where nothing is grey, an arrow with nowhere to go isn't drawn. */
@Composable
private fun ListButton(icon: ImageVector, name: String, enabled: Boolean, onClick: () -> Unit) {
    val hidden = !enabled && LocalLookStyle.current?.look == Look.INK
    IconButton(onClick, Modifier.alpha(if (hidden) 0f else 1f), enabled, IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)) {
        Icon(icon, name, Modifier.size(20.dp))
    }
}
