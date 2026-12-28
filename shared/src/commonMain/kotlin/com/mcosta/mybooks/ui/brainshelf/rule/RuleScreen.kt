package com.mcosta.mybooks.ui.brainshelf.rule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.mcosta.mybooks.ui.brainshelf.arcade.Button3D
import com.mcosta.mybooks.ui.brainshelf.arcade.DarkInk
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.RightColor
import com.mcosta.mybooks.ui.brainshelf.arcade.WrongColor
import com.mcosta.mybooks.ui.brainshelf.arcade.livesFor
import com.mcosta.mybooks.ui.brainshelf.arcade.potFor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.mcosta.mybooks.ui.look.flushStart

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
    ItemChips(examples.map { it.fits to it.item })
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
    val p = LocalBrainshelfPalette.current
    Button3D("Test", viewModel::test, p.accent, p.onAccent, enabled = state.canTest)
    if (!state.testsLeft) Text("No tests left. Choose I know it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Tests(view.attempt.tests.orEmpty())
    Button3D("I know the rule", { viewModel.setClassifying(true) }, p.surfaceStrong, p.ink, trailing = "→")
}

@Composable
private fun ColumnScope.Tests(tests: List<RuleTest>) {
    Text(if (tests.size == 1) "1 test" else "${tests.size} tests", style = MaterialTheme.typography.titleMedium)
    ItemChips(tests.map { it.fits to it.item })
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
    val p = LocalBrainshelfPalette.current
    Button3D("Submit answers", viewModel::classify, p.accent, p.onAccent, enabled = state.canSubmit)
    TextButton(onClick = { viewModel.setClassifying(false) }, modifier = Modifier.flushStart()) { Text("Back to testing") }
}

/** After the game: the check items with the right answer, when the server sent the explanation. */
@Composable
private fun ColumnScope.CorrectAnswers(view: PuzzleView.SecretRule) {
    val answers = (view.attempt.explanation as? Explanation.Rule)?.answers ?: return
    Text("Correct answers", style = MaterialTheme.typography.titleMedium)
    ItemChips(view.public.checkItems.zip(answers).map { (item, fits) -> fits to item })
}

/** Items as chips, green with ✓ when they fit and red with ✗ when not; TalkBack reads "apple fits", not the mark. */
@Composable
private fun ItemChips(items: List<Pair<Boolean, String>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (fits, item) ->
            val description = if (fits) "$item fits" else "$item does not fit"
            Text(
                "${if (fits) "✓" else "✗"}  $item",
                Modifier.clip(RoundedCornerShape(50)).background(if (fits) RightColor else WrongColor)
                    .padding(horizontal = 12.dp, vertical = 6.dp).clearAndSetSemantics { contentDescription = description },
                color = DarkInk,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
