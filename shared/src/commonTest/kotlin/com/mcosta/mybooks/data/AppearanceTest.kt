package com.mcosta.mybooks.data

import kotlin.test.Test
import kotlin.test.assertEquals

class AppearanceTest {
    private class MemoryPreferences : Preferences {
        val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun set(key: String, value: String) { values[key] = value }
    }

    @Test
    fun someoneNewStartsWithLibravioAndKeepsIt() {
        val prefs = MemoryPreferences()
        assertEquals(Look.LIBRAVIO, Appearance(prefs).look.value)
        // Kept at once: at the next start the app has been used, and must not turn to Classic.
        assertEquals("LIBRAVIO", prefs.values["appearance.look"])
        assertEquals(Look.LIBRAVIO, Appearance(prefs, usedBefore = { true }).look.value)
    }

    @Test
    fun someoneWhoNeverChoseKeepsClassic() {
        val prefs = MemoryPreferences()
        assertEquals(Look.CLASSIC, Appearance(prefs, usedBefore = { true }).look.value)
        assertEquals("CLASSIC", prefs.values["appearance.look"])
    }

    @Test
    fun theChoiceIsRemembered() {
        val prefs = MemoryPreferences()
        Appearance(prefs).setLook(Look.AZULEJO)
        assertEquals(Look.AZULEJO, Appearance(prefs, usedBefore = { true }).look.value)
        assertEquals("AZULEJO", prefs.values["appearance.look"])
    }

    @Test
    fun brainshelfLookIsArcadeByDefault() {
        assertEquals(BrainshelfLook.ARCADE, Appearance(MemoryPreferences()).brainshelfLook.value)
    }

    @Test
    fun aChosenBrainshelfLookIsRemembered() {
        val prefs = MemoryPreferences()
        Appearance(prefs).setBrainshelfLook(BrainshelfLook.THEME)
        assertEquals(BrainshelfLook.THEME, Appearance(prefs).brainshelfLook.value)
        assertEquals("THEME", prefs.values["brainshelf_look"])
    }

    @Test
    fun anUnknownStoredBrainshelfLookIsArcade() {
        val prefs = MemoryPreferences().apply { values["brainshelf_look"] = "NEON" }
        assertEquals(BrainshelfLook.ARCADE, Appearance(prefs).brainshelfLook.value)
    }

    @Test
    fun wallpaperSwitchOnBecomesTheWallpaperLook() {
        val prefs = MemoryPreferences().apply { values["appearance.followWallpaper"] = "true" }
        assertEquals(Look.WALLPAPER, Appearance(prefs).look.value)
        val off = MemoryPreferences().apply { values["appearance.followWallpaper"] = "false" }
        assertEquals(Look.CLASSIC, Appearance(off).look.value)
    }

    @Test
    fun aChosenLookWinsOverTheOldSwitch() {
        val prefs = MemoryPreferences().apply {
            values["appearance.followWallpaper"] = "true"
            values["appearance.look"] = "INK"
        }
        assertEquals(Look.INK, Appearance(prefs).look.value)
    }

    @Test
    fun anUnknownStoredLookIsClassic() {
        val prefs = MemoryPreferences().apply { values["appearance.look"] = "CHARTREUSE" }
        assertEquals(Look.CLASSIC, Appearance(prefs).look.value)
    }

    @Test
    fun aLookNoLongerOfferedMovesToTheNearestOne() {
        val moved = mapOf(
            "PAPER" to Look.LIBRAVIO, "DUSK" to Look.LIBRAVIO, "NIGHT" to Look.READING_ROOM, "MIDNIGHT" to Look.READING_ROOM,
            "SEPIA" to Look.CARD_CATALOGUE, "OCEAN" to Look.AZULEJO, "GRAPHITE" to Look.CLASSIC_DARK, "INK" to Look.INK,
        )
        for ((old, now) in moved) {
            val prefs = MemoryPreferences().apply { values["appearance.look"] = old }
            assertEquals(now, Appearance(prefs).look.value, old)
        }
    }

    @Test
    fun withoutStorageItStillWorksForTheSession() {
        val appearance = Appearance(null)
        appearance.setLook(Look.READING_ROOM)
        assertEquals(Look.READING_ROOM, appearance.look.value)
    }
}
