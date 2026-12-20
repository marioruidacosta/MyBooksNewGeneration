package com.mcosta.mybooks.brainshelf

/** One board row: a Libravio community profile the player may see. [avatarUrl] is the picture's public URL. */
data class BoardRow(
    val rank: Int,
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String?,
    val score: Int,
    val streak: Int,
    val isMe: Boolean,
)

data class MyStats(
    val todayScore: Int?,
    val total: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val todayRank: Int?,
    val allTimeRank: Int?,
)
