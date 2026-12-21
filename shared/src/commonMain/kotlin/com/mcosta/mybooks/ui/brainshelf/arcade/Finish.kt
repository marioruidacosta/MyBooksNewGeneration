package com.mcosta.mybooks.ui.brainshelf.arcade

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.AttemptView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.ui.brainshelf.common.politeLive
import com.mcosta.mybooks.ui.brainshelf.common.rememberInfinite
import com.mcosta.mybooks.ui.brainshelf.common.title
import com.mcosta.mybooks.ui.components.LocalReduceMotion

private val CONFETTI = listOf(0xFFFFD23F, 0xFFF15BB5, 0xFF1FB59A, 0xFF4F8CFF, 0xFFFF9F1C).map(::Color)

/** Up to three gold stars for a score; one image to TalkBack ("2 of 3 stars"). They pop in when [animate]. */
@Composable
fun Stars(score: Int, animate: Boolean, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displaySmall) {
    val p = LocalBrainshelfPalette.current
    val n = starsFor(score)
    Row(modifier.clearAndSetSemantics { contentDescription = "$n of 3 stars" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until 3) {
            val on = i < n
            val scale = remember { Animatable(if (animate && on) 0f else 1f) }
            if (animate && on) LaunchedEffect(Unit) { scale.animateTo(1f, tween(300, delayMillis = i * 250)) }
            Text(
                "★",
                Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
                color = if (on) p.goldInk else p.lineStrong,
                style = style,
            )
        }
    }
}

/** The day's points as a gold bar under [label], with "S / M" below; the fill shines while motion is on. */
@Composable
fun PointsBar(score: Int, max: Int, label: String, modifier: Modifier = Modifier) {
    val p = LocalBrainshelfPalette.current
    val share = if (max > 0) score.toFloat() / max else 0f
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, color = p.inkSoft, style = MaterialTheme.typography.labelLarge)
        ShineBar(share)
        Text("$score / $max", color = p.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** A gold bar filled to [share] (0 to 1); the fill shines while motion is on. Hidden from TalkBack: the text says it. */
@Composable
fun ShineBar(share: Float, modifier: Modifier = Modifier) {
    val p = LocalBrainshelfPalette.current
    val fill = share.coerceIn(0f, 1f)
    val shine = rememberInfinite(2400)
    Box(
        modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)).background(p.surfaceStrong).drawBehind {
            val w = size.width * fill
            if (w <= 0f) return@drawBehind
            val shift = shine() * w * 2 - w
            val brush = Brush.horizontalGradient(listOf(p.goldInk, p.accent, p.goldInk), startX = shift, endX = shift + w)
            drawRect(brush, size = Size(w, size.height))
        },
    )
}

/** Coloured bits drifting down over the finish screen. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    val fall = rememberInfinite(1600)
    Canvas(modifier.testTag("confetti")) {
        val t = fall()
        CONFETTI.forEachIndexed { i, c ->
            val phase = (t + i * 0.37f) % 1f
            val x = size.width * (0.1f + i * 0.19f)
            drawRect(c.copy(alpha = 1f - phase), Offset(x, size.height * phase), Size(8.dp.toPx(), 12.dp.toPx()))
        }
    }
}

/**
 * A finished game: stars, the points won, the day's bar and one tap to the next game. Confetti and popping stars
 * only when [celebrate] (the game ended in this visit) and motion is on.
 */
@Composable
fun FinishScreen(
    kind: Kind,
    score: Int,
    detail: String,
    label: String,
    dayScore: Int,
    dayMax: Int,
    next: Kind?,
    onNext: () -> Unit,
    onBoard: () -> Unit,
    celebrate: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = LocalBrainshelfPalette.current
    val party = celebrate && !LocalReduceMotion.current && score > 0
    Box(modifier.fillMaxWidth()) {
        if (party) Confetti(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.politeLive(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(kind.title, color = p.inkSoft, style = MaterialTheme.typography.titleMedium)
                Stars(score, animate = party)
                Text("+$score", color = p.goldInk, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
                if (detail.isNotEmpty()) Text(detail, color = p.inkSoft, style = MaterialTheme.typography.bodyLarge)
            }
            PointsBar(dayScore, dayMax, label)
            if (next != null) {
                Button3D("Next: ${next.title}", onNext, p.goldFill, p.onGold, Modifier.fillMaxWidth(), leading = "▶")
            }
            Button3D("Back to board", onBoard, p.surfaceStrong, p.ink, Modifier.fillMaxWidth())
        }
    }
}

/**
 * The finish screen for [kind]'s finished [attempt], with the day's bar and Next from [LocalArcadeDay]; without one
 * (tests, previews) the bar is this game alone and there is no Next.
 */
@Composable
fun DayFinish(kind: Kind, attempt: AttemptView, celebrate: Boolean) {
    val nav = LocalArcadeDay.current
    val day = nav?.day?.day?.collectAsStateWithLifecycle()?.value
    val label = if (attempt.practice) "Practice" else "Today"
    val info = (if (day != null) nav.day.finishInfo(attempt.practice) else null) ?: FinishInfo(attempt.score, 100, label, null)
    // Until the day has taken this game's result, it may still name this game as next.
    val next = info.next?.takeIf { it != kind }
    FinishScreen(
        kind, attempt.score, finishDetail(attempt), info.label, info.dayScore, info.dayMax, next,
        onNext = { next?.let { nav?.onNext?.invoke(it) } }, onBoard = { nav?.onBoard?.invoke() }, celebrate = celebrate,
    )
}
