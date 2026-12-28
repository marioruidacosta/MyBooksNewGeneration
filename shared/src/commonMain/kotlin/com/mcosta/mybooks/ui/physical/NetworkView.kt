package com.mcosta.mybooks.ui.physical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import com.mcosta.mybooks.physical.Dot
import com.mcosta.mybooks.physical.DotKind
import com.mcosta.mybooks.physical.Network
import com.mcosta.mybooks.physical.Placed
import com.mcosta.mybooks.physical.hitDot
import com.mcosta.mybooks.physical.network
import com.mcosta.mybooks.physical.settle
import com.mcosta.mybooks.physical.tick
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import com.mcosta.mybooks.ui.components.coverColorArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds
import com.mcosta.mybooks.ui.look.fieldShape

/** The closest look, in dp for each unit of the drawing. */
private const val CLOSEST = 8f

/** The first steps are a tangle: they are not shown. A big library may need longer than that to calm down. */
private val HIDDEN_START = 120.milliseconds

/** Keeps the spot's network the one of [placed], worked out away from the screen's thread. */
@Composable
internal fun KeepNetwork(placed: List<Placed>, spot: NetworkSpot) {
    val alone = spot.alone
    val of = remember(placed, alone) {
        alone to placed.map { (b, place) -> listOf(b.id, b.title, b.authors, b.tags, b.coverUrl, place.location) }
    }
    LaunchedEffect(of) {
        if (spot.drawn?.of == of) return@LaunchedEffect
        val net = withContext(Dispatchers.Default) { network(placed, alone) }
        spot.camera = null
        spot.drawn = DrawnNetwork(of, net)
    }
}

/** Books linked by their tags and first author: the drawing, its key, and the list that says the same. */
internal fun LazyListScope.networkView(spot: NetworkSpot, total: Int, onSelect: (String?) -> Unit, onOpenBook: (Long) -> Unit) {
    val net = spot.drawn?.net
    item(key = "map", contentType = "map") {
        Box(Modifier.mapFrame("Books linked by author and tag. The list below says the same.").testTag("network")) {
            if (net != null) key(net) { NetworkDrawing(net, spot) }
        }
    }
    if (net == null) return
    item(key = "map-key", contentType = "map-key") { NetworkKey(net, spot) }
    networkList(net, spot, total, onSelect, onOpenBook)
}

private fun books(count: Int) = countText(count, "book", "books")

private fun LazyListScope.networkList(net: Network, spot: NetworkSpot, total: Int, onSelect: (String?) -> Unit, onOpenBook: (Long) -> Unit) {
    fun kind(d: Dot) = if (d.kind == DotKind.TAG) "Tag" else "Author"
    fun rows(dots: List<Dot>) = dots.mapNotNull { d -> d.placed?.let { bookRow(it, onOpenBook) } }
    val dot = net.nodes.firstOrNull { it.key == spot.selected }
    if (dot == null) {
        val alone = when {
            net.alone == 0 -> ""
            spot.alone -> ", ${net.alone} on their own"
            else -> ", ${net.alone} on their own (hidden)"
        }
        mapList(
            title = "What goes together",
            sub = "${books(total)}: ${total - net.alone} linked by an author or a tag$alone.",
            back = null,
            rows = net.nodes.filter { it.kind != DotKind.BOOK }
                .map { MapRow(it.key, it.name, "${kind(it)} · ${books(it.near.size)}") { onSelect(it.key) } },
        )
        return
    }
    val back = MapBack("Back to everything") { onSelect(null) }
    if (dot.kind != DotKind.BOOK) {
        mapList(dot.name, "${kind(dot)} · ${books(dot.near.size)}", back, rows(dot.near))
        return
    }
    val linked = dot.near.flatMap { it.near }.distinct() - dot
    mapList(
        title = dot.name,
        sub = if (linked.isEmpty()) "No other book shares its author or tags"
        else "Linked to ${countText(linked.size, "other book", "other books")} by ${dot.near.joinToString(", ") { it.name }}",
        back = back,
        rows = rows(listOf(dot) + linked),
    )
}

