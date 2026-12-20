package com.mcosta.mybooks.brainshelf.game

/**
 * The Shelf Order arrangement being edited. [locked] maps a position to the book fixed there by a hint.
 * A locked book never moves, and a move lifts a book out and drops it in at [move]'s target,
 * with the books in between sliding past any locked slot.
 */
data class ShelfDraft(val order: List<String>, val locked: Map<Int, String> = emptyMap()) {
    fun move(from: Int, to: Int): ShelfDraft {
        if (from == to || from !in order.indices || to !in order.indices) return this
        if (from in locked || to in locked) return this
        val free = order.indices.filter { it !in locked }
        val moving = order.filterIndexed { i, _ -> i !in locked }.toMutableList()
        val book = moving.removeAt(free.indexOf(from))
        moving.add(free.indexOf(to), book)
        val next = order.toMutableList()
        free.forEachIndexed { k, pos -> next[pos] = moving[k] }
        return copy(order = next)
    }
}
