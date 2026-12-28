package com.mcosta.mybooks.ui.detail

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.covers.CoverSuggestion
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.OutlinedCard

/** A cover found for a book without one: its picture, where it comes from and "Use this cover". */
@Composable
internal fun SuggestedCoverCard(suggestion: CoverSuggestion, title: String, authors: String, error: String?, onUse: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(suggestion.url, Modifier.size(width = 64.dp, height = 96.dp), title = title, authors = authors)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Suggested cover", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (suggestion.kind == CoverSuggestion.Kind.READER) "A cover another reader shared" else "A cover from the book catalogues",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onUse) { Text("Use this cover") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
