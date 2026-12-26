package com.mcosta.mybooks.physical

import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.authorKey
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Duration
import kotlin.time.TimeSource

/** What the Network and Sunburst views draw, worked out apart from the drawing. The website's libraryMap.ts does the same. */
data class Placed(val book: Book, val place: ShelfPlace)

/** Of these paper books, the ones on a shelf that exists: by room, bookcase, column and shelf, then left to right. */
fun List<Book>.placedBooks(bookcases: List<Bookcase>): List<Placed> =
    bookcases.byRoom().flatMap { it.second }.flatMap { case ->
        case.columns.flatMapIndexed { c, column ->
            column.shelves.flatMapIndexed { s, shelfId ->
                val place = ShelfPlace(case, c, s, shelfId)
                onShelf(shelfId).map { Placed(it, place) }
            }
        }
    }

private const val NO_TAG = "No tag"
private const val NO_AUTHOR = "Unknown author"

/** The key and name of the book's first author (the others are mostly translators); null when it has none. */
private fun Book.firstAuthor(): Pair<String, String>? {
    val name = authors.substringBefore(',').trim()
    return if (name.isEmpty()) null else authorKey(name).ifEmpty { name } to name
}

// ---------- Network ----------

enum class DotKind { BOOK, TAG, AUTHOR }

/** A book, or a circle for the tag or author that two or more books share. */
class Dot(
    val key: String,
    val kind: DotKind,
    val name: String,
    val r: Double,
    /** How hard it pushes the others away. */
    val push: Double,
    val placed: Placed? = null,
) {
    val near = mutableListOf<Dot>()
    /** Its place in [Network.nodes]. */
    var index = 0
        internal set
    var x = 0.0
    var y = 0.0
    var vx = 0.0
    var vy = 0.0

    /** Where a finger holds it. */
    var held: Pair<Double, Double>? = null
}

class Link(val book: Dot, val hub: Dot) {
    var length = 0.0
    var strength = 0.0
    var share = 0.0
}

/** [alone]: how many books share neither tag nor first author. */
class Network(val nodes: List<Dot>, val links: List<Link>, val alone: Int) {
    /** From 1 to 0 as the drawing settles. */
    var heat = 1.0
    val isSettled: Boolean get() = heat <= SETTLED
}

private const val COOL = 0.978
private const val SETTLED = 0.012

/** The books and what links them: their tags and first author. */
fun network(placed: List<Placed>, showAlone: Boolean): Network {
    val authors = placed.map { it.book.firstAuthor() }
    val nodes = mutableListOf<Dot>()
    fun hubs(names: List<Pair<String, String>>, make: (key: String, name: String, count: Int) -> Dot): Map<String, Dot> =
        names.groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }.entries
            .sortedByDescending { it.value.size }
            .associate { (key, same) -> key to make(key, same.first(), same.size).also { nodes += it } }
    val tags = hubs(placed.flatMap { p -> p.book.tags.distinct().map { it to it } }) { key, name, count ->
        Dot("tag:$key", DotKind.TAG, name, 9 + sqrt(count.toDouble()) * 2.2, -2600.0)
    }
    val writers = hubs(authors.filterNotNull()) { key, name, count ->
        Dot("author:$key", DotKind.AUTHOR, name, 5 + sqrt(count.toDouble()) * 2.6, -260.0)
    }
    val links = mutableListOf<Link>()
    var alone = 0
    placed.forEachIndexed { i, p ->
        val near = p.book.tags.distinct().mapNotNull { tags[it] } + listOfNotNull(authors[i]?.let { writers[it.first] })
        if (near.isEmpty()) alone++
        if (near.isEmpty() && !showAlone) return@forEachIndexed
        val node = Dot("book:${p.book.id}", DotKind.BOOK, p.book.title, 10.0, if (near.isEmpty()) -14.0 else -34.0, p)
        node.near += near
        nodes += node
        for (hub in near) {
            hub.near += node
            links += Link(node, hub)
        }
    }
    // A spiral to start from, so the same library always settles the same way.
    nodes.forEachIndexed { i, n ->
        val r = 11 * sqrt(i + 0.5)
        val a = i * PI * (3 - sqrt(5.0))
        n.index = i
        n.x = r * cos(a)
        n.y = r * sin(a)
    }
    for (l in links) {
        val isTag = l.hub.kind == DotKind.TAG
        val size = l.hub.near.size
        l.length = if (isTag) 40 + size * 0.9 else 20 + size * 1.7
        l.share = l.book.near.size.toDouble() / (l.book.near.size + size)
        // An author holds a book closer than a tag does.
        val loose = if (isTag && l.book.near.any { it.kind == DotKind.AUTHOR }) 0.3 else 1.0
        l.strength = loose / min(l.book.near.size, size)
    }
    return Network(nodes, links, alone)
}

