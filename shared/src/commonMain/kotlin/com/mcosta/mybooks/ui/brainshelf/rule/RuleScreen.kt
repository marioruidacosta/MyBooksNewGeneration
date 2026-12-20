package com.mcosta.mybooks.ui.brainshelf.rule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.Explanation
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.RuleTest
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.brainshelf.GameError
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.brainshelf.common.PuzzleChrome
import com.mcosta.mybooks.ui.brainshelf.common.politeLive

@Composable
fun RuleScreen(viewModel: RuleViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val view = state.view
    if (view == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val error = state.error
            if (error != null) ErrorBanner(error, onRetry = viewModel::retry) else CircularProgressIndicator()
        }
        return
    }
    PuzzleChrome(
        attempt = view.attempt,
        kind = Kind.SECRET_RULE,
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
        Examples(view.public.examples)
        if (view.attempt.status == Status.PLAYING) {
            if (state.classifying) Classify(view, state, viewModel) else Testing(view, state, viewModel)
        } else {
            Tests(view.attempt.tests.orEmpty())
            CorrectAnswers(view)
        }
    }
}

@Composable
private fun ColumnScope.Examples(examples: List<RuleTest>) {
    Text("Examples", style = MaterialTheme.typography.titleMedium)
    examples.forEach { ItemLine(it.fits, it.item) }
}

@Composable
private fun ColumnScope.Testing(view: PuzzleView.SecretRule, state: RuleUiState, viewModel: RuleViewModel) {
    val number = view.public.domain == "number"
    OutlinedTextField(
        value = state.itemDraft,
        onValueChange = viewModel::setItem,
        label = { Text("Test an item") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = viewModel::test, enabled = state.canTest) { Text("Test") }
    if (!state.testsLeft) Text("No tests left. Choose I know it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Tests(view.attempt.tests.orEmpty())
    OutlinedButton(onClick = { viewModel.setClassifying(true) }) { Text("I know it") }
}

@Composable
private fun ColumnScope.Tests(tests: List<RuleTest>) {
    Text(if (tests.size == 1) "1 test" else "${tests.size} tests", style = MaterialTheme.typography.titleMedium)
    tests.forEach { ItemLine(it.fits, it.item) }
}

@Composable
private fun ColumnScope.Classify(view: PuzzleView.SecretRule, state: RuleUiState, viewModel: RuleViewModel) {
    Text("Which of these fit the rule?", style = MaterialTheme.typography.titleMedium)
    view.public.checkItems.forEachIndexed { index, item ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val answer = state.answers.getOrNull(index)
                FilterChip(
                    selected = answer == true,
                    onClick = { viewModel.setAnswer(index, true) },
                    label = { Text("Fits") },
                )
                FilterChip(
                    selected = answer == false,
                    onClick = { viewModel.setAnswer(index, false) },
                    label = { Text("Doesn't fit") },
                )
            }
        }
    }
    Button(onClick = viewModel::classify, enabled = state.canSubmit) { Text("Submit answers") }
    TextButton(onClick = { viewModel.setClassifying(false) }) { Text("Back to testing") }
}

/** After the game: the check items with the right answer, when the server sent the explanation. */
@Composable
private fun ColumnScope.CorrectAnswers(view: PuzzleView.SecretRule) {
    val answers = (view.attempt.explanation as? Explanation.Rule)?.answers ?: return
    Text("Correct answers", style = MaterialTheme.typography.titleMedium)
    view.public.checkItems.zip(answers).forEach { (item, fits) -> ItemLine(fits, item) }
}

/** A mark and an item; the mark is decoration, so TalkBack reads "apple fits" instead of "check mark apple". */
@Composable
private fun ItemLine(fits: Boolean, item: String) {
    val mark = if (fits) "✓" else "✗"
    val description = if (fits) "$item fits" else "$item does not fit"
    Text("$mark  $item", Modifier.clearAndSetSemantics { contentDescription = description })
}
