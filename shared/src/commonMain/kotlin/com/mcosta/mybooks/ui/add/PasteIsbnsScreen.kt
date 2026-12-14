package com.mcosta.mybooks.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.ui.components.AddToChoices

private const val UNREACHED = "Not found. A source couldn't be reached. Try again later."

/** What a pasted line came to, in the website's words. */
internal fun PasteState.text(): String = when (this) {
    PasteState.WAITING -> "Waiting…"
    PasteState.LOOKING -> "Looking…"
    PasteState.FOUND -> "Found"
    PasteState.IN_LIBRARY -> "Already in your library"
    PasteState.NOT_FOUND -> "Not found"
    PasteState.UNREACHED -> UNREACHED
    PasteState.INVALID -> "Not a valid ISBN"
    PasteState.ADDED -> "Added"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PasteIsbnsScreen(viewModel: PasteIsbnsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paste ISBNs") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Done") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.text,
                onValueChange = viewModel::textChanged,
                label = { Text("ISBNs, one per line") },
                minLines = 6,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = viewModel::lookUp, enabled = !state.busy && !state.adding && state.text.isNotBlank()) { Text("Look up") }
            for (line in state.lines) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val book = line.book
                    Text(
                        if (book != null) "${book.title} (${line.raw})" else line.raw,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(line.state.text(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                }
            }
            val toAdd = state.toAdd.size
            if (toAdd > 0 && !state.busy) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(if (toAdd == 1) "Add 1 book to:" else "Add $toAdd books to:", style = MaterialTheme.typography.labelLarge)
                    AddToChoices(onShelf = false, enabled = !state.adding, onAdd = viewModel::addAll)
                }
            }
            state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
