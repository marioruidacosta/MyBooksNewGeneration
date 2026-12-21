package com.mcosta.mybooks.ui.brainshelf.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

const val SHAKE_MILLIS = 400
const val BURST_MILLIS = 700
private const val ENTER_MILLIS = 220
private const val PARTICLES = 18

/**
 * Progress 0..1 of a one-shot animation that starts whenever [trigger] changes; 1 while idle.
 * The value the screen starts with does not play, so a rotation or an already solved puzzle stays quiet.
 * With reduced motion it never leaves 1. The result is read in the draw phase only (call it from a
 * `graphicsLayer` or `Canvas` lambda), so a running animation does not recompose the content.
 */
@Composable
fun rememberPulse(trigger: Int, millis: Int): () -> Float {
    val reduce = LocalReduceMotion.current
    val seen = remember { mutableIntStateOf(trigger) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger, reduce) {
        if (trigger == seen.intValue) return@LaunchedEffect
        seen.intValue = trigger
        if (reduce) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(millis, easing = LinearEasing))
    }
    return { progress.value }
}

/** 0 to 1 over [millis], again and again (pulse, shine, float); always 0 with reduced motion. Read in the draw phase. */
@Composable
fun rememberInfinite(millis: Int): () -> Float {
    if (LocalReduceMotion.current) return { 0f }
    val loop = rememberInfiniteTransition()
    val value = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing)))
    return { value.value }
}

/** Same trigger rule as [rememberPulse], for a haptic buzz that still fires with reduced motion. */
@Composable
fun HapticOnChange(trigger: Int, type: HapticFeedbackType) {
    val haptics = LocalHapticFeedback.current
    val seen = remember { mutableIntStateOf(trigger) }
    LaunchedEffect(trigger) {
        if (trigger == seen.intValue) return@LaunchedEffect
        seen.intValue = trigger
        haptics.performHapticFeedback(type)
    }
}

/** A short left-right wobble each time [trigger] changes. */
@Composable
fun Modifier.shake(trigger: Int): Modifier {
    val progress = rememberPulse(trigger, SHAKE_MILLIS)
    return graphicsLayer {
        val p = progress()
        translationX = sin(p * 4 * PI).toFloat() * (1f - p) * 12.dp.toPx()
    }
}

/** 0 to 1 over a moment, or straight at 1 when [animate] is false or motion is reduced. Read in the draw phase. */
@Composable
private fun rememberEnter(animate: Boolean): () -> Float {
    val reduce = LocalReduceMotion.current
    val progress = remember { Animatable(if (reduce || !animate) 1f else 0f) }
    LaunchedEffect(Unit) { if (progress.value < 1f) progress.animateTo(1f, tween(ENTER_MILLIS)) }
    return { progress.value }
}

/** A glyph tile turns in around its vertical axis; [animate] is false for tiles already there at the start. */
@Composable
fun Modifier.flipIn(animate: Boolean): Modifier {
    val p = rememberEnter(animate)
    return graphicsLayer {
        val v = p()
        rotationY = (1f - v) * 90f
        cameraDistance = 12f * density
        alpha = v
    }
}

/** A chain link slides up a little while it fades in; [animate] is false for links already there at the start. */
@Composable
fun Modifier.slideFadeIn(animate: Boolean): Modifier {
    val p = rememberEnter(animate)
    return graphicsLayer {
        val v = p()
        alpha = v
        translationY = (1f - v) * 16.dp.toPx()
    }
}

/**
 * Gives list items stable ids across edits, so a chip keeps its identity when another is added or removed.
 * Ids of the first list are below [initialCount]; any larger id belongs to an item added later (the ones to animate).
 */
class StableIds {
    private var items: List<String> = emptyList()
    private var ids: List<Int> = emptyList()
    private var next = 0
    private var initial = -1

    val initialCount: Int get() = initial

    /** The ids for [newItems]; the part that did not change at the start and the end keeps its ids. */
    fun update(newItems: List<String>): List<Int> {
        if (newItems == items && initial >= 0) return ids
        val limit = minOf(items.size, newItems.size)
        var head = 0
        while (head < limit && items[head] == newItems[head]) head++
        var tail = 0
        while (tail < limit - head && items[items.size - 1 - tail] == newItems[newItems.size - 1 - tail]) tail++
        ids = ids.take(head) + List(newItems.size - head - tail) { next++ } + ids.takeLast(tail)
        items = newItems
        if (initial < 0) initial = next
        return ids
    }
}

/** Marks a message that the screen reader should announce when it appears or changes. */
fun Modifier.politeLive(): Modifier = semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }

/** Sparks flying outwards from the middle, staying inside the parent's bounds; draws nothing at progress 1. */
@Composable
fun SolveBurst(progress: () -> Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val p = progress()
        if (p >= 1f) return@Canvas
        val eased = 1f - (1f - p) * (1f - p)
        val radius = 5.dp.toPx() * (1f - p)
        val reachX = max(0f, size.width / 2 - 8.dp.toPx())
        val reachY = max(0f, size.height / 2 - 8.dp.toPx())
        for (i in 0 until PARTICLES) {
            val angle = i * 2 * PI / PARTICLES
            // Every other spark flies a little shorter so the ring looks ragged.
            val reach = if (i % 2 == 0) 1f else 0.75f
            val at = Offset(
                center.x + (cos(angle) * reachX * eased * reach).toFloat(),
                center.y + (sin(angle) * reachY * eased * reach).toFloat(),
            )
            drawCircle(color.copy(alpha = 1f - p), radius, at)
        }
    }
}
