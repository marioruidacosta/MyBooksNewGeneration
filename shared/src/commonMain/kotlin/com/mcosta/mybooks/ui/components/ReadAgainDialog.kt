package com.mcosta.mybooks.ui.components

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.ui.formatDate
import com.mcosta.mybooks.ui.look.AlertDialog

/** Asked before a Read [book] goes back to Reading: its finish date goes. */
@Composable
fun ReadAgainDialog(book: Book, onReadAgain: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Read ${book.title} again?") },
        text = { Text(book.dateRead?.let { "Its finish date, ${formatDate(it)}, will be erased." } ?: "Its progress starts again at 0%.") },
        confirmButton = { TextButton(onClick = onReadAgain) { Text("Read again") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}