/** One step: links pull, everything pushes everything else away, and all lean to the middle (more from the sides when [narrow]). */
fun Network.tick(narrow: Boolean) {
    heat *= COOL
    val heat = heat
    for (l in links) {
        val s = l.book
        val t = l.hub
        val dx = t.x + t.vx - s.x - s.vx
        val dy = t.y + t.vy - s.y - s.vy
        val d = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }
        val f = (d - l.length) / d * heat * l.strength
        t.vx -= dx * f * l.share
        t.vy -= dy * f * l.share
        s.vx += dx * f * (1 - l.share)
        s.vy += dy * f * (1 - l.share)
    }
    for (i in nodes.indices) {
        val a = nodes[i]
        for (j in i + 1 until nodes.size) {
            val b = nodes[j]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val q = max(30.0, dx * dx + dy * dy)
            if (q > 360_000) continue
            val w = heat / q
            a.vx += dx * b.push * w
            a.vy += dy * b.push * w
            b.vx -= dx * a.push * w
            b.vy -= dy * a.push * w
            val need = a.r + b.r + 4
            if (q < need * need) {
                val d = sqrt(q)
                val f = (need - d) / d * 0.35
                a.vx -= dx * f
                a.vy -= dy * f
                b.vx += dx * f
                b.vy += dy * f
            }
        }
    }
    for (n in nodes) {
        n.vx = (n.vx - n.x * 0.045 * heat * (if (narrow) 1.35 else 0.8)) * 0.6
        n.vy = (n.vy - n.y * 0.045 * heat) * 0.6
        val held = n.held
        if (held != null) {
            n.x = held.first
            n.y = held.second
            n.vx = 0.0
            n.vy = 0.0
        } else {
            n.x += n.vx
            n.y += n.vy
        }
    }
}

/** Steps until it settles, for at most [within]. */
fun Network.settle(narrow: Boolean, within: Duration = Duration.INFINITE) {
    val start = TimeSource.Monotonic.markNow()
    while (!isSettled && start.elapsedNow() < within) tick(narrow)
}

/** The book or circle at that point of the drawing, at most [slack] from its edge. */
fun Network.hitDot(x: Double, y: Double, slack: Double): Dot? =
    nodes.minByOrNull { hypot(it.x - x, it.y - y) - it.r }?.takeIf { hypot(it.x - x, it.y - y) - it.r < slack }

// ---------- Sunburst ----------

enum class SunburstBy(val label: String) { PLACE("By place"), TAG("By tag") }

/** A slice of the rings: [start] to [end] of a turn, clockwise from twelve o'clock. [say] is its name in full. */
class Slice(val key: String, val name: String, val say: String, val kids: List<Slice>, val placed: Placed? = null) {
    val count: Int = if (placed != null) 1 else kids.sumOf { it.count }
    var up: Slice? = null
        private set
    var start = 0.0
        private set
    var end = 1.0
        private set

    /** How many rings there are around it. */
    val rings: Int get() = if (kids.isEmpty()) 0 else 1 + kids.first().rings

    /** It and everything in it. */
    val all: Sequence<Slice> get() = sequenceOf(this) + kids.asSequence().flatMap { it.all }

    fun find(key: String?): Slice? = all.firstOrNull { it.key == key }

    /** Gives everything in it its share of the turn, of [total] books. */
    internal fun lay(total: Int) {
        var from = start
        for (k in kids) {
            k.up = this
            k.start = from
            from += k.count.toDouble() / total
            k.end = from
            k.lay(total)
        }
    }
}

