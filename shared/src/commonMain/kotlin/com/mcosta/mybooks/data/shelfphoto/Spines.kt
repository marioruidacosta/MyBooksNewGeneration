package com.mcosta.mybooks.data.shelfphoto

import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.authors.catalogTitleKey
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.domain.searchKey

/**
 * A line of text read on a photo of a shelf: where it lies across the shelf ([start] to [end], in the photo's pixels,
 * left to right) and its place in reading order along its spine.
 */
data class ShelfLine(val text: String, val start: Int, val end: Int, val order: Int)

/** The text read on one spine and where the spine lies across the shelf. */
data class Spine(val text: String, val start: Int, val end: Int)

private val Spine.center get() = (start + end) / 2.0

/** Whether two stretches across the shelf are the same spine: they overlap by at least half the narrower one. */
private fun sameSpine(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int): Boolean {
    val overlap = minOf(aEnd, bEnd) - maxOf(aStart, bStart)
    val narrower = minOf(aEnd - aStart, bEnd - bStart).coerceAtLeast(1)
    return overlap * 2 >= narrower
}

/** The lines of one reading of the photo, gathered into spines (lines lying across the same stretch), left to right. */
fun spinesOf(lines: List<ShelfLine>): List<Spine> {
    val groups = mutableListOf<MutableList<ShelfLine>>()
    for (line in lines.sortedBy { (it.start + it.end) / 2.0 }) {
        val group = groups.lastOrNull()
        if (group != null && sameSpine(group.minOf { it.start }, group.maxOf { it.end }, line.start, line.end)) group += line
        else groups += mutableListOf(line)
    }
    return groups.map { g -> Spine(g.sortedBy { it.order }.joinToString(" ") { it.text.trim() }, g.minOf { it.start }, g.maxOf { it.end }) }
}

/** A line read on a photo of a shelf: its box in the photo as taken (upright pixels) and its place in its reading. */
data class PhotoLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val order: Int)

/**
 * The spines in the readings of one photo (each reading a list of lines). Text runs along a spine, so the lines show
 * which way the spines run: mostly tall lines are upright books, whose places go left to right; mostly long low lines
 * are books lying in a pile (or the phone held sideways), whose places go top to bottom.
 */
fun spinesOfPhoto(readings: List<List<PhotoLine>>): List<Spine> {
    val worded = readings.flatten().filter { line -> line.text.count { it.isLetter() } >= 4 }
    val lying = worded.count { (it.right - it.left) > (it.bottom - it.top) } * 2 > worded.size
    return readings.flatMap { reading ->
        spinesOf(reading.map { if (lying) ShelfLine(it.text, it.top, it.bottom, it.order) else ShelfLine(it.text, it.left, it.right, it.order) })
    }
}

/** The places along the shelf, left to right: the readings of one spine (the photo is read turned both ways) together. */
fun placesOf(spines: List<Spine>): List<List<Spine>> {
    val places = mutableListOf<MutableList<IndexedValue<Spine>>>()
    for (spine in spines.withIndex().sortedBy { it.value.center }) {
        val place = places.lastOrNull()
        if (place != null && sameSpine(place.minOf { it.value.start }, place.maxOf { it.value.end }, spine.value.start, spine.value.end)) place += spine
        else places += mutableListOf(spine)
    }
    // Within a place, the readings stay in the order they were given.
    return places.map { place -> place.sortedBy { it.index }.map { it.value } }
}

private val nonWord = Regex("[^\\p{L}\\p{N}]+")

private fun words(text: String): List<String> = searchKey(text).split(nonWord).filter { it.isNotEmpty() }

/** What to search the catalogues for: the spine's words (numbers and stray marks left out); null when too little was read. */
fun spineQuery(text: String): String? {
    val kept = text.split(Regex("\\s+")).map { it.trim('|', '.', ',', ';', ':', '-', '·', '"', '\'') }.filter { w -> w.any { it.isLetter() } }
    if (kept.none { w -> w.count { it.isLetter() } >= 3 }) return null
    return kept.joinToString(" ")
}

/** Little words that say nothing about which book it is. */
private val LITTLE = setOf(
    "a", "o", "as", "os", "de", "da", "do", "das", "dos", "e", "em", "no", "na", "nos", "nas", "um", "uma", "ao", "aos", "por",
    "para", "com", "the", "of", "and", "an", "in", "on", "to", "for",
)

/**
 * Whether the catalogue's [book] is the one on the spine: every word of a short title (three words or fewer, little words
 * aside) is on it, or three in four of a longer one; and a one-word title needs a word of the first author's name too.
 */
fun spineMatches(spine: String, book: AuthorBook): Boolean = spineMatchesTitle(spine, book)

/** Words in publishers' names that say nothing about which one it is ("Editorial Presença" is Presença). */
private val PUBLISHER_WORDS = setOf(
    "editora", "editorial", "editores", "edicoes", "edicao", "livros", "livraria", "publicacoes", "grupo", "casa",
    "publishing", "publishers", "publisher", "books", "press", "classics", "group", "house", "editions",
)

/** Whether the spine names [publisher] (every telling word of its name), which picks one edition of a title among several. */
fun publisherOnSpine(spine: String, publisher: String?): Boolean {
    val name = words(publisher ?: return false).filter { it.length >= 3 && it !in LITTLE && it !in PUBLISHER_WORDS }
    if (name.isEmpty()) return false
    val onSpine = words(spine).toSet()
    return name.all { it in onSpine }
}

private fun spineMatchesTitle(spine: String, book: AuthorBook): Boolean {
    val onSpine = words(spine).toSet()
    val title = words(catalogTitleKey(book.title)).filter { it.length >= 3 && it !in LITTLE }.distinct()
    if (title.isEmpty()) return false
    val found = title.count { it in onSpine }
    val titleOk = if (title.size <= 3) found == title.size else found * 4 >= title.size * 3
    if (!titleOk) return false
    val authorOk = authorKey(book.authors.substringBefore(',')).split(' ').any { it.length >= 3 && it in onSpine }
    return authorOk || title.size >= 2
}
