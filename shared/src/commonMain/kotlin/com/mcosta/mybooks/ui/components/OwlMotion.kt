package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.resources.Res
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The owl beside "Challenge complete!". */
const val OWL_DONE_TAG = "owl-done"

private const val STEP_MS = 40
private const val PAUSE_MS = 6_000
private const val COLUMNS = 4

/**
 * The owl's movements, drawn by scripts/draw-owl.py into composeResources/files/owl: each clip is a grid of frames, 4
 * across. A step lasts 40 ms and shows a frame, counted from 1, or the still picture (0). The steps are the ones in
 * art/owl/pictures.py, whose check compares them; the website's are in web/src/brand/owlClips.ts.
 */
enum class OwlMove(
    val file: String,
    val owl: Owl,
    val steps: String,
    val rows: Int,
    /** When it starts, counted from when the owl appears. */
    val startMs: Int,
    /** How many times it plays, 6 seconds apart. */
    val plays: Int,
    /** Loaded later than this, it doesn't start: the opening would fade before its end. */
    val latestMs: Int? = null,
) {
    /** The opening: looks aside and back, then blinks. */
    TURN("turn", Owl.FACE, "1 2 3 4 5 6 7 8 8 8 8 8 8 7 6 5 4 3 2 1 0 0 0 9 10 11 11 10 9 0", 3, startMs = 600, plays = 1, latestMs = 1_200),

    /** Sign-in and empty screens: turns a page, then blinks. */
    PAGE("page", Owl.READING, "1 2 3 4 5 6 7 8 9 10 0 0 0 0 0 0 0 0 0 0 0 0 11 12 13 13 12 11 0", 4, startMs = 0, plays = 3),

    /** A completed challenge. */
    HOP("hop", Owl.FACE, "1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 0", 7, startMs = 400, plays = 1),
    ;

    internal val frames = steps.split(' ').map(String::toInt)
}

/** The frame that shows [ms] after the move began, the pauses included (0 is the still owl); null once it is over. */
fun OwlMove.frameAt(ms: Int): Int? {
    if (ms < 0) return 0
    val play = frames.size * STEP_MS
    val turn = play + PAUSE_MS
    if (ms >= (plays - 1) * turn + play) return null
    return frames.getOrElse(ms % turn / STEP_MS) { 0 }
}

/** How long the frame shown at [ms] stays: a step, or what is left of a pause. */
private fun OwlMove.restAt(ms: Int): Int {
    val play = frames.size * STEP_MS
    val inTurn = ms % (play + PAUSE_MS)
    return if (inTurn < play) STEP_MS - inTurn % STEP_MS else play + PAUSE_MS - inTurn
}

/** The clip of [move] dressed for [occasion], or plain. */
fun owlClipFile(move: OwlMove, occasion: Occasion?): String = "files/owl/${move.file}${occasion?.let { "-${it.id}" }.orEmpty()}.webp"

/** Loads a clip, or gives null when it can't: then the owl stays still. */
val LocalOwlClips: ProvidableCompositionLocal<suspend (String) -> ImageBitmap?> = staticCompositionLocalOf { ::loadClip }

/** True while the opening covers the app: an owl behind it waits, so that its movement isn't over before it is seen. */
val LocalOwlsHidden: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

private suspend fun loadClip(path: String): ImageBitmap? = withContext(Dispatchers.Default) {
    try {
        Res.readBytes(path).decodeToImageBitmap()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        // Out of memory included: the still owl needs no more.
        null
    }
}

/**
 * The owl of [move], dressed for [occasion] or plain. It shows its still picture, and in its place the clip's frames
 * while it moves; with animations off it stays still and loads nothing, and behind the opening it waits. [onMove] is
 * called when it starts to move. Decoration only: screen readers skip it.
 */
@Composable
fun MovingOwl(
    move: OwlMove,
    modifier: Modifier = Modifier,
    occasion: Occasion? = null,
    reduceMotion: Boolean = LocalReduceMotion.current,
    onMove: () -> Unit = {},
) {
    val load = LocalOwlClips.current
    val hidden = LocalOwlsHidden.current
    val moving by rememberUpdatedState(onMove)
    var clip by remember { mutableStateOf<ImageBitmap?>(null) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(move, occasion, reduceMotion, hidden) {
        if (reduceMotion || hidden) return@LaunchedEffect
        val appeared = withFrameMillis { it }
        val loaded = load(owlClipFile(move, occasion)) ?: return@LaunchedEffect
        val arrived = withFrameMillis { it }
        if (move.latestMs != null && arrived - appeared > move.latestMs) return@LaunchedEffect
        val start = maxOf(appeared + move.startMs, arrived)
        delay(start - arrived)
        moving()
        try {
            clip = loaded
            while (true) {
                val ms = withFrameMillis { (it - start).toInt() }
                frame = move.frameAt(ms) ?: break
                // Asleep until the next step, so that nothing runs while the owl rests.
                delay(move.restAt(maxOf(ms, 0)).toLong())
            }
        } finally {
            frame = 0
            clip = null
        }
    }
    Image(
        owlPainter(move.owl, occasion),
        contentDescription = null,
        modifier = modifier.drawWithContent {
            val grid = clip
            if (grid == null || frame == 0) drawContent() else drawFrame(grid, frame, move.rows)
        },
    )
}

private fun DrawScope.drawFrame(grid: ImageBitmap, frame: Int, rows: Int) {
    val width = grid.width / COLUMNS
    val height = grid.height / rows
    drawImage(
        grid,
        srcOffset = IntOffset((frame - 1) % COLUMNS * width, (frame - 1) / COLUMNS * height),
        srcSize = IntSize(width, height),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    )
}

/** The owl beside "Challenge complete!": it hops once, and not again after scrolling away, or coming back to the page. */
@Composable
fun DoneOwl(modifier: Modifier = Modifier) {
    var hopped by rememberSaveable { mutableStateOf(false) }
    // As it was when the owl appeared: the hop that sets it goes on to its end.
    val rests = remember { hopped }
    MovingOwl(OwlMove.HOP, modifier.testTag(OWL_DONE_TAG), reduceMotion = LocalReduceMotion.current || rests, onMove = { hopped = true })
}
