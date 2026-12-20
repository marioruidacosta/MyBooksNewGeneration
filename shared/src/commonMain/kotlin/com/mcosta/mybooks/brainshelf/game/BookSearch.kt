package com.mcosta.mybooks.brainshelf.game

import com.mcosta.mybooks.brainshelf.BookChoice
import com.mcosta.mybooks.domain.foldAccents

/** Type-ahead over the First Line choices: every query word must start a word of the title or author. */
object BookSearch {
    fun filter(choices: List<BookChoice>, query: String, limit: Int = 20): List<BookChoice> {
        val wanted = words(query)
        if (wanted.isEmpty()) return emptyList()
        return choices
            .filter { c ->
                val have = words(c.title) + words(c.author)
                wanted.all { w -> have.any { it.startsWith(w) } }
            }
            .take(limit)
    }

    fun normalize(text: String): String =
        foldAccents(text).lowercase()

    /** Apostrophes are dropped first, so "Alice's" and "alices" are the same word. */
    private fun words(text: String): List<String> =
        normalize(text).replace(Regex("['\u2019]"), "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
}
