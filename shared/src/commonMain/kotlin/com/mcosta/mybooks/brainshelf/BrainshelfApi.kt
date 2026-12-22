package com.mcosta.mybooks.brainshelf

/** Brainshelf for a signed-in Libravio player: the puzzles ([PlayApi]) and the board built from community profiles. */
interface BrainshelfApi : PlayApi {
    suspend fun boardToday(limit: Int = 50): List<BoardRow>
    suspend fun boardAllTime(limit: Int = 50): List<BoardRow>

    /** Null only when the server sends no row. */
    suspend fun myStats(): MyStats?

    /** Posts (or replaces) the player's finished day [date] to the community feed; its entry's id. */
    suspend fun publishDay(date: String): Long
}
