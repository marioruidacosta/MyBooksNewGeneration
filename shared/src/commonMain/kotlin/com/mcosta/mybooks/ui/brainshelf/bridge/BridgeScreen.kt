package com.mcosta.mybooks.ui.brainshelf.bridge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.mcosta.mybooks.ui.brainshelf.common.rememberInfinite
import kotlin.math.PI
import kotlin.math.sin
import com.mcosta.mybooks.ui.brainshelf.arcade.Button3D
import com.mcosta.mybooks.ui.brainshelf.arcade.DarkInk
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.RightColor
import com.mcosta.mybooks.ui.brainshelf.arcade.dashedBorder
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import com.mcosta.mybooks.ui.brainshelf.arcade.livesFor
import com.mcosta.mybooks.ui.brainshelf.arcade.potFor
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
        lives = livesFor(view),
        pot = potFor(view),
    ) {
        state.error?.let { error ->
            if (error == GameError.InvalidItem) {
                Text("Not a valid item — it didn't count", Modifier.politeLive(), color = MaterialTheme.colorScheme.error)
            } else {
                ErrorBanner(error, onRetry = viewModel::retry)
            }
        }
        if (view.attempt.status == Status.PLAYING) {
            Text("${(view.public.maxLinks - draft.links).coerceAtLeast(0)} links left for full points", color = LocalBrainshelfPalette.current.inkSoft)
        }
        Chain(draft, view.public.maxLinks, playing = view.attempt.status == Status.PLAYING)
        if (view.attempt.status == Status.PLAYING) Entry(state, viewModel)
    }
}

@Composable
private fun ColumnScope.Chain(draft: BridgeDraft, maxLinks: Int, playing: Boolean) {
    Text("${draft.links} / ${maxLinks} links", style = MaterialTheme.typography.titleMedium)
    WordCard("Start", draft.start)
    // The start is the first word of the draft; the target shows once at the bottom, filled in when reached.
    // Links present when the screen opened (or restored) just appear; only links added later slide in.
    val atStart = remember { draft.words.toMutableSet() }
    atStart.retainAll(draft.words.toSet())
    draft.words.drop(1).filter { it != draft.target }.forEach { word ->
        key(word) { WordCard(null, word, Modifier.slideFadeIn(animate = word !in atStart)) }
    }
    if (playing && !draft.isComplete) Gap()
    WordCard("Target", draft.target, reached = draft.isComplete)
}

@Composable
private fun WordCard(label: String?, word: String, modifier: Modifier = Modifier, reached: Boolean = false) {
    val p = LocalBrainshelfPalette.current
    val ink = if (reached) DarkInk else p.ink
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (reached) RightColor else p.surface)
            .border(1.dp, if (reached) RightColor else p.line, RoundedCornerShape(14.dp)).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label != null) Text(label, color = if (reached) DarkInk else p.inkSoft, style = MaterialTheme.typography.labelMedium)
        Text(word, color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
    }
}

/** The open gap before the target: a dashed circle that breathes. Drawn only. */
@Composable
private fun ColumnScope.Gap() {
    val p = LocalBrainshelfPalette.current
    val phase = rememberInfinite(1600)
    Box(
        Modifier.align(Alignment.CenterHorizontally).size(32.dp)
            .graphicsLayer { val s = 1f + 0.12f * sin(phase() * 2f * PI.toFloat()); scaleX = s; scaleY = s }
            .dashedBorder(Kind.BRIDGE.game, radius = 16.dp)
            .clearAndSetSemantics {},
    )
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
        val p = LocalBrainshelfPalette.current
        Button3D("Add", viewModel::add, p.accent, p.onAccent, enabled = state.canAdd)
        Button3D("Undo", viewModel::undo, p.surfaceStrong, p.ink, enabled = state.canUndo)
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