@Composable
private fun NetworkKey(net: Network, spot: NetworkSpot) {
    val colours = mapColours()
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((colour, name) in listOf(colours.tag to "Tag", colours.author to "Author with 2 or more books")) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(12.dp).background(colour, CircleShape).border(2.dp, colours.edge ?: colour, CircleShape))
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = soft)
                }
            }
        }
        if (net.alone > 0) {
            Row(
                Modifier.fillMaxWidth().toggleable(spot.alone, role = Role.Checkbox) { spot.alone = it }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(spot.alone, onCheckedChange = null)
                Text(
                    if (net.alone == 1) "Show the book on its own" else "Show the ${net.alone} books on their own",
                    style = MaterialTheme.typography.bodyMedium, color = soft,
                )
            }
        }
    }
}

/** Where the network is on the screen, and how a finger or the zoom buttons move it. */
private class NetworkStage(val net: Network, val spot: NetworkSpot, val density: Float) {
    var size by mutableStateOf(IntSize.Zero)

    /** The places to draw, x then y of each node; null until the first steps are done. */
    var shown by mutableStateOf(if (net.heat < 1) places() else null)

    /** Goes up when a finger stirs a network that had settled. */
    var stirred by mutableIntStateOf(0)

    fun places() = FloatArray(net.nodes.size * 2) { i -> net.nodes[i / 2].let { if (i % 2 == 0) it.x else it.y }.toFloat() }

    val camera: Camera get() = spot.camera ?: whole()

    /** The camera that shows everything. */
    fun whole(): Camera {
        val at = shown ?: return Camera(density, 0f, 0f)
        var left = -1f
        var top = -1f
        var right = 1f
        var bottom = 1f
        for (i in at.indices step 2) {
            left = min(left, at[i])
            right = max(right, at[i])
            top = min(top, at[i + 1])
            bottom = max(bottom, at[i + 1])
        }
        val pad = 48 * density
        val k = min((size.width - pad) / (right - left), (size.height - pad) / (bottom - top)).coerceIn(0.02f * density, 2 * density)
        return Camera(k, size.width / 2f - k * (left + right) / 2, size.height / 2f - k * (top + bottom) / 2)
    }

    fun move(by: Offset) {
        val at = camera
        spot.camera = at.copy(x = at.x + by.x, y = at.y + by.y)
    }

    fun zoom(by: Float, around: Offset = Offset(size.width / 2f, size.height / 2f)) {
        val at = camera
        val least = whole().k
        val k = (at.k * by).coerceIn(least, max(least, CLOSEST * density))
        spot.camera = if (k == least) null
        else Camera(k, around.x - (around.x - at.x) * k / at.k, around.y - (around.y - at.y) * k / at.k)
    }

    /** The zoom buttons: around what is selected, when it is in sight, or else around the middle. */
    fun zoomIn(by: Float) {
        val at = camera
        val s = net.nodes.firstOrNull { it.key == spot.selected }
        val p = s?.let { Offset(it.x.toFloat() * at.k + at.x, it.y.toFloat() * at.k + at.y) }
        if (p == null || p.x < 0 || p.y < 0 || p.x > size.width || p.y > size.height) return zoom(by)
        zoom(by, p)
        // A step towards the middle each time, so its books come into sight around it.
        if (by > 1 && spot.camera != null) move(Offset((size.width / 2f - p.x) / 2, (size.height / 2f - p.y) / 2))
    }

    fun hit(p: Offset): Dot? {
        val at = camera
        return net.hitDot(((p.x - at.x) / at.k).toDouble(), ((p.y - at.y) / at.k).toDouble(), (8 * density / at.k).toDouble())
    }

    fun drag(dot: Dot, to: Offset) {
        val at = camera
        spot.camera = at
        dot.held = ((to.x - at.x) / at.k).toDouble() to ((to.y - at.y) / at.k).toDouble()
        if (net.heat < 0.15) {
            net.heat = 0.3
            stirred++
        }
    }
}

/** One finger moves the drawing or the circle under it, two zoom, a tap selects. The page doesn't scroll meanwhile. */
private suspend fun PointerInputScope.moveNetwork(stage: NetworkStage, onTap: (Dot?) -> Unit) = awaitEachGesture {
    val first = awaitFirstDown(requireUnconsumed = false).position
    var dragged = stage.hit(first)
    var moved = 0f
    var isTap = true
    try {
        while (true) {
            val event = awaitPointerEvent()
            val down = event.changes.filter { it.pressed }
            if (down.isEmpty()) break
            if (down.size > 1) {
                isTap = false
                dragged?.held = null
                dragged = null
                stage.move(event.calculatePan())
                stage.zoom(event.calculateZoom(), event.calculateCentroid())
            } else {
                val change = down.single()
                val step = change.positionChange()
                moved += step.getDistance()
                if (moved > viewConfiguration.touchSlop) isTap = false
                val dot = dragged
                if (!isTap && dot != null) stage.drag(dot, change.position) else if (!isTap) stage.move(step)
            }
            event.changes.forEach { it.consume() }
        }
    } finally {
        dragged?.held = null
    }
    if (isTap) onTap(stage.hit(first))
}

