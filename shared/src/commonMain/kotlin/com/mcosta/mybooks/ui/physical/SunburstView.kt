package com.mcosta.mybooks.ui.physical

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.physical.Slice
import com.mcosta.mybooks.physical.SunburstBy
import com.mcosta.mybooks.physical.hitSlice
import com.mcosta.mybooks.physical.labelLines
import com.mcosta.mybooks.physical.ringEdges
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import com.mcosta.mybooks.ui.components.coverColorArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val OPEN_MS = 420
private const val TURN = (PI * 2).toFloat()

/** The slice that is open in [root]: the one the spot names, or else the whole. */
private fun SunburstSpot.openIn(root: Slice): Slice = root.find(at)?.takeIf { it.placed == null } ?: root

/** What a tap on [s], in the drawing or in the list, does while [now] is open. */
private fun SunburstSpot.pick(s: Slice, now: Slice) {
    val up = s.up
    when {
        s.placed != null -> open(up?.key, s.key)
        s.key != now.key -> open(s.key)
        // The middle: first lets go of the chosen book, then goes back one ring.
        selected != null -> open(s.key)
        up != null -> open(up.key)
    }
}

/** The library as rings, bookcase, column, shelf and books or tag, author and books, and the list that says the same. */
internal fun LazyListScope.sunburstView(root: Slice, spot: SunburstSpot, manyTags: Boolean, onPicked: () -> Unit, onOpenBook: (Long) -> Unit) {
    val at = spot.openIn(root)
    val selected = at.find(spot.selected)?.takeIf { it.placed != null }
    item(key = "map", contentType = "map") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Segments(SunburstBy.entries, spot.by, { it.label }, { if (it != spot.by) spot.divide(it) }, Modifier.width(208.dp))
            SunburstDrawing(root, at, selected, spot, Modifier.mapFrame("The library as rings. The list below says the same.").testTag("sunburst"))
        }
    }
    val path = generateSequence(at.up) { it.up }.map { it.say }.toList().reversed().joinToString(" › ")
    val firstTag = if (spot.by == SunburstBy.TAG && at === root && manyTags) "a book with several tags counts under its first" else ""
    mapList(
        title = selected?.name ?: at.say,
        sub = (selected?.placed?.let { listOf(it.book.authors, it.place.location) } ?: listOf(countText(at.count, "book", "books"), path, firstTag))
            .filter { it.isNotBlank() }.joinToString(" · "),
        back = at.up?.let { up -> MapBack("Back to ${up.say}") { spot.open(up.key) } },
        rows = (listOfNotNull(selected) + at.kids.filter { it !== selected }).map { k ->
            k.placed?.let { bookRow(it, onOpenBook) } ?: MapRow(k.key, k.say, countText(k.count, "book", "books")) {
                spot.pick(k, at)
                onPicked()
            }
        },
    )
}

/** The part of the turn in sight. */
private data class Sight(val from: Double, val to: Double)

private fun DrawScope.radius() = radiusOf(size.width, size.height)
private fun Density.radiusOf(width: Float, height: Float) = (min(width, height) / 2 - 8 * density).coerceAtLeast(0f)

@Composable
private fun SunburstDrawing(root: Slice, at: Slice, selected: Slice?, spot: SunburstSpot, modifier: Modifier) {
    val calm = LocalReduceMotion.current
    val colours = mapColours()
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val labels = remember(measurer, colours.words) { SliceLabels(measurer, colours.words) }
    val by = spot.by
    // The slice it opens to grows from where it was; another way to divide starts afresh.
    var sight by remember(by) { mutableStateOf(Sight(at.start, at.end)) }
    LaunchedEffect(by, at.start, at.end, calm) {
        val from = sight
        val to = Sight(at.start, at.end)
        if (!calm && from != to) {
            Animatable(0f).animateTo(1f, tween(OPEN_MS, easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f))) {
                sight = Sight(from.from + (to.from - from.from) * value, from.to + (to.to - from.to) * value)
            }
        }
        sight = to
    }
    val now by rememberUpdatedState(at)
    Canvas(modifier.pointerInput(root) { sunburstTaps({ now }, spot) }) { drawSunburst(at, selected, by, sight, colours, labels) }
}

