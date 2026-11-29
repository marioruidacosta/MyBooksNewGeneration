package com.mcosta.mybooks.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LooksTest {
    @Test
    fun everyWebsiteLookHasItsPaperAndAccent() {
        val expected = mapOf(
            Look.NIGHT to (0xFF0F1C18 to 0xFFD9A54A), Look.MIDNIGHT to (0xFF0E1522 to 0xFFD9A54A),
            Look.BORDEAUX to (0xFF1C0F13 to 0xFFD6A757), Look.SEPIA to (0xFFF3E9D2 to 0xFF8B2E2A),
            Look.SAGE to (0xFFEEF1E6 to 0xFFA44A26), Look.POP_ART to (0xFFFFF4D1 to 0xFFC8102E),
        )
        for ((look, colors) in expected) for (systemDark in listOf(false, true)) {
            val scheme = lookColors(look, systemDark)
            assertEquals(Color(colors.first), scheme.background, "$look background")
            assertEquals(Color(colors.first), scheme.surface, "$look surface")
            assertEquals(Color(colors.second), scheme.primary, "$look primary")
        }
    }

    @Test
    fun paperFollowsThePhone() {
        assertEquals(Color(0xFFFBF7F0), lookColors(Look.PAPER, systemDark = false).background)
        assertEquals(Color(0xFF16130F), lookColors(Look.PAPER, systemDark = true).background)
    }

    @Test
    fun darkLooksAreDarkWhateverThePhoneSays() {
        assertTrue(Look.NIGHT.isDark(systemDark = false))
        assertFalse(Look.SEPIA.isDark(systemDark = true))
        assertTrue(Look.PAPER.isDark(systemDark = true))
        assertFalse(Look.PAPER.isDark(systemDark = false))
    }

    @Test
    fun textIsReadableOnEveryLook() {
        fun contrast(a: Color, b: Color): Double {
            val (l1, l2) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (l1 + 0.05) / (l2 + 0.05)
        }
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            assertTrue(contrast(s.onBackground, s.background) >= 4.5, "$look text")
            assertTrue(contrast(s.onPrimary, s.primary) >= 4.5, "$look buttons")
            assertTrue(contrast(s.onSurfaceVariant, s.surface) >= 4.5, "$look secondary text")
        }
    }

    @Test
    fun theListIsInTheWebsitesOrder() {
        assertEquals(
            listOf("Paper", "Night", "Midnight", "Bordeaux", "Sepia", "Sage", "Pop Art", "My wallpaper's colours"),
            Look.entries.map { it.label },
        )
    }

    @Test
    fun wallpaperLookWithoutWallpaperColoursIsPaper() {
        assertEquals(Color(0xFFFBF7F0), themeColors(Look.WALLPAPER, systemDark = false, platform = null).background)
        val wallpaper = lookColors(Look.NIGHT, systemDark = true)
        assertEquals(wallpaper, themeColors(Look.WALLPAPER, systemDark = true, platform = wallpaper))
        // Only the wallpaper's look takes the platform's colours.
        assertEquals(Color(0xFFF3E9D2), themeColors(Look.SEPIA, systemDark = false, platform = wallpaper).background)
    }

    @Test
    fun theWallpaperLookIsOfferedOnlyWithWallpaperColours() {
        assertEquals(Look.entries.toList(), offeredLooks(supportsWallpaper = true))
        assertEquals(Look.entries - Look.WALLPAPER, offeredLooks(supportsWallpaper = false))
    }

    @Test
    fun noMaterialPurpleShowsThroughALook() {
        // The website has one accent: Material's secondary and tertiary containers take it, not its default purple.
        for (look in Look.entries - Look.PAPER - Look.WALLPAPER) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            assertEquals(s.primary, s.secondary, "$look secondary")
            assertEquals(s.primaryContainer, s.secondaryContainer, "$look secondaryContainer")
            assertEquals(s.onPrimaryContainer, s.onSecondaryContainer, "$look onSecondaryContainer")
            assertEquals(s.primaryContainer, s.tertiaryContainer, "$look tertiaryContainer")
        }
    }

    @Test
    fun accentTextIsReadableOnEveryLook() {
        // Accent colours are used as text too ("Lent to …" is tertiary, text buttons are primary).
        fun contrast(a: Color, b: Color): Double {
            val (l1, l2) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (l1 + 0.05) / (l2 + 0.05)
        }
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            assertTrue(contrast(s.primary, s.background) >= 4.5, "$look primary text")
            assertTrue(contrast(s.tertiary, s.background) >= 4.5, "$look tertiary text")
            assertTrue(contrast(s.onTertiary, s.tertiary) >= 4.5, "$look on tertiary")
        }
    }
}
