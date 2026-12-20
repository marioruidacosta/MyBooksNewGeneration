package com.mcosta.mybooks.ui.brainshelf

import com.mcosta.mybooks.brainshelf.game.WordIndex

/** Bridge's word lists (the playable words and the common ones), read by the platform; called off the main thread. */
fun interface WordLists {
    suspend fun load(): WordIndex
}