/** Only taps: a swipe over the rings scrolls the page. */
private suspend fun PointerInputScope.sunburstTaps(at: () -> Slice, spot: SunburstSpot) = detectTapGestures { p ->
    val now = at()
    val radius = radiusOf(size.width.toFloat(), size.height.toFloat())
    val s = hitSlice(now, spot.by, radius.toDouble(), (p.x - size.width / 2f).toDouble(), (p.y - size.height / 2f).toDouble()) ?: return@detectTapGestures
    // A book's slice too thin to be meant by a tap opens what holds it.
    val thin = s.placed != null && s.up !== now && (s.end - s.start) / (now.end - now.start) * TURN * radius < 9 * density
    spot.pick(if (thin) s.up ?: s else s, now)
}

/** The names on the slices, laid out once for each size and room. */
private class SliceLabels(private val measurer: TextMeasurer, private val words: FontFamily?) {
    private data class Key(val name: String, val size: Int, val bold: Boolean, val room: Int, val two: Boolean)

    private val lines = HashMap<Key, List<TextLayoutResult>>()
    private val letters = HashMap<Triple<Char, Int, Boolean>, Float>()

    fun measure(text: String, style: TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1)

    private fun style(density: Density, size: Int, bold: Boolean) =
        TextStyle(fontFamily = words, fontSize = with(density) { size.dp.toSp() }, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)

    /** Letter by letter: close enough to choose where to cut, and quick for hundreds of names. */
    fun width(text: String, density: Density, size: Int, bold: Boolean): Float = text.sumOf { c ->
        letters.getOrPut(Triple(c, size, bold)) { measure(c.toString(), style(density, size, bold)).size.width.toFloat() }.toDouble()
    }.toFloat()

    fun of(name: String, density: Density, size: Int, bold: Boolean, room: Float, two: Boolean): List<TextLayoutResult> =
        lines.getOrPut(Key(name, size, bold, room.toInt(), two)) {
            labelLines(name, room, two) { width(it, density, size, bold) }.map { measure(it, style(density, size, bold)) }
        }
}

private fun DrawScope.drawSunburst(at: Slice, selected: Slice?, by: SunburstBy, sight: Sight, c: MapColours, labels: SliceLabels) {
    val radius = radius()
    val edges = ringEdges(at, by, radius.toDouble()).map { it.toFloat() }
    fun share(v: Double) = ((v - sight.from) / (sight.to - sight.from)).coerceIn(0.0, 1.0).toFloat()
    translate(center.x, center.y) {
        fun ring(slices: List<Slice>, level: Int) {
            if (level >= edges.size) return
            for (s in slices) {
                val from = share(s.start)
                val to = share(s.end)
                if (to - from < 1e-5f) continue
                drawSlice(s, from * TURN - TURN / 4, to * TURN - TURN / 4, edges[level - 1], edges[level], level == 1, selected, c, labels)
                ring(s.kids, level + 1)
            }
        }
        // While it turns, the neighbours of the open slice are still in sight.
        ring((at.up?.kids ?: listOf(at)).flatMap { it.kids }, 1)
        drawMiddle(at, edges[0], c, labels)
    }
}

/** A piece of a ring, from angle [a] to [z] in radians. A whole ring stops just short of a turn, or it would be nothing. */
private fun piece(a: Float, z: Float, inner: Float, outer: Float): Path = Path().apply {
    val start = a * 360 / TURN
    val sweep = ((z - a) * 360 / TURN).coerceAtMost(359.99f)
    arcTo(Rect(Offset.Zero, outer), start, sweep, forceMoveTo = true)
    arcTo(Rect(Offset.Zero, inner), start + sweep, -sweep, forceMoveTo = false)
    close()
}

