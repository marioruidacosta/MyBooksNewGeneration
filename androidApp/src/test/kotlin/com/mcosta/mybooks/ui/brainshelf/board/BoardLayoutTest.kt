package com.mcosta.mybooks.ui.brainshelf.board

import com.mcosta.mybooks.brainshelf.BoardRow
import org.junit.Assert.assertEquals
import org.junit.Test

private fun row(rank: Int, id: String) = BoardRow(rank, id, "user$rank", "User $rank", null, 100 - rank, 0, false)

class BoardLayoutTest {
    @Test
    fun `podium keeps server order left to right`() {
        assertEquals(listOf(1, 2, 3), podiumVisualOrder(listOf(row(1, "a"), row(2, "b"), row(3, "c"))).map { it.rank })
        assertEquals(listOf(1, 2), podiumVisualOrder(listOf(row(1, "a"), row(2, "b"))).map { it.rank })
        assertEquals(
            listOf("a", "b", "c"),
            podiumVisualOrder(listOf(row(1, "a"), row(1, "b"), row(3, "c"))).map { it.userId },
        )
    }
}
