package com.mcosta.mybooks.data

import com.mcosta.mybooks.ui.theme.Look
import kotlin.test.Test
import kotlin.test.assertEquals

class AppearanceTest {
    private class MemoryPreferences : Preferences {
        val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun set(key: String, value: String) { values[key] = value }
    }

    @Test
    fun paperByDefaultAndTheChoiceIsRemembered() {
        val prefs = MemoryPreferences()
        assertEquals(Look.PAPER, Appearance(prefs).look.value)
        Appearance(prefs).setLook(Look.SEPIA)
        assertEquals(Look.SEPIA, Appearance(prefs).look.value)
        assertEquals("SEPIA", prefs.values["appearance.look"])
    }

    @Test
    fun wallpaperSwitchOnBecomesTheWallpaperLook() {
        val prefs = MemoryPreferences().apply { values["appearance.followWallpaper"] = "true" }
        assertEquals(Look.WALLPAPER, Appearance(prefs).look.value)
        val off = MemoryPreferences().apply { values["appearance.followWallpaper"] = "false" }
        assertEquals(Look.PAPER, Appearance(off).look.value)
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
    fun anUnknownStoredLookIsPaper() {
        val prefs = MemoryPreferences().apply { values["appearance.look"] = "CHARTREUSE" }
        assertEquals(Look.PAPER, Appearance(prefs).look.value)
    }

    @Test
    fun withoutStorageItStillWorksForTheSession() {
        val appearance = Appearance(null)
        appearance.setLook(Look.NIGHT)
        assertEquals(Look.NIGHT, appearance.look.value)
    }
}
