package com.mcosta.mybooks.ui.brainshelf.glyph

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.Explanation
import com.mcosta.mybooks.brainshelf.GlyphExample
import com.mcosta.mybooks.brainshelf.Hint
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.brainshelf.common.GlyphView
import com.mcosta.mybooks.ui.brainshelf.common.PuzzleChrome
import com.mcosta.mybooks.ui.brainshelf.common.StableIds
import com.mcosta.mybooks.ui.brainshelf.common.flipIn
import com.mcosta.mybooks.ui.brainshelf.common.politeLive

@Composable
fun GlyphScreen(viewModel: GlyphViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val view = state.view
    if (view == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val error = state.error
            if (error != null) ErrorBanner(error, onRetry = viewModel::retry) else CircularProgressIndicator()
        }
        return
    }
    val playing = view.attempt.status == Status.PLAYING
    PuzzleChrome(
        attempt = view.attempt,
        kind = Kind.GLYPH,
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
        Text("Examples", style = MaterialTheme.typography.titleMedium)
        view.public.examples.forEach { ExampleRow(it) }
        Text("Translate this", style = MaterialTheme.typography.titleMedium)
        GlyphRow(view.public.target)
        (view.attempt.hint as? Hint.GlyphHint)?.let { hint ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphView(hint.glyph, 40.dp, MaterialTheme.colorScheme.primary)
                Text("= ${hint.meaning}")
            }
        }
        if (playing) {
            Answer(state, viewModel)
            Text("Words", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                view.public.tiles.forEach { tile ->
                    AssistChip(onClick = { viewModel.addTile(tile) }, label = { Text(tile) })
                }
            }
            Button(onClick = viewModel::check, enabled = state.canCheck) { Text("Check") }
        } else {
            Dictionary(view.attempt.explanation)
        }
    }
}

@Composable
private fun ColumnScope.Answer(state: GlyphUiState, viewModel: GlyphViewModel) {
    Text("Your translation", style = MaterialTheme.typography.titleMedium)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.answer.isEmpty()) Text("Tap words below to build it", style = MaterialTheme.typography.bodyMedium)
        val ids = remember { StableIds() }
        val chipIds = ids.update(state.answer)
        state.answer.forEachIndexed { index, word ->
            key(chipIds[index]) {
                AssistChip(
                    onClick = { viewModel.removeAt(index) },
                    label = { Text(word) },
                    modifier = Modifier.flipIn(animate = chipIds[index] >= ids.initialCount),
                )
            }
        }
    }
    if (state.lastWrong) {
        Text("Not quite — ${state.triesLeft} of ${MAX_WRONG_TRIES} tries left", Modifier.politeLive(), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ColumnScope.Dictionary(explanation: Explanation?) {
    val glyph = explanation as? Explanation.Glyph ?: return
    Text("The dictionary", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        glyph.dictionary.forEach { (word, shape) ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphView(shape, 36.dp, MaterialTheme.colorScheme.onSurface)
                Text(word)
            }
        }
    }
}

@Composable
private fun ExampleRow(example: GlyphExample) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        GlyphRow(example.glyphs)
        Text(example.english.joinToString(" "), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun GlyphRow(glyphs: List<Int>) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        glyphs.forEach { GlyphView(it, 44.dp, MaterialTheme.colorScheme.onSurface) }
    }
}