/** The library as rings: bookcase, column, shelf, books; or tag, author, books. */
fun sunburst(placed: List<Placed>, by: SunburstBy): Slice {
    fun leaves(items: List<Placed>) = items.map { Slice("book:${it.book.id}", it.book.title, it.book.title, emptyList(), it) }
    val root = when (by) {
        SunburstBy.PLACE -> {
            val cases = placed.groupBy { it.place.bookcase.id }.map { (id, inCase) ->
                val name = inCase.first().place.bookcase.name
                Slice("case:$id", name, name, inCase.groupBy { it.place.column }.map { (c, inColumn) ->
                    val letter = inColumn.first().place.label.take(1)
                    Slice("column:$id:$c", letter, "Column $letter", inColumn.groupBy { it.place.shelfId }.map { (shelfId, onShelf) ->
                        val label = onShelf.first().place.label
                        Slice("shelf:$shelfId", label, "Shelf $label", leaves(onShelf))
                    })
                })
            }
            cases.singleOrNull() ?: Slice("home", "Home", "Home", cases)
        }
        SunburstBy.TAG -> {
            val tags = placed.groupBy { it.book.tags.firstOrNull() }.entries
                .sortedWith(compareBy({ it.key == null }, { -it.value.size }))
            Slice("tags", "Tags", "Tags", tags.map { (tag, tagged) ->
                val key = if (tag == null) "tag:" else "tag:t:$tag"
                val name = tag ?: NO_TAG
                Slice(key, name, name, tagged.groupBy({ it.book.firstAuthor()?.first.orEmpty() }, { it }).entries
                    .sortedByDescending { it.value.size }
                    .map { (author, theirs) ->
                        val who = theirs.first().book.firstAuthor()?.second ?: NO_AUTHOR
                        Slice("$key|$author", who, who, leaves(theirs))
                    })
            })
        }
    }
    root.lay(root.count)
    return root
}

/** The edges of the rings around [at], from the centre's edge to [radius]. Tag names are long, so theirs is the widest ring. */
fun ringEdges(at: Slice, by: SunburstBy, radius: Double): List<Double> {
    val inner = radius * 0.26
    val count = at.rings
    val parts = if (by == SunburstBy.TAG && count == 3) listOf(0.0, 0.6, 0.78, 1.0) else List(count + 1) { if (count == 0) 0.0 else it.toDouble() / count }
    return parts.map { inner + (radius - inner) * it }
}

/** The slice at ([dx], [dy]) from the centre while [at] is open; [at] itself in the middle. */
fun hitSlice(at: Slice, by: SunburstBy, radius: Double, dx: Double, dy: Double): Slice? {
    val edges = ringEdges(at, by, radius)
    val r = hypot(dx, dy)
    if (r < edges[0]) return at
    if (r > radius) return null
    val level = max(1, edges.indexOfFirst { r <= it })
    val turn = (atan2(dy, dx) / (PI * 2) + 1.25) % 1
    val where = at.start + turn * (at.end - at.start)
    var found: Slice? = at
    repeat(level) { found = found?.let { f -> f.kids.firstOrNull { where < it.end } ?: f.kids.lastOrNull() } }
    return found
}

private val camel = Regex("(\\p{Ll})(\\p{Lu})")

/** [name] in [room]: cut with "…" when too long, on two lines when it can ([two]); nothing when too little would show. */
fun labelLines(name: String, room: Float, two: Boolean, width: (String) -> Float): List<String> {
    fun cut(text: String): String {
        var t = text
        while (t.length > 2 && width(t) > room) t = t.removeSuffix("…").dropLast(1).trimEnd() + "…"
        return if (t == text || t.length > 4) t else ""
    }
    // "PortugueseClassics" can break before its capital.
    val words = name.replace(camel, "$1 $2").split(' ')
    if (!two || words.size < 2 || width(name) <= room) return listOf(cut(name)).filter { it.isNotEmpty() }
    val half = (words.size + 1) / 2
    return listOf(words.take(half), words.drop(half)).map { cut(it.joinToString(" ")) }.filter { it.isNotEmpty() }
}
