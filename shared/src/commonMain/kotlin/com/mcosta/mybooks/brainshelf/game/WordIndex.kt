package com.mcosta.mybooks.brainshelf.game

/** Autocomplete over a word list: prefix matches, common words first, then alphabetical. */
class WordIndex(all: List<String>, private val common: Set<String>) {
    private val sorted: Array<String> = all.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        .distinct().sorted().toTypedArray()

    fun suggest(prefix: String, limit: Int = 8): List<String> {
        val p = prefix.trim().lowercase()
        if (p.isEmpty()) return emptyList()
        val matches = ArrayList<String>()
        var i = lowerBound(p)
        while (i < sorted.size && sorted[i].startsWith(p)) matches.add(sorted[i++])
        // sortedBy is stable, so each group stays alphabetical.
        return matches.sortedBy { it !in common }.take(limit)
    }

    operator fun contains(word: String): Boolean {
        val w = word.trim().lowercase()
        val i = lowerBound(w)
        return i < sorted.size && sorted[i] == w
    }

    /** Index of the first word >= [key]. */
    private fun lowerBound(key: String): Int {
        var lo = 0
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sorted[mid] < key) lo = mid + 1 else hi = mid
        }
        return lo
    }
}
