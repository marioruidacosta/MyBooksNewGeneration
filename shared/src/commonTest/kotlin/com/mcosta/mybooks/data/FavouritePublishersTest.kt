package com.mcosta.mybooks.data

import kotlin.test.Test
import kotlin.test.assertEquals

class FavouritePublishersTest {
    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }

    @Test
    fun favouritesAreAddedOnceHoweverWritten() {
        val favourites = FavouritePublishers(prefs)
        for (name in listOf(" Tinta-da-china ", "Tinta da China", "  ", "Antígona")) favourites.add(name)
        assertEquals(listOf("Tinta-da-china", "Antígona"), favourites.names.value)
        assertEquals("Tinta-da-china\nAntígona", stored["publishers.favourites"])
        favourites.remove("ANTIGONA")
        assertEquals(listOf("Tinta-da-china"), FavouritePublishers(prefs).names.value)
    }
}
