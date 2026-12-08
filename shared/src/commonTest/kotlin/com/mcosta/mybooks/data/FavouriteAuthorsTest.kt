package com.mcosta.mybooks.data

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FavouriteAuthorsTest {
    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }

    @Test
    fun favouritesAreAddedOnceTrimmedAndSyncedOnePerLine() = runTest {
        val changed = mutableListOf<String>()
        val favourites = FavouriteAuthors(prefs, onChanged = { changed += it }, scope = this)
        favourites.add("  Afonso Cruz ")
        favourites.add("Valter Hugo Mãe")
        favourites.add("Cruz, Afonso")         // the same person, whatever the order
        favourites.add("   ")
        assertEquals(listOf("Afonso Cruz", "Valter Hugo Mãe"), favourites.names.value)
        assertEquals("Afonso Cruz\nValter Hugo Mãe", stored[FavouriteAuthors.KEY])
        assertEquals("authors.favourites", FavouriteAuthors.KEY)
        favourites.remove("afonso cruz")
        assertEquals(listOf("Valter Hugo Mãe"), FavouriteAuthors(prefs).names.value)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf(FavouriteAuthors.KEY, FavouriteAuthors.KEY, FavouriteAuthors.KEY), changed)
        favourites.pulled("José Saramago\nEça de Queirós")
        assertEquals(listOf("José Saramago", "Eça de Queirós"), favourites.names.value)
    }
}
