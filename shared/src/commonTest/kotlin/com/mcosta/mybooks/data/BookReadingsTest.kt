package com.mcosta.mybooks.data

import com.mcosta.mybooks.data.suggestions.HiddenSuggestions
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.library.MemoryPreferences
import com.mcosta.mybooks.sync.LibraryPrefs
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookReadingsTest {
    private val prefs = MemoryPreferences()
    private val changed = mutableListOf<String>()
    private val store = BookReadings(prefs, { prefs.values.keys }, { changed += it })

    @Test
    fun eachBooksReadingsAreOneSyncedPreference() = runTest {
        store.set("a", listOf(Reading(null, 3), Reading(5, 9)))
        assertEquals("""[{"started":5,"finished":9},{"started":null,"finished":3}]""", prefs.values["readings.a"])
        assertEquals(listOf(Reading(5, 9), Reading(null, 3)), store.of("a"))
        assertEquals(listOf("readings.a"), changed)
        // The same again is no change.
        store.set("a", listOf(Reading(5, 9), Reading(null, 3)))
        store.set("b", emptyList())
        assertEquals(1, changed.size)

        val synced = LibraryPrefs(PinnedTags(prefs, {}, backgroundScope), HiddenSuggestions(prefs, {}, backgroundScope), readings = store)
        assertTrue("readings.a" in synced.keys)
        assertEquals(prefs.values["readings.a"], synced.get("readings.a"))
        synced.set("readings.b", """[{"started":null,"finished":4}]""")
        assertEquals(listOf(Reading(null, 4)), store.of("b"))
        synced.set("readings.b", null)
        assertEquals(emptyList(), store.of("b"))
        assertEquals(1, changed.size)      // not sent back

        store.set("a", emptyList())
        assertNull(synced.get("readings.a"))
        assertTrue("readings.a" in synced.keys)     // so that the removal syncs
    }

    @Test
    fun aBookThatTakesTheCloudsIdKeepsItsReadings() = runTest {
        store.set("mine", listOf(Reading(5, 9), Reading(null, 3)))
        store.set("cloud", listOf(Reading(5, 9), Reading(null, 20)))
        changed.clear()
        store.bookMoved("mine", "cloud")
        assertEquals(listOf(Reading(null, 20), Reading(5, 9), Reading(null, 3)), store.of("cloud"))
        assertEquals(emptyList(), store.of("mine"))
        assertTrue(changed.isEmpty())
    }
}
