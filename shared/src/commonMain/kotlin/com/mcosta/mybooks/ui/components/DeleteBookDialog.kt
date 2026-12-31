package com.mcosta.mybooks.ui.components

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.mcosta.mybooks.ui.look.AlertDialog

/** Asked before a book goes that takes an ebook, bookmarks or highlights with it (`hasReadingData`). */
@Composable
fun DeleteBookDialog(onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete this book?") },
        text = { Text("Its ebook, bookmarks and highlights will be deleted too.") },
        confirmButton = { TextButton(onClick = onDelete) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
