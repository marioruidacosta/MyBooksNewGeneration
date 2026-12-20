package com.mcosta.mybooks.ui.brainshelf.bridge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.game.BridgeDraft
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.brainshelf.common.PuzzleChrome
import com.mcosta.mybooks.ui.brainshelf.common.politeLive
import com.mcosta.mybooks.ui.brainshelf.common.slideFadeIn

@Composable
fun BridgeScreen(viewModel: BridgeViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val view = state.view
    val draft = state.draft
    if (view == null || draft == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val error = state.error
            if (error != null) ErrorBanner(error, onRetry = viewModel::retry) else CircularProgressIndicator()
        }
        return
    }
    PuzzleChrome(
        attempt = view.attempt,
        kind = Kind.BRIDGE,
        revealAt = Days.revealAt(viewModel.date),
        onHint = viewModel::hint,
        onGiveUp = viewModel::giveUp,
        modifier = modifier.fillMaxSize(),
        busy = state.busy,
        solvedPulse = state.solvedPulse,
        wrongPulse = state.wrongPulse,
        onReload = viewModel::load,
    ) {
        state.error?.let { error ->
            if (error == GameError.InvalidItem) {
                Text("Not a valid item — it didn't count", Modifier.politeLive(), color = MaterialTheme.colorScheme.error)
            } else {
                ErrorBanner(error, onRetry = viewModel::retry)
            }
        }
        Chain(draft, view.public.maxLinks)
        if (view.attempt.status == Status.PLAYING) Entry(state, viewModel)
    }
}

@Composable
private fun ColumnScope.Chain(draft: BridgeDraft, maxLinks: Int) {
    Text("${draft.links} / ${maxLinks} links", style = MaterialTheme.typography.titleMedium)
    WordCard("Start", draft.start)
    // The start is the first word of the draft; the target shows once at the bottom, filled in when reached.
    // Links present when the screen opened (or restored) just appear; only links added later slide in.
    val atStart = remember { draft.words.toMutableSet() }
    atStart.retainAll(draft.words.toSet())
    draft.words.drop(1).filter { it != draft.target }.forEach { word ->
        key(word) { WordCard(null, word, Modifier.slideFadeIn(animate = word !in atStart)) }
    }
    WordCard("Target", draft.target, reached = draft.isComplete)
}

@Composable
private fun WordCard(label: String?, word: String, modifier: Modifier = Modifier, reached: Boolean = false) {
    val colors = if (reached) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    else CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    Card(modifier.fillMaxWidth(), colors = colors) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (label != null) Text(label, style = MaterialTheme.typography.labelMedium)
            Text(word, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun ColumnScope.Entry(state: BridgeUiState, viewModel: BridgeViewModel) {
    state.message?.let { Text(it.text(), Modifier.politeLive(), color = MaterialTheme.colorScheme.error) }
    if (state.needsUndo) Text("No links left. Undo a word to try another way.", style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = state.input,
        onValueChange = viewModel::setInput,
        label = { Text("Next word") },
        singleLine = true,
        readOnly = state.busy,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { viewModel.add() }),
        modifier = Modifier.fillMaxWidth(),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.suggestions.forEach { word ->
            AssistChip(onClick = { viewModel.pickSuggestion(word) }, enabled = state.canEdit, label = { Text(word) })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = viewModel::add, enabled = state.canAdd) { Text("Add") }
        OutlinedButton(onClick = viewModel::undo, enabled = state.canUndo) { Text("Undo") }
    }
}

@Composable
private fun BridgeMessage.text(): String = when (this) {
    is BridgeMessage.NoLink -> "No link between ${from} and ${to} — try another word"
    BridgeMessage.UnknownWord -> "Not in the word list"
    BridgeMessage.CheckFailed -> "Couldn't check that link — try again"
    is BridgeMessage.AlreadyUsed -> "${word} is already in your chain"
    is BridgeMessage.ChainRejected -> when (reason) {
        "too_long" -> "That chain has too many links. Undo a word and try again."
        "broken_link", "unknown_word", "repeated_word" -> "A link in that chain didn't hold. Undo a word and try again."
        else -> "That chain was rejected. Undo a word and try again."
    }
}
