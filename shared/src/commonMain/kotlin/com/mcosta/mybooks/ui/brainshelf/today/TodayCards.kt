package com.mcosta.mybooks.ui.brainshelf.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.arcade.DarkInk
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.Pill
import com.mcosta.mybooks.ui.brainshelf.arcade.ShineBar
import com.mcosta.mybooks.ui.brainshelf.arcade.Stars
import com.mcosta.mybooks.ui.brainshelf.arcade.deep
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import com.mcosta.mybooks.ui.brainshelf.arcade.tileBottom
import com.mcosta.mybooks.ui.brainshelf.arcade.tileStatus
import com.mcosta.mybooks.ui.brainshelf.arcade.tileTop
import com.mcosta.mybooks.ui.brainshelf.common.icon
import com.mcosta.mybooks.ui.brainshelf.common.kind
import com.mcosta.mybooks.ui.brainshelf.common.rememberInfinite
import com.mcosta.mybooks.ui.brainshelf.common.title
import kotlin.math.PI
import kotlin.math.sin

/** What the HUD and the points caption show; the total is the number of puzzles the server sent for the day. */
data class TodaySummary(val done: Int, val total: Int, val score: Int, val statuses: Map<Kind, Status>)

fun todaySummary(day: DayView): TodaySummary = TodaySummary(
    done = day.puzzles.count { it.attempt.status != Status.PLAYING },
    total = day.puzzles.size,
    score = day.puzzles.sumOf { it.attempt.score },
    statuses = day.puzzles.associate { it.kind to it.attempt.status },
)

/** The streak (signed-in players with a known one), the day, and the points so far. */
@Composable
fun TodayHud(date: String, streak: Int?, score: Int, modifier: Modifier = Modifier) {
    val p = LocalBrainshelfPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (streak != null) Pill { Text("🔥 $streak-day streak", color = p.ink, style = MaterialTheme.typography.labelLarge) }
        Text(shortDate(date), Modifier.weight(1f), color = p.inkSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Pill { Text("⭐ $score", color = p.goldInk, fontWeight = FontWeight.Bold) }
    }
}

/** The day's bar with "Today S / M · D of N done" under it. */
@Composable
fun TodayPoints(summary: TodaySummary, dayMax: Int, modifier: Modifier = Modifier) {
    val p = LocalBrainshelfPalette.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ShineBar(if (dayMax > 0) summary.score.toFloat() / dayMax else 0f)
        Text(
            "Today ${summary.score} / $dayMax · ${summary.done} of ${summary.total} done",
            color = p.inkSoft,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/**
 * One game of the day: its icon square, title and status, with stars once finished. The next game to play has an
 * accent ring and pulses.
 */
@Composable
fun PuzzleTile(puzzle: PuzzleView, isNext: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalBrainshelfPalette.current
    val kind = puzzle.kind
    val shape = RoundedCornerShape(20.dp)
    val shadow = if (p.solidTiles) lerp(kind.game, Color.Black, 0.35f) else lerp(kind.deep, Color.Black, 0.4f)
    val pulse = if (isNext) rememberInfinite(1600) else null
    Box(
        modifier
            .graphicsLayer {
                val s = if (pulse == null) 1f else 1f + 0.02f * sin(pulse() * 2 * PI).toFloat()
                scaleX = s
                scaleY = s
            }
            .padding(bottom = 5.dp)
            .drawBehind { drawRoundRect(shadow, Offset(0f, 5.dp.toPx()), size, CornerRadius(20.dp.toPx())) }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(p.tileTop(kind), p.tileBottom(kind))))
            .then(if (isNext) Modifier.border(3.dp, p.accent, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 120.dp)
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val square = if (p.solidTiles) Color.White.copy(alpha = 0.6f) else kind.game
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(square), contentAlignment = Alignment.Center) {
                    Icon(kind.icon, contentDescription = null, tint = if (p.solidTiles) kind.deep else DarkInk, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.weight(1f))
                if (puzzle.attempt.status != Status.PLAYING) {
                    Stars(puzzle.attempt.score, animate = false, style = MaterialTheme.typography.titleMedium, ink = p.tileInk.takeIf { p.outlineStars })
                }
            }
            Text(kind.title, color = p.tileInk, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(tileStatus(puzzle, isNext), color = p.tileInk, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The day's tiles two to a row, in the order given. */
@Composable
fun TileRow(puzzles: List<PuzzleView>, next: Kind?, onOpen: (Kind) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (puzzle in puzzles) {
            PuzzleTile(puzzle, puzzle.kind == next, { onOpen(puzzle.kind) }, Modifier.weight(1f).fillMaxHeight())
        }
        if (puzzles.size == 1) Spacer(Modifier.weight(1f))
    }
}
