package com.mcosta.mybooks.ui.scan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.components.AddToChoices
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.detail.bookDetails
import com.mcosta.mybooks.ui.look.flushEnd
import com.mcosta.mybooks.ui.look.flushIfFirst

/**
 * A new book found by a scan, to look at before choosing what to do with it: the choices of its row, always in view under
 * the details. Closed without a choice ([onDismiss]), the book keeps waiting in the list.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FoundBookSheet(
    book: Book,
    onShelf: Boolean,
    onAdd: (ReadingStatus) -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BookCover(book.coverUrl, Modifier.width(96.dp).height(144.dp), title = book.title, authors = book.authors)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(book.title, style = MaterialTheme.typography.titleMedium)
                        if (book.authors.isNotBlank()) Text(book.authors, style = MaterialTheme.typography.bodyMedium)
                        bookDetails(book).forEach { (label, value) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(label, Modifier.width(88.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                book.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AddToChoices(onShelf, onAdd = onAdd)
                TextButton(onClick = onSkip, modifier = Modifier.flushIfFirst()) { Text("Skip") }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).flushEnd()) { Text("Close") }
        }
    }
}
