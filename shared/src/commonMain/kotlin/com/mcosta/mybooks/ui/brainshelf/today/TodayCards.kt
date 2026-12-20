package com.mcosta.mybooks.ui.brainshelf.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.glyph.MAX_WRONG_TRIES
import com.mcosta.mybooks.ui.brainshelf.common.accent
import com.mcosta.mybooks.ui.brainshelf.common.container
import com.mcosta.mybooks.ui.brainshelf.common.hint
import com.mcosta.mybooks.ui.brainshelf.common.icon
import com.mcosta.mybooks.ui.brainshelf.common.kind
import com.mcosta.mybooks.ui.brainshelf.common.title

/** What the header ring and footer show; the total is the number of puzzles the server sent for the day. */
data class TodaySummary(val done: Int, val total: Int, val score: Int, val statuses: Map<Kind, Status>)

fun todaySummary(day: DayView): TodaySummary = TodaySummary(
    done = day.puzzles.count { it.attempt.status != Status.PLAYING },
    total = day.puzzles.size,
    score = day.puzzles.sumOf { it.attempt.score },
    statuses = day.puzzles.associate { it.kind to it.attempt.status },
)

enum class ChipState(val label: String) {
    PLAY("Play"),
    CONTINUE("Continue"),
    SOLVED("Solved"),
    FAILED("Failed"),
    GAVE_UP("Gave up"),
}

/** [triesLeft] is set only where the server reports tries (Glyph) and the player has already used some. */
data class PuzzleChip(val state: ChipState, val triesLeft: Int? = null)

fun puzzleChip(puzzle: PuzzleView): PuzzleChip {
    val attempt = puzzle.attempt
    return when (attempt.status) {
        Status.SOLVED -> PuzzleChip(ChipState.SOLVED)
        Status.FAILED -> PuzzleChip(ChipState.FAILED)
        Status.GAVE_UP -> PuzzleChip(ChipState.GAVE_UP)
        Status.PLAYING -> {
            val wrong = attempt.wrongTries ?: 0
            val started = !attempt.tests.isNullOrEmpty() || wrong > 0 || attempt.hintUsed
            when {
                !started -> PuzzleChip(ChipState.PLAY)
                puzzle is PuzzleView.Glyph && wrong > 0 ->
                    PuzzleChip(ChipState.CONTINUE, (MAX_WRONG_TRIES - wrong).coerceAtLeast(0))
                else -> PuzzleChip(ChipState.CONTINUE)
            }
        }
    }
}

/** Ring with "n/total" inside; the countdown beside it is the hero number of the screen. */
@Composable
fun ProgressRing(done: Int, total: Int, modifier: Modifier = Modifier) {
    val description = "${done} of ${total} puzzles finished"
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    val progress = MaterialTheme.colorScheme.primary
    Box(modifier.size(88.dp).clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val arc = Size(size.width - stroke.width, size.height - stroke.width)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
            if (done > 0) drawArc(progress, -90f, 360f * done / total, false, Offset(inset, inset), arc, style = stroke)
        }
        Text("${done}/${total}", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun PuzzleCard(puzzle: PuzzleView, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val kind = puzzle.kind
    val accent = kind.accent()
    val chip = puzzleChip(puzzle)
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = kind.container()),
    ) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(accent))
            Row(Modifier.weight(1f).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(kind.icon, contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
                Spacer(Modifier.size(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(kind.title, style = MaterialTheme.typography.titleLarge, color = accent)
                    Text(
                        kind.hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (puzzle.attempt.status != Status.PLAYING) {
                        Text(
                            "${chip.state.label} · ${puzzle.attempt.score} pts",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Text(
                        "Difficulty ${puzzle.difficulty}/7",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                StatusChip(chip, accent)
            }
        }
    }
}

/**
 * Labels use onSurface on a surface or card tint (contrast pinned in ChipContrastTest); the kind accent
 * only colours the border and icon.
 */
@Composable
private fun StatusChip(chip: PuzzleChip, accent: Color) {
    val playable = chip.state == ChipState.PLAY || chip.state == ChipState.CONTINUE
    val label = if (chip.state == ChipState.CONTINUE && chip.triesLeft != null) {
        "Continue · ${chip.triesLeft} left"
    } else {
        chip.state.label
    }
    val icon: ImageVector? = when (chip.state) {
        ChipState.SOLVED -> Icons.Filled.Check
        ChipState.FAILED -> Icons.Filled.Close
        else -> null
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = if (playable) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (playable) 2.dp else 1.5.dp, accent),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (playable) FontWeight.Bold else null)
        }
    }
}

/** "Today 24 pts" and, for signed-in players with a known streak, the streak. */
@Composable
fun TodayFooter(score: Int, streak: Int?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text("Today ${score} pts", style = MaterialTheme.typography.titleMedium)
        if (streak != null) {
            Spacer(Modifier.size(16.dp))
            Text("\uD83D\uDD25 ${streak}-day streak", style = MaterialTheme.typography.titleMedium)
        }
    }
}
