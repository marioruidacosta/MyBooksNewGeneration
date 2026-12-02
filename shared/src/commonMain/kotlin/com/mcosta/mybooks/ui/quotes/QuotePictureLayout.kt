package com.mcosta.mybooks.ui.quotes

import kotlin.math.ceil
import kotlin.math.max

/*
 * Where everything goes on a quote's picture: the shape grows from 4:5 to 9:16 before the quote's type gets smaller, and
 * the quote is never cut. Pure, so the arithmetic is tested; the website's web/src/quotes/pictureLayout.ts is the same,
 * number for number.
 */

enum class PictureFont { QUOTE, TITLE, AUTHOR }

/** How wide [text] is in pixels, in [font] at [size] px. */
fun interface PictureMeasure {
    fun width(text: String, font: PictureFont, size: Float): Float
}

/** The picture's numbers, in pixels of the 1080-wide picture. */
object QuotePicture {
    const val WIDTH = 1080
    const val MIN_HEIGHT = 1350
    const val STORY_HEIGHT = 1920
    const val BAND = 28
    const val MARGIN_X = 96
    const val MARGIN_TOP = 120
    const val MARGIN_BOTTOM = 96
    const val QUOTE_SIZE = 54
    const val QUOTE_STEP = 4
    const val QUOTE_FLOOR = 30
    const val QUOTE_LINE_HEIGHT = 1.4
    const val GAP = 64
    const val COVER_WIDTH = 120
    const val COVER_HEIGHT = 180
    const val COVER_GAP = 40
    const val TITLE_SIZE = 38
    const val AUTHOR_SIZE = 32
    const val CREDIT_LINE_HEIGHT = 1.3
    const val CREDIT_GAP = 8
    const val CREDIT_MAX_LINES = 2
    const val MARK_SIZE = 26
    const val MARK_INSET = 40

    /** 1080 less the side margins. */
    const val QUOTE_WIDTH = WIDTH - 2 * MARGIN_X

    /** The quote's width less the cover and its gap. */
    const val CREDIT_WIDTH = QUOTE_WIDTH - COVER_WIDTH - COVER_GAP
}

data class QuotePictureLayout(
    val height: Int,
    val quoteSize: Int,
    val quoteLines: List<String>,
    val titleLines: List<String>,
    val authorLines: List<String>,
    /** Where the first quote line's top is: the content sits centred when the picture is taller than it needs. */
    val top: Int,
)

private const val ELLIPSIS = "…"

/** The spaces JavaScript's `\s` knows (no-break spaces among them), so both apps break a quote alike. */
private val SPACES = Regex("[\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+")

/** The text's letters, a letter outside the basic plane kept whole. */
private fun letters(s: String): List<String> = buildList {
    var i = 0
    while (i < s.length) {
        val n = if (s[i].isHighSurrogate() && i + 1 < s.length) 2 else 1
        add(s.substring(i, i + n))
        i += n
    }
}

/** A word wider than the line, in pieces that each fit (at least one letter each). */
private fun splitWord(word: String, fits: (String) -> Boolean): List<String> {
    val out = mutableListOf<String>()
    var piece = ""
    for (c in letters(word)) {
        if (piece.isNotEmpty() && !fits(piece + c)) {
            out += piece
            piece = ""
        }
        piece += c
    }
    if (piece.isNotEmpty()) out += piece
    return out
}

/** [text] in lines no wider than [width]: by words, the text's own line breaks kept, a word too wide split. */
private fun wrap(text: String, width: Int, measure: (String) -> Float): List<String> {
    val fits = { s: String -> measure(s) <= width }
    val lines = mutableListOf<String>()
    for (paragraph in text.split('\n')) {
        var line = ""
        for (word in paragraph.split(SPACES).filter { it.isNotEmpty() }) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (fits(next)) {
                line = next
                continue
            }
            if (line.isNotEmpty()) lines += line
            if (fits(word)) {
                line = word
                continue
            }
            val pieces = splitWord(word, fits)
            lines += pieces.dropLast(1)
            line = pieces.last()
        }
        lines += line
    }
    return lines
}

/** At most [max] lines; past that, the last one kept ends in "…" (and still fits). */
private fun clip(lines: List<String>, max: Int, width: Int, measure: (String) -> Float): List<String> {
    if (lines.size <= max) return lines
    val kept = lines.take(max).toMutableList()
    var last = kept[max - 1]
    while (last.isNotEmpty() && measure(last + ELLIPSIS) > width) {
        val space = last.lastIndexOf(' ')
        last = if (space > 0) last.substring(0, space) else letters(last).dropLast(1).joinToString("")
    }
    kept[max - 1] = last + ELLIPSIS
    return kept
}

fun layoutQuotePicture(text: String, title: String, authors: String, page: Int?, measure: PictureMeasure): QuotePictureLayout {
    val p = QuotePicture
    fun credit(s: String, font: PictureFont, size: Int): List<String> {
        val m = { x: String -> measure.width(x, font, size.toFloat()) }
        return clip(wrap(s, p.CREDIT_WIDTH, m), p.CREDIT_MAX_LINES, p.CREDIT_WIDTH, m)
    }
    val titleLines = credit(title, PictureFont.TITLE, p.TITLE_SIZE)
    val authorLine = if (page == null) authors else "$authors · p. $page"
    val authorLines = if (authorLine.isBlank()) emptyList() else credit(authorLine, PictureFont.AUTHOR, p.AUTHOR_SIZE)
    val creditHeight = max(
        p.COVER_HEIGHT.toDouble(),
        titleLines.size * p.TITLE_SIZE * p.CREDIT_LINE_HEIGHT + p.CREDIT_GAP + authorLines.size * p.AUTHOR_SIZE * p.CREDIT_LINE_HEIGHT,
    )

    class Fit(val size: Int, val lines: List<String>, val needed: Int)
    fun at(size: Int): Fit {
        val lines = wrap(text.trim(), p.QUOTE_WIDTH) { measure.width(it, PictureFont.QUOTE, size.toFloat()) }
        val content = ceil(lines.size * size * p.QUOTE_LINE_HEIGHT + p.GAP + creditHeight).toInt()
        return Fit(size, lines, p.BAND + p.MARGIN_TOP + content + p.MARGIN_BOTTOM)
    }

    var size = p.QUOTE_SIZE
    var chosen = at(size)
    while (chosen.needed > p.STORY_HEIGHT && size - p.QUOTE_STEP >= p.QUOTE_FLOOR) {
        size -= p.QUOTE_STEP
        chosen = at(size)
    }
    val height = max(chosen.needed, p.MIN_HEIGHT)
    return QuotePictureLayout(
        height = height,
        quoteSize = chosen.size,
        quoteLines = chosen.lines,
        titleLines = titleLines,
        authorLines = authorLines,
        top = p.BAND + p.MARGIN_TOP + (height - chosen.needed) / 2,
    )
}
