package com.mcosta.mybooks.ui.brainshelf.firstline

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.mcosta.mybooks.ui.brainshelf.common.rememberInfinite
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.deep
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import com.mcosta.mybooks.ui.brainshelf.arcade.tileBottom
import com.mcosta.mybooks.ui.brainshelf.arcade.tileTop
import com.mcosta.mybooks.ui.brainshelf.arcade.livesFor
import com.mcosta.mybooks.ui.brainshelf.arcade.potFor
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.BookChoice
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.brainshelf.common.PuzzleChrome
import com.mcosta.mybooks.ui.brainshelf.common.politeLive
import com.mcosta.mybooks.ui.look.AlertDialog

@Composable
fun FirstLineScreen(viewModel: FirstLineViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val puzzle = state.puzzle
    if (puzzle == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val error = state.error
            if (error != null) ErrorBanner(error, onRetry = viewModel::retry) else CircularProgressIndicator()
        }
        return
    }
    PuzzleChrome(
        attempt = puzzle.attempt,
        kind = Kind.FIRST_LINE,
        revealAt = Days.revealAt(viewModel.date),
        onHint = viewModel::hint,
        onGiveUp = viewModel::giveUp,
        modifier = modifier.fillMaxSize(),
        busy = state.busy,
        solvedPulse = state.solvedPulse,
        wrongPulse = state.wrongPulse,
        onReload = viewModel::load,
        lives = livesFor(puzzle),
        pot = potFor(puzzle),
    ) {
        state.error?.let { ErrorBanner(it, onRetry = viewModel::retry) }
        // Once the answer shows, its full opening replaces the cut quote.
        if (puzzle.attempt.explanation == null) QuoteCard(puzzle.public.text)
        Clues(puzzle.attempt.clues.orEmpty())
        WrongGuesses(state.wrongGuesses, puzzle.public.choices)
        if (state.playing) Search(state, viewModel)
    }
}

@Composable
private fun QuoteCard(text: String) {
    val p = LocalBrainshelfPalette.current
    val kind = Kind.FIRST_LINE
    val colors = if (p.solidTiles) listOf(p.tileTop(kind), p.tileBottom(kind)) else listOf(Color(0xFF2B55C9), kind.deep)
    val shine = rememberInfinite(3200)
    Text(
        text,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(colors))
            .drawWithContent {
                drawContent()
                val x = shine() * size.width * 2f - size.width / 2f
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent), Offset(x - 120f, 0f), Offset(x + 120f, size.height)))
            }
            .padding(20.dp),
        color = p.tileInk,
        style = MaterialTheme.typography.headlineSmall,
        fontStyle = FontStyle.Italic,
    )
}

@Composable
private fun Clues(clues: List<String>) {
    if (clues.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.politeLive()) {
        val p = LocalBrainshelfPalette.current
        clues.forEach {
            Text(it, Modifier.clip(RoundedCornerShape(50)).background(p.goldFill).padding(horizontal = 12.dp, vertical = 6.dp), color = p.onGold, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun WrongGuesses(ids: List<String>, choices: List<BookChoice>) {
    if (ids.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Not these", color = LocalBrainshelfPalette.current.inkSoft, style = MaterialTheme.typography.labelMedium)
        ids.forEach { id ->
            val title = choices.firstOrNull { it.id == id }?.title ?: "Unknown book"
            val description = "${title}, wrong guess"
            Text(
                title,
                Modifier.semantics { contentDescription = description },
                textDecoration = TextDecoration.LineThrough,
                color = LocalBrainshelfPalette.current.inkSoft,
            )
        }
    }
}

@Composable
private fun ColumnScope.Search(state: FirstLineUiState, viewModel: FirstLineViewModel) {
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    Text(
        "${state.guessesLeft} of ${FIRST_LINE_GUESSES} left",
        Modifier.politeLive(),
        style = MaterialTheme.typography.titleMedium,
    )
    OutlinedTextField(
        value = state.query,
        onValueChange = viewModel::query,
        label = { Text("Search by title or author") },
        singleLine = true,
        readOnly = state.busy,
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.query.isNotBlank() && state.results.isEmpty()) {
        Text("No matching book. Check the spelling, or try the author.", style = MaterialTheme.typography.bodyMedium)
    }
    state.results.forEach { book ->
        Column(
            Modifier.fillMaxWidth()
                .clickable(enabled = state.canGuess, role = Role.Button) { pending = book.id }
                .padding(vertical = 8.dp),
        ) {
            Text(book.title, style = MaterialTheme.typography.titleMedium)
            Text(book.author, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val book = state.puzzle?.public?.choices?.firstOrNull { it.id == pending }
    if (book != null) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Guess ${book.title}?") },
            text = { Text(book.author) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    viewModel.guess(book)
                }) { Text("Guess") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
}
