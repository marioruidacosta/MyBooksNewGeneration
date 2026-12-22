package com.mcosta.mybooks.ui.brainshelf.board

import com.mcosta.mybooks.brainshelf.BoardRow
import org.junit.Assert.assertEquals
import org.junit.Test

private fun row(rank: Int, id: String) = BoardRow(rank, id, "user$rank", "User $rank", null, 100 - rank, 0, false)

class BoardLayoutTest {
    @Test
    fun `the gap is found from the first rows on, ties are not a gap`() {
        val rows = listOf(row(1, "a"), row(2, "b"), row(57, "me"))
        assertEquals(listOf(false, false, true), rows.indices.map { gapBefore(rows, it) })
        val tied = listOf(row(1, "a"), row(1, "b"), row(3, "c"))
        assertEquals(listOf(false, false, false), tied.indices.map { gapBefore(tied, it) })
    }
}