private fun DrawScope.drawSlice(
    s: Slice, a: Float, z: Float, inner: Float, outer: Float, first: Boolean, selected: Slice?, c: MapColours, labels: SliceLabels,
) {
    val middle = (inner + outer) / 2
    val arc = (z - a) * middle / density
    val deep = (outer - inner) / density
    val book = s.placed?.book
    val alpha = if (selected != null && s !== selected && book != null) 0.35f else 1f
    val shape = piece(a, z, inner + density, outer - density)
    drawPath(shape, if (book != null) (if (c.edge != null) c.ink else Color(coverColorArgb(book.title))) else if (first) c.first else c.ring, alpha)
    drawPath(shape, if (s === selected) c.ink else c.edge.takeIf { book == null } ?: c.paper, alpha, Stroke((if (arc > 8) 2f else 0.6f) * density))
    if (arc <= 10) return
    val ink = if (book != null) SpineText else if (first) c.onFirst else c.ink
    val size = if (arc > 16) 13 else if (arc > 12) 11 else 10
    val bold = book == null
    val turn = (a + z) / 2
    rotateRad(turn, Offset.Zero) {
        translate(middle, 0f) {
            if (book == null && deep > 18 && arc * density > labels.width(s.name, this, size, bold) + 10 * density) {
                // Along the ring, never upside down.
                rotateRad(if (sin(turn) > 0.02f) -TURN / 4 else TURN / 4, Offset.Zero) {
                    drawLines(labels.of(s.name, this, size, bold, Float.MAX_VALUE, two = false), ink, alpha)
                }
            } else {
                rotateRad(if (cos(turn) < 0) TURN / 2 else 0f, Offset.Zero) {
                    drawLines(labels.of(s.name, this, size, bold, (deep - 8) * density, two = book == null && arc > 28), ink, alpha)
                }
            }
        }
    }
}

/** [lines] one under the other, around the origin. */
private fun DrawScope.drawLines(lines: List<TextLayoutResult>, ink: Color, alpha: Float) {
    lines.forEachIndexed { i, line ->
        val y = (i - (lines.size - 1) / 2f) * 13 * density
        drawText(line, ink, Offset(-line.size.width / 2f, y - line.size.height / 2f), alpha)
    }
}

/** What is open, how many books it has, and the way back. */
private fun DrawScope.drawMiddle(at: Slice, inner: Float, c: MapColours, labels: SliceLabels) {
    fun title(size: Int) = TextStyle(fontFamily = c.heads, fontWeight = FontWeight.SemiBold, fontSize = size.dp.toSp())
    fun width(text: String, size: Int) = labels.measure(text, title(size)).size.width
    var size = 16
    val lines = mutableListOf<String>()
    for (word in at.say.split(' ')) {
        val joined = lines.lastOrNull()?.let { "$it $word" }
        if (joined != null && width(joined, size) < inner * 1.6f) lines[lines.lastIndex] = joined else lines += word
    }
    while (size > 9 && (lines.any { width(it, size) > inner * 1.7f } || lines.size * size * density > inner)) size--
    val step = (size + 2) * density
    fun line(text: String, style: TextStyle, ink: Color, y: Float) {
        val laid = labels.measure(text, style)
        drawText(laid, ink, Offset(-laid.size.width / 2f, y - laid.size.height / 2f))
    }
    lines.forEachIndexed { i, l -> line(l, title(size), c.ink, (i - lines.size / 2f) * step) }
    val small = TextStyle(fontFamily = c.words, fontSize = 12.dp.toSp())
    val below = lines.size * step / 2
    line(countText(at.count, "book", "books"), small, c.soft, below + 5 * density)
    if (at.up != null) line("‹ Back", small, c.soft, below + 21 * density)
}
