package com.mcosta.mybooks.sync

import com.mcosta.mybooks.data.FavouritePublishers
import com.mcosta.mybooks.data.PinnedTags
import com.mcosta.mybooks.data.UpNext
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.suggestions.HiddenSuggestions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryPrefsTest {
    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }
    private val changed = mutableListOf<String>()
    // Told at once, so a change reported late can't hide among the pulled ones.
    private val now = CoroutineScope(Dispatchers.Unconfined)
    private val pinned = PinnedTags(prefs, onChanged = { changed += it }, scope = now)
    private val hidden = HiddenSuggestions(prefs, onChanged = { changed += it }, scope = now)
    private val synced = LibraryPrefs(pinned, hidden)

    @Test
    fun bothPreferencesSync() {
        assertEquals(setOf("home.pinnedTags", "suggestions.hidden"), synced.keys.toSet())
    }

    @Test
    fun valuesAreReadForUpload() {
        pinned.setPinned("Clássicos", true)
        pinned.setPinned("Poesia", true)
        hidden.addAll(listOf("b", "a"))
        assertEquals("Clássicos\nPoesia", synced.get("home.pinnedTags"))
        assertEquals("a\nb", synced.get("suggestions.hidden"))
        assertNull(synced.get("something.else"))
    }

    @Test
    fun pulledValuesShowAtOnceAndAreKeptButNotRecorded() {
        pinned.setPinned("Velho", true)
        hidden.hide("old")
        assertEquals(listOf("home.pinnedTags", "suggestions.hidden"), changed)
        changed.clear()

        synced.set("home.pinnedTags", "Clássicos\nPoesia")
        synced.set("suggestions.hidden", "x\ny")

        assertEquals(listOf("Clássicos", "Poesia"), pinned.tags.value)
        assertEquals(setOf("x", "y"), hidden.keys.value)
        // Kept on the phone: a new start reads them.
        assertEquals(listOf("Clássicos", "Poesia"), PinnedTags(prefs).tags.value)
        assertEquals(setOf("x", "y"), HiddenSuggestions(prefs).keys.value)
        // Not sent back.
        assertTrue(changed.isEmpty())
    }

    @Test
    fun favouritePublishersSync() {
        val publishers = FavouritePublishers(prefs, onChanged = { changed += it }, scope = now)
        val synced = LibraryPrefs(pinned, hidden, favouritePublishers = publishers)
        publishers.add("Antígona")
        assertEquals(listOf("publishers.favourites"), changed)
        assertTrue("publishers.favourites" in synced.keys)
        assertEquals("Antígona", synced.get("publishers.favourites"))
        synced.set("publishers.favourites", "Caminho")
        assertEquals(listOf("Caminho"), publishers.names.value)
        assertEquals(1, changed.size)      // not sent back
    }

    @Test
    fun upNextSyncsAndFollowsABookThatTakesTheCloudsId() = runTest {
        val upNext = UpNext(prefs, flowOf(mapOf("a" to 1L, "b" to 2L)), onChanged = { changed += it }, scope = now)
        val synced = LibraryPrefs(pinned, hidden, upNext = upNext)
        upNext.add(1)
        assertEquals(listOf("home.upNext"), changed)
        assertTrue("home.upNext" in synced.keys)
        assertEquals("a", synced.get("home.upNext"))
        synced.set("home.upNext", "b\na")
        assertEquals(listOf(2L, 1L), upNext.chosen.first())
        synced.bookMoved("a", "cloud")
        assertEquals("b\ncloud", synced.get("home.upNext"))
        assertEquals(1, changed.size)      // not sent back
    }

    @Test
    fun pulledRemovalClearsTheValue() {
        pinned.setPinned("Velho", true)
        synced.set("home.pinnedTags", null)
        assertTrue(pinned.tags.value.isEmpty())
        assertTrue(PinnedTags(prefs).tags.value.isEmpty())
    }
}