@Composable
private fun NetworkDrawing(net: Network, spot: NetworkSpot) {
    val density = LocalDensity.current.density
    val calm = LocalReduceMotion.current
    val stage = remember(density) { NetworkStage(net, spot, density) }
    val colours = mapColours()
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val narrow = if (stage.size == IntSize.Zero) null else stage.size.width < 600 * density
    LaunchedEffect(stage, narrow, stage.stirred, calm) {
        if (narrow == null) return@LaunchedEffect
        if (net.heat == 1.0 || calm && stage.stirred == 0) {
            // With less motion only the settled drawing shows.
            withContext(Dispatchers.Default) {
                if (!calm) net.settle(narrow, HIDDEN_START)
                while (calm && !net.isSettled) {
                    ensureActive()
                    net.tick(narrow)
                }
            }
        }
        stage.shown = stage.places()
        while (!net.isSettled) {
            withFrameNanos {}
            withContext(Dispatchers.Default) { net.tick(narrow) }
            stage.shown = stage.places()
        }
    }
    LoadCovers(net, spot)
    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().onSizeChanged { stage.size = it }
                .pointerInput(stage) { moveNetwork(stage) { spot.selected = it?.key } },
        ) { drawNetwork(stage, colours, measurer) }
        Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ZoomButton(Icons.Filled.Add, "Zoom in") { stage.zoomIn(1.4f) }
            ZoomButton(Icons.Filled.Remove, "Zoom out") { stage.zoomIn(1 / 1.4f) }
            ZoomButton(Icons.Filled.OpenInFull, "Show everything") { spot.camera = null }
        }
    }
}

@Composable
private fun ZoomButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = fieldShape(8.dp)
    Surface(onClick, Modifier.size(48.dp).border(1.dp, c.outline, shape), shape = shape, color = c.background, contentColor = c.onBackground) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(20.dp)) }
    }
}

/** Loads the covers that are missing, a few at a time; until then, and without one, a book is its cloth's colour. */
@Composable
private fun LoadCovers(net: Network, spot: NetworkSpot) {
    val urls = remember(net) { net.nodes.mapNotNull { n -> n.placed?.book?.coverUrl?.takeIf { it.isNotBlank() } }.distinct() }
    if (urls.isEmpty()) return
    val store = LocalCoverStore.current
    val context = LocalPlatformContext.current
    LaunchedEffect(urls) {
        val few = Semaphore(6)
        for (url in urls) if (url !in spot.covers) launch {
            few.withPermit { smallCover(context, store.imageModel(url)) }?.let { spot.covers[url] = it }
        }
    }
}

