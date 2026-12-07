package com.mcosta.mybooks.ui.theme

import com.mcosta.mybooks.data.Look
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
            Look.SEPIA to (0xFFF3E9D2 to 0xFF8B2E2A), Look.INK to (0xFFFFFFFF to 0xFFC62828),
            Look.GRAPHITE to (0xFF000000 to 0xFF4DD0E1), Look.OCEAN to (0xFFEEF6F8 to 0xFF00695C),
            Look.DUSK to (0xFFF6F2FA to 0xFF6A3FB5),
        )
        for ((look, colors) in expected) for (systemDark in listOf(false, true)) {
            val scheme = lookColors(look, systemDark)
            assertEquals(Color(colors.first), scheme.background, "$look background")
            assertEquals(Color(colors.first), scheme.surface, "$look surface")
            assertEquals(Color(colors.second), scheme.primary, "$look primary")
        }
    }

    @Test
    fun paperIsWarmIvoryFollowingThePhone() {
        assertEquals(Color(0xFFFBF9F4), lookColors(Look.PAPER, systemDark = false).background)
        assertEquals(Color(0xFFB3462E), lookColors(Look.PAPER, systemDark = false).primary)
        assertEquals(Color(0xFF1A1A1A), lookColors(Look.PAPER, systemDark = true).background)
        assertEquals(Color(0xFFF08A6E), lookColors(Look.PAPER, systemDark = true).primary)
    }

    @Test
    fun darkLooksAreDarkWhateverThePhoneSays() {
        assertTrue(Look.NIGHT.isDark(systemDark = false))
        assertTrue(Look.GRAPHITE.isDark(systemDark = false))
        for (light in listOf(Look.SEPIA, Look.INK, Look.OCEAN, Look.DUSK)) assertFalse(light.isDark(systemDark = true), "$light")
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
            listOf("Paper", "Night", "Midnight", "Sepia", "Ink", "Graphite", "Ocean", "Dusk", "My wallpaper's colours"),
            Look.entries.map { it.label },
        )
    }

    @Test
    fun wallpaperLookWithoutWallpaperColoursIsPaper() {
        assertEquals(Color(0xFFFBF9F4), themeColors(Look.WALLPAPER, systemDark = false, platform = null).background)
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

    private fun contrast(a: Color, b: Color): Double {
        val (l1, l2) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (l1 + 0.05) / (l2 + 0.05)
    }

    @Test
    fun dataBarsFollowTheLook() {
        // Paper keeps the chart teal validated for it; the other looks draw their bars in their accent.
        assertEquals(Color(0xFF0A8F84), dataBarColor(Look.PAPER, dark = false, lookColors(Look.PAPER, false)))
        assertEquals(Color(0xFF2BA89C), dataBarColor(Look.PAPER, dark = true, lookColors(Look.PAPER, true)))
        val sepia = lookColors(Look.SEPIA, systemDark = true)
        assertEquals(sepia.primary, dataBarColor(Look.SEPIA, dark = false, sepia))
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            assertTrue(contrast(dataBarColor(look, look.isDark(systemDark), s), s.background) >= 3.0, "$look bars")
        }
    }

    @Test
    fun popUpsAreInTheLooksColours() {
        // Snackbars ("Undo") use the inverse colours; no Material purple there either.
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            assertEquals(s.primary, s.surfaceTint, "$look surfaceTint")
            assertTrue(contrast(s.inverseOnSurface, s.inverseSurface) >= 4.5, "$look pop-up text")
            assertTrue(contrast(s.inversePrimary, s.inverseSurface) >= 4.5, "$look pop-up action")
            assertEquals(s.onSurface, s.inverseSurface, "$look pop-up is the look's ink")
        }
    }

    @Test
    fun aWallpaperLookNotOfferedShowsAsPaper() {
        assertEquals(Look.PAPER, shownLook(Look.WALLPAPER, supportsWallpaper = false))
        assertEquals(Look.WALLPAPER, shownLook(Look.WALLPAPER, supportsWallpaper = true))
        assertEquals(Look.NIGHT, shownLook(Look.NIGHT, supportsWallpaper = false))
    }
}
