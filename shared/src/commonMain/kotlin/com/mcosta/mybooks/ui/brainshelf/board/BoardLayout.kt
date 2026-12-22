package com.mcosta.mybooks.ui.brainshelf.board

import com.mcosta.mybooks.brainshelf.BoardRow

/**
 * True when the row at [index] follows a jump in ranks, i.e. the server appended the own row far below the top
 * N. The server ranks with rank(), so a tie repeats the rank and otherwise rank == position + 1.
 */
fun gapBefore(rows: List<BoardRow>, index: Int): Boolean =
    index > 0 && rows[index].rank > index + 1 && rows[index].rank != rows[index - 1].rank

fun gapKey(row: BoardRow): String = "gap-${row.userId}"

/**
 * The own row to pin at the bottom: it exists but its lazy-list item key (its user id) is not among
 * [visibleKeys]. Before the list has been measured [visibleKeys] is empty and nothing is pinned.
 */
fun pinnedOwnRow(rows: List<BoardRow>, visibleKeys: List<Any>): BoardRow? {
    if (visibleKeys.isEmpty()) return null
    val row = rows.firstOrNull { it.isMe } ?: return null
    return if (row.userId in visibleKeys) null else row
}
