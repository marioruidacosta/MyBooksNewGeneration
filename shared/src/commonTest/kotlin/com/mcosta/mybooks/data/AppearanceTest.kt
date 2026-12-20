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
    fun classicByDefaultAndTheChoiceIsRemembered() {
        val prefs = MemoryPreferences()
        assertEquals(Look.CLASSIC, Appearance(prefs).look.value)
        Appearance(prefs).setLook(Look.SEPIA)
        assertEquals(Look.SEPIA, Appearance(prefs).look.value)
        assertEquals("SEPIA", prefs.values["appearance.look"])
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
            values["appearance.look"] = "NIGHT"
        }
        assertEquals(Look.NIGHT, Appearance(prefs).look.value)
    }

    @Test
    fun anUnknownStoredLookIsClassic() {
        val prefs = MemoryPreferences().apply { values["appearance.look"] = "CHARTREUSE" }
        assertEquals(Look.CLASSIC, Appearance(prefs).look.value)
    }

    @Test
    fun aLookNoLongerOfferedMovesToTheNearestOne() {
        for ((old, now) in listOf("MIDNIGHT" to Look.NIGHT, "GRAPHITE" to Look.CLASSIC_DARK, "DUSK" to Look.PAPER)) {
            val prefs = MemoryPreferences().apply { values["appearance.look"] = old }
            assertEquals(now, Appearance(prefs).look.value, old)
        }
    }

    @Test
    fun withoutStorageItStillWorksForTheSession() {
        val appearance = Appearance(null)
        appearance.setLook(Look.NIGHT)
        assertEquals(Look.NIGHT, appearance.look.value)
    }
}
