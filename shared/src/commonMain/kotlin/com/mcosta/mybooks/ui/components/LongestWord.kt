package com.mcosta.mybooks.ui.components

import kotlin.math.max

private const val NARROW = "iljtfrIJ.,;:'’!|()"
private const val WIDE = "mwMWÆŒ—"

/** Letters clearly narrower or wider than the rest, as parts of an ordinary letter's width; every typeface the looks use is near these. */
private fun width(c: Char): Float = when {
    c in NARROW -> 0.6f
    c in WIDE -> 1.5f
    c.isUpperCase() || c.isDigit() -> 1.2f
    else -> 1f
}

/** How long the longest word of a title is, in ordinary letters, as on the website (longestWord.ts). A line can end after a hyphen, so that ends a word too. */
internal fun longestWord(title: String): Float {
    var longest = 1f
    var word = 0f
    for (c in title) {
        if (c.isWhitespace()) word = 0f else word += width(c)
        longest = max(longest, word)
        if (c in "-–—/") word = 0f
    }
    return longest
}
