package com.mcosta.mybooks.ui.brainshelf.board

import com.mcosta.mybooks.brainshelf.BoardRow

private const val PODIUM_SIZE = 3

data class BoardSplit(val podium: List<BoardRow>, val rest: List<BoardRow>)

/** The first three rows (the server's order, its rank values kept, ties included) form the podium. */
fun splitPodium(rows: List<BoardRow>): BoardSplit =
    BoardSplit(rows.take(PODIUM_SIZE), rows.drop(PODIUM_SIZE))

/** Left to right in the server's order (1st, 2nd, 3rd); fewer rows simply leave out the missing places. */
fun podiumVisualOrder(podium: List<BoardRow>): List<BoardRow> = podium

/**
 * True when the row at [index] follows a jump in ranks, i.e. the server appended the own row far below the top
 * N. The server ranks with rank(), so a tie repeats the rank and otherwise rank == position + 1.
 */
fun gapBefore(rows: List<BoardRow>, index: Int): Boolean =
    index >= 3 && rows[index].rank > index + 1 && rows[index].rank != rows[index - 1].rank

const val PODIUM_KEY = "podium"

fun gapKey(row: BoardRow): String = "gap-${row.userId}"

/**
 * The own row to pin at the bottom: it exists but its lazy-list item key is not among [visibleKeys]. The
 * podium is one item keyed [PODIUM_KEY]; every other row is keyed by its user id. Before the list has been
 * measured [visibleKeys] is empty and nothing is pinned.
 */
fun pinnedOwnRow(rows: List<BoardRow>, visibleKeys: List<Any>): BoardRow? {
    if (visibleKeys.isEmpty()) return null
    val index = rows.indexOfFirst { it.isMe }
    if (index < 0) return null
    val key: Any = if (index < PODIUM_SIZE) PODIUM_KEY else rows[index].userId
    return if (key in visibleKeys) null else rows[index]
}
