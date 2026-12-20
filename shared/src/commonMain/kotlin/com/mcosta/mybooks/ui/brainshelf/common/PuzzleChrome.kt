package com.mcosta.mybooks.ui.brainshelf.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.Explanation
import com.mcosta.mybooks.brainshelf.Hint
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.formatDateTime
import kotlin.time.Instant

/**
 * What every puzzle screen shares: the practice banner (from the server's `attempt.practice`), title and score,
 * the puzzle itself, a hint and give-up button while playing, and the result with its explanation afterwards.
 * [solvedPulse] and [wrongPulse] are the view model's live counters: a change plays the solve burst or
 * the shake, with a haptic tick (see Motion.kt). [revealAt] is when a give-up answer appears (`Days.revealAt(date)`), shown in the phone's zone.
 */
@Composable
fun PuzzleChrome(
    attempt: AttemptView,
    kind: Kind,
    revealAt: Instant,
    onHint: () -> Unit,
    onGiveUp: () -> Unit,
    busy: Boolean,
    modifier: Modifier = Modifier,
    solvedPulse: Int = 0,
    wrongPulse: Int = 0,
    onReload: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // A finished puzzle may show "The answer appears at ..."; coming back after that time loads the answer.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (attempt.status != Status.PLAYING) onReload() }
    HapticOnChange(solvedPulse, HapticFeedbackType.LongPress)
    HapticOnChange(wrongPulse, HapticFeedbackType.TextHandleMove)
    val burst = rememberPulse(solvedPulse, BURST_MILLIS)
    Column(modifier) {
        if (attempt.practice) PracticeBanner()
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).shake(wrongPulse).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(kind.title, style = MaterialTheme.typography.headlineMedium, color = kind.accent())
            if (attempt.status != Status.PLAYING) {
                Box {
                    ResultPanel(attempt, revealAt)
                    SolveBurst(burst, kind.accent(), Modifier.matchParentSize())
                }
            }
            content()
            if (attempt.status == Status.PLAYING) {
                attempt.hint?.let { HintText(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!attempt.hintUsed) {
                        OutlinedButton(onClick = onHint, enabled = !busy) { Text("Hint") }
                    }
                    GiveUpButton(attempt.practice, busy, onGiveUp)
                }
            }
        }
    }
}

/** "Give up", asking first: a practice puzzle shows the answer now, a daily one scores nothing. */
@Composable
fun GiveUpButton(practice: Boolean, busy: Boolean, onGiveUp: () -> Unit, modifier: Modifier = Modifier) {
    var confirmGiveUp by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { confirmGiveUp = true }, enabled = !busy, modifier = modifier) {
        Text("Give up")
    }
    if (confirmGiveUp) {
        AlertDialog(
            onDismissRequest = { confirmGiveUp = false },
            title = { Text("Give up this puzzle?") },
            text = { Text(if (practice) "This practice puzzle ends and shows the answer now." else "You will score nothing for it today.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmGiveUp = false
                    onGiveUp()
                }) { Text("Give up") }
            },
            dismissButton = { TextButton(onClick = { confirmGiveUp = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HintText(hint: Hint) {
    // The Glyph screen draws its own hint (the shape next to its meaning), so only text hints print a line here.
    if (hint is Hint.Text) Text("Hint: ${hint.text}", style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun ResultPanel(attempt: AttemptView, revealAt: Instant) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val title = when (attempt.status) {
                Status.SOLVED -> "Solved"
                Status.FAILED -> "Not solved"
                else -> "You gave up"
            }
            Column(Modifier.politeLive(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text("${attempt.score} pts")
            }
            val explanation = attempt.explanation
            if (explanation != null) {
                ExplanationText(explanation)
            } else if (attempt.status != Status.SOLVED) {
                Text("The answer appears at ${formatDateTime(revealAt)}.")
            }
        }
    }
}

@Composable
fun ExplanationText(explanation: Explanation) {
    when (explanation) {
        is Explanation.Rule -> Text("The rule was: ${explanation.rule}")
        is Explanation.Glyph -> {
            Text("The answer: ${explanation.answer.joinToString(" ")}")
            Text(explanation.order)
        }
        is Explanation.Bridge -> Text("One way across: ${explanation.examplePath.joinToString(" → ")}")
        is Explanation.FirstLine -> {
            Text(
                "${explanation.title} by ${explanation.author} (${explanation.year})",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(explanation.text, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic)
        }
        is Explanation.Shelf -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Publication order", style = MaterialTheme.typography.titleMedium)
            explanation.books.forEachIndexed { i, book ->
                Text("${i + 1}. ${book.title} by ${book.author} (${book.year})")
            }
        }
        is Explanation.BooksQuiz -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            explanation.questions.forEach { q ->
                Text(q.prompt, style = MaterialTheme.typography.titleSmall)
                Text("Answer: ${q.choices[q.answer]}")
                Text(q.fact, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
