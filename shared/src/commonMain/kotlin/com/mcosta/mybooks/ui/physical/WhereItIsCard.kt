package com.mcosta.mybooks.ui.physical

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.physical.Bookcase
import com.mcosta.mybooks.physical.findShelf
import com.mcosta.mybooks.ui.detail.SectionCard
import com.mcosta.mybooks.ui.library.lentText

/** 1st, 2nd, 3rd, 4th, 11th, 21st… */
fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
        1 -> "st"
        2 -> "nd"
        3 -> "rd"
        else -> "th"
    }
    return "$n$suffix"
}

/**
 * Where to go to find this book: a paper book's place ([shelf]) or an ebook's file ([ebookOptions]), and the choice
 * between the two (its sides null where a book can't be changed). A To buy book has no place; only an ebook file of it on
 * this phone ([fileHere]) shows.
 */
@Composable
fun WhereItIsCard(
    book: Book,
    ebook: Boolean,
    fileHere: Boolean,
    /** Where a paper book is ([ShelfPlaceOf]); null without a physical library. */
    shelf: (@Composable () -> Unit)? = null,
    /** An ebook's file (`EbookOptions`); null where there is no reader. */
    ebookOptions: (@Composable () -> Unit)? = null,
    onPaper: (() -> Unit)? = null,
    onEbook: (() -> Unit)? = null,
) {
    val toBuy = book.status == ReadingStatus.WISHLIST
    if (toBuy && (!fileHere || ebookOptions == null)) return
    val choice = !toBuy && onPaper != null && onEbook != null
    val content = if (ebook || toBuy) ebookOptions else shelf
    if (!choice && content == null) return
    var asking by remember { mutableStateOf(false) }
    SectionCard("Where it is") {
        if (choice) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !ebook, onClick = { if (ebook) asking = true },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("Paper") }
                SegmentedButton(
                    selected = ebook, onClick = { if (!ebook) onEbook?.invoke() },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Ebook") }
            }
        }
        content?.invoke()
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Change to Paper?") },
            text = { Text("Any ebook file of this book is removed from all your devices, with your place and bookmarks. Quotes stay.") },
            confirmButton = { TextButton(onClick = { asking = false; onPaper?.invoke() }) { Text("Change to Paper") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}

/** A paper book's place on the shelves, and the way to put it there. */
@Composable
fun ShelfPlaceOf(
    book: Book,
    bookcases: List<Bookcase>,
    booksOn: (String) -> List<Book>,
    onChoose: (shelfId: String) -> Unit,
    onTakeOff: () -> Unit,
    onOpenShelf: (String) -> Unit,
    onAddBookcase: () -> Unit,
) {
    var choosing by remember { mutableStateOf(false) }
    val place = bookcases.findShelf(book.shelfId)
    when {
        place != null -> {
            Text(
                place.location,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clickable { onOpenShelf(place.shelfId) },
            )
            if (book.shelfPosition != null) {
                val index = booksOn(place.shelfId).indexOfFirst { it.id == book.id }
                if (index >= 0) Text("${ordinal(index + 1)} from the left", style = MaterialTheme.typography.bodyMedium)
            }
            book.lentTo?.let { Text(lentText(it, book.lentOn), style = MaterialTheme.typography.bodyMedium) }
            BookcaseDrawing(
                place.bookcase, booksOn, Modifier.fillMaxWidth(),
                shelfHeight = 32.dp, highlightShelf = place.shelfId, highlightBook = book.id,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { choosing = true }) { Text("Move") }
                TextButton(onClick = onTakeOff) { Text("Take off the shelf") }
            }
        }
        bookcases.isEmpty() -> OutlinedButton(onClick = onAddBookcase) { Text("Add a bookcase") }
        else -> OutlinedButton(onClick = { choosing = true }) { Text("Put on a shelf") }
    }
    if (choosing) {
        ShelfPickerDialog(
            bookcases, place?.shelfId,
            onPick = { choosing = false; onChoose(it) },
            onDismiss = { choosing = false },
        )
    }
}
