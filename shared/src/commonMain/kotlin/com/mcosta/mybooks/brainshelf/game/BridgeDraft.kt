package com.mcosta.mybooks.brainshelf.game

/** The Bridge chain being built: start, up to [MAX_LINKS] added words, ideally ending at target. */
data class BridgeDraft(val start: String, val target: String, val words: List<String> = listOf(start)) {
    val links: Int get() = words.size - 1
    val last: String get() = words.last()
    val isComplete: Boolean get() = last == target
    val canAdd: Boolean get() = !isComplete && links < MAX_LINKS

    fun add(word: String): BridgeDraft {
        check(canAdd) { "chain is full or complete" }
        require(word !in words) { "$word is already in the chain" }
        return copy(words = words + word)
    }

    fun undo(): BridgeDraft = if (words.size > 1) copy(words = words.dropLast(1)) else this

    companion object {
        const val MAX_LINKS = 4
    }
}