/** A cover small enough to keep hundreds; it stays out of the memory cache, which holds the ones the other screens show. */
private suspend fun smallCover(context: PlatformContext, model: String?): Painter? {
    if (model == null) return null
    val request = ImageRequest.Builder(context).data(model).size(96, 144).scale(Scale.FILL).precision(Precision.EXACT)
        .memoryCachePolicy(CachePolicy.DISABLED).build()
    return (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.asPainter(context)
}

private const val FAINT = 0.14f

private fun DrawScope.drawNetwork(stage: NetworkStage, c: MapColours, measurer: TextMeasurer) {
    val at = stage.shown ?: return
    val camera = stage.camera
    val k = camera.k
    // One unit of the drawing in dp.
    val z = k / density
    fun place(n: Dot) = Offset(at[n.index * 2] * k + camera.x, at[n.index * 2 + 1] * k + camera.y)
    val selected = stage.net.nodes.firstOrNull { it.key == stage.spot.selected }
    val lit = selected?.let { it.near.toSet() + it }
    clipRect {
        for (l in stage.net.links) {
            val on = lit == null || l.book === selected || l.hub === selected
            drawLine(
                c.edge ?: if (l.hub.kind == DotKind.TAG) c.tag else c.author, place(l.book), place(l.hub), sqrt(z) * density,
                alpha = if (!on) 0.08f else if (lit != null) 0.9f else 0.5f,
            )
        }
        val sight = Rect(Offset.Zero, size).inflate(50 * k)
        for (n in stage.net.nodes) {
            val p = place(n)
            if (p !in sight) continue
            val alpha = if (lit != null && n !in lit) FAINT else 1f
            val r = n.r.toFloat() * k
            if (n.placed != null) drawBook(n, p, k, alpha, stage.spot.covers, c)
            else {
                drawCircle(if (n.kind == DotKind.TAG) c.tag else c.author, r, p, alpha)
                drawCircle(c.edge ?: c.paper, r, p, alpha, Stroke(2 * k))
            }
            if (n === selected) {
                val line = Stroke(2 * density)
                if (n.placed != null) drawRect(c.ink, p - Offset(8 * k, 11 * k), Size(16 * k, 22 * k), style = line)
                else drawCircle(c.ink, r + 3 * k, p, style = line)
            }
        }
        drawNames(stage.net, selected, lit, z, k, ::place, c, measurer)
    }
}

private fun DrawScope.drawBook(n: Dot, p: Offset, k: Float, alpha: Float, covers: Map<String, Painter>, c: MapColours) {
    val book = n.placed?.book ?: return
    val box = Size(14 * k, 20 * k)
    val corner = p - Offset(box.width / 2, box.height / 2)
    val cover = covers[book.coverUrl]
    if (cover == null || cover.intrinsicSize.minDimension <= 0) drawRect(if (c.edge != null) c.ink else Color(coverColorArgb(book.title)), corner, box, alpha)
    else {
        // The middle of it, as wide or as high as the box.
        val by = max(box.width / cover.intrinsicSize.width, box.height / cover.intrinsicSize.height)
        val whole = cover.intrinsicSize * by
        clipRect(corner.x, corner.y, corner.x + box.width, corner.y + box.height) {
            translate(p.x - whole.width / 2, p.y - whole.height / 2) { with(cover) { draw(whole, alpha) } }
        }
    }
    drawRect(c.paper, corner, box, alpha, Stroke(k))
}

private val TagName = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
private val AuthorName = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
private val BookName = TextStyle(fontSize = 12.sp)

/** The names that fit, the most important first; the closer the look, the more of them. */
private fun DrawScope.drawNames(
    net: Network, selected: Dot?, lit: Set<Dot>?, z: Float, k: Float, place: (Dot) -> Offset, c: MapColours, measurer: TextMeasurer,
) {
    fun rank(n: Dot) = (if (n === selected) 1_000_000 else if (n.kind == DotKind.TAG) 100_000 else 0) + (if (n.kind == DotKind.BOOK) 0 else n.near.size)
    val sight = Rect(Offset.Zero, size)
    val named = net.nodes.filter { n ->
        val meant = if (lit != null) n in lit else n.kind == DotKind.TAG || n.kind == DotKind.AUTHOR && (n.near.size >= 5 || z > 0.9f) || z > 2.4f
        meant && place(n) in sight
    }.sortedByDescending(::rank)
    val halo = Stroke(4 * density, join = StrokeJoin.Round)
    val edge = 4 * density
    val used = mutableListOf<Rect>()
    for (n in named) {
        val style = when (n.kind) {
            DotKind.TAG -> TagName.copy(fontFamily = c.heads)
            DotKind.AUTHOR -> AuthorName.copy(fontFamily = c.words)
            DotKind.BOOK -> BookName.copy(fontFamily = c.words)
        }
        val name = if (n.kind == DotKind.BOOK && n.name.length > 24) n.name.take(23).trimEnd() + "…" else n.name
        val text = measurer.measure(name, style, softWrap = false, maxLines = 1)
        val p = place(n)
        val y = p.y + if (n.kind == DotKind.TAG) 0f else n.r.toFloat() * k + 2 * density + text.size.height / 2f
        if (y < 0 || y > size.height) continue
        // Whole names: moved in from the edges, and from under the zoom buttons.
        val half = text.size.width / 2f + 3 * density
        val right = size.width - if (y > size.height - 172 * density) 60 * density else edge
        val x = max(half + edge, min(right - half, p.x))
        val box = Rect(x - half, y - text.size.height / 2f, x + half, y + text.size.height / 2f)
        if (used.any { it.overlaps(box) }) continue
        used += box
        val corner = Offset(x - text.size.width / 2f, box.top)
        drawText(text, c.paper, corner, drawStyle = halo)
        // Said out loud: a text keeps the style it was last drawn in.
        drawText(text, c.ink, corner, drawStyle = Fill)
    }
}
