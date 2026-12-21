package com.mcosta.mybooks.ui.brainshelf.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import com.mcosta.mybooks.ui.brainshelf.arcade.Button3D
import com.mcosta.mybooks.ui.brainshelf.arcade.DayFinish
import com.mcosta.mybooks.ui.brainshelf.arcade.GameFrame
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalArcadeDay
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.Lives
import com.mcosta.mybooks.ui.brainshelf.arcade.PowerUp
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
 * What every puzzle screen shares, inside the arcade frame (Back, [lives], the points [pot], the game's badge): the
 * practice banner, the finish screen and the result with its explanation once over, the puzzle itself (which shakes on
 * a wrong verdict), the hint text, and the power-up ([power], else Hint) and Give up while playing.
 * [solvedPulse] and [wrongPulse] are the view model's live counters: a change plays the solve burst or the shake, with
 * a haptic tick (see Motion.kt); confetti only for a game that ended in this visit. [revealAt] is when a give-up
 * answer appears (`Days.revealAt(date)`), shown in the phone's zone.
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
    lives: Lives? = null,
    pot: Int = 0,
    power: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val nav = LocalArcadeDay.current
    // A finished puzzle may show "The answer appears at ..."; coming back after that time loads the answer.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (attempt.status != Status.PLAYING) onReload() }
    // The day behind the finish screen's bar and Next button follows this game.
    LaunchedEffect(attempt) { nav?.day?.apply(kind, attempt) }
    HapticOnChange(solvedPulse, HapticFeedbackType.LongPress)
    HapticOnChange(wrongPulse, HapticFeedbackType.TextHandleMove)
    val burst = rememberPulse(solvedPulse, BURST_MILLIS)
    val playing = attempt.status == Status.PLAYING
    Column(modifier) {
        if (attempt.practice) PracticeBanner()
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            GameFrame(kind, lives, pot, onBack = { nav?.onBoard?.invoke() }) {
                if (!playing) {
                    Box {
                        DayFinish(kind, attempt, celebrate = solvedPulse > 0)
                        SolveBurst(burst, kind.game, Modifier.matchParentSize())
                    }
                    ResultPanel(attempt, revealAt)
                }
                Column(Modifier.shake(wrongPulse), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                if (playing) {
                    attempt.hint?.let { HintText(it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        when {
                            power != null -> power()
                            !attempt.hintUsed -> PowerUp("Hint", onHint, enabled = !busy, cost = "−30%")
                        }
                        GiveUpButton(attempt.practice, busy, onGiveUp)
                    }
                }
            }
        }
    }
}

/** "Give up", asking first: a practice puzzle shows the answer now, a daily one scores nothing. */
@Composable
fun GiveUpButton(practice: Boolean, busy: Boolean, onGiveUp: () -> Unit, modifier: Modifier = Modifier) {
    var confirmGiveUp by rememberSaveable { mutableStateOf(false) }
    val p = LocalBrainshelfPalette.current
    Button3D("Give up", { confirmGiveUp = true }, p.surfaceStrong, p.ink, modifier, enabled = !busy)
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
    if (hint is Hint.Text) Text("Hint: ${hint.text}", color = LocalBrainshelfPalette.current.ink, style = MaterialTheme.typography.bodyLarge)
}

/** How it ended, with the explanation once the server sends it (the points are on the finish screen above). */
@Composable
private fun ResultPanel(attempt: AttemptView, revealAt: Instant) {
    val p = LocalBrainshelfPalette.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val title = when (attempt.status) {
            Status.SOLVED -> "Solved"
            Status.FAILED -> "Not solved"
            else -> "You gave up"
        }
        Text(title, Modifier.politeLive(), color = p.ink, style = MaterialTheme.typography.titleLarge)
        val explanation = attempt.explanation
        if (explanation != null) {
            ExplanationText(explanation)
        } else if (attempt.status != Status.SOLVED) {
            Text("The answer appears at ${formatDateTime(revealAt)}.", color = p.ink)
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
