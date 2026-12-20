package com.mcosta.mybooks.brainshelf

import android.content.Context
import com.mcosta.mybooks.brainshelf.game.WordIndex
import com.mcosta.mybooks.ui.brainshelf.WordLists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** Bridge's word lists from the app's assets (copied in at build time); read on first use, then kept. */
class AssetWordLists(private val context: Context) : WordLists {
    private val index: WordIndex by lazy {
        fun lines(name: String) = context.assets.open("brainshelf/$name").bufferedReader().useLines { seq ->
            seq.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
        WordIndex(lines("words.txt"), lines("common-words.txt").toSet())
    }

    override suspend fun load(): WordIndex = withContext(Dispatchers.IO) { index }
}
