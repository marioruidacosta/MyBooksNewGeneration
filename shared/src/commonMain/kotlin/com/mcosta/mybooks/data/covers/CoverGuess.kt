package com.mcosta.mybooks.data.covers

/** A line of text read off a cover photo, top to bottom, with the height of its letters in pixels. */
data class CoverLine(val text: String, val height: Int)

/** A line this much shorter than the tallest isn't part of the title. */
private const val TITLE_HEIGHT_SHARE = 0.75

/** Little words of names and titles, left in small letters ("Eça de Queirós", "O Crime do Padre Amaro"). */
private val SMALL_WORDS = setOf(
    "a", "o", "as", "os", "e", "de", "da", "do", "das", "dos", "em", "na", "no", "nas", "nos", "um", "uma",
    "the", "of", "and", "in", "on", "to", "for", "an", "van", "von", "der", "den", "di", "du", "del", "la", "le", "y",
)

private fun letters(text: String) = text.count { it.isLetter() }

/** Mostly letters: a line of words, not a price, a code or a smudge. */
private fun isWords(text: String) = letters(text) >= 2 && letters(text) * 2 >= text.count { !it.isWhitespace() }

/** A cover in capitals ("O PRIMO BASÍLIO") written as a title ("O Primo Basílio"); a line with small letters stays. */
private fun asWritten(text: String): String {
    if (text.any { it.isLowerCase() }) return text
    return text.split(Regex("\\s+")).filter { it.isNotEmpty() }.mapIndexed { i, word ->
        val lower = word.lowercase()
        if (i > 0 && lower in SMALL_WORDS) lower else lower.replaceFirstChar { it.uppercaseChar() }
    }.joinToString(" ")
}

/** 2 to 4 capitalised words, with only little words between them, and no digits: a person's name. */
private fun isNameLike(text: String): Boolean {
    if (text.any { it.isDigit() }) return false
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val names = words.filter { it.first().isUpperCase() }
    return names.size in 2..4 && words.all { it.first().isUpperCase() || it.lowercase() in SMALL_WORDS }
}

/**
 * A first guess at the title and author from the lines read off a front cover; both are shown for the reader to
 * correct. The title is the tallest line of words, with the lines just above and below it in nearly the same size;
 * the author is the tallest other line that looks like a name. Blank when nothing fits.
 */
fun guessTitleAuthor(lines: List<CoverLine>): Pair<String, String> {
    val words = lines.map { it.copy(text = it.text.trim()) }.filter { isWords(it.text) }
    if (words.isEmpty()) return "" to ""
    val tallest = words.indices.maxBy { words[it].height }
    val tall = { i: Int -> words[i].height >= words[tallest].height * TITLE_HEIGHT_SHARE }
    var first = tallest
    while (first > 0 && tall(first - 1)) first--
    var last = tallest
    while (last < words.lastIndex && tall(last + 1)) last++
    val title = asWritten((first..last).joinToString(" ") { words[it].text })
    val author = words.filterIndexed { i, _ -> i !in first..last }
        .map { it.copy(text = asWritten(it.text)) }
        .filter { isNameLike(it.text) }
        .maxByOrNull { it.height }?.text ?: ""
    return title to author
}
