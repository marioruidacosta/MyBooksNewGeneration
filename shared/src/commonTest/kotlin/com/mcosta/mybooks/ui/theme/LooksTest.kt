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
            Look.NIGHT to (0xFF0F1C18 to 0xFFD9A54A),
            Look.SEPIA to (0xFFF3E9D2 to 0xFF8B2E2A), Look.INK to (0xFFFFFFFF to 0xFFC62828),
            Look.OCEAN to (0xFFEEF6F8 to 0xFF00695C),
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
        assertTrue(Look.CLASSIC_DARK.isDark(systemDark = false))
        for (light in listOf(Look.SEPIA, Look.INK, Look.OCEAN, Look.CLASSIC_LIGHT)) assertFalse(light.isDark(systemDark = true), "$light")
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
            listOf("Classic", "Classic light", "Classic dark", "Paper", "Night", "Sepia", "Ink", "Ocean", "My wallpaper's colours"),
            Look.entries.map { it.label },
        )
    }

    // Goodreads' app, light and dark, colour for colour (taken from its screens).
    @Test
    fun classicIsGoodreadsLight() {
        for ((look, systemDark) in listOf(Look.CLASSIC_LIGHT to true, Look.CLASSIC to false)) {
            val c = lookColors(look, systemDark)
            assertEquals(Color(0xFFFFFFFF), c.background, "$look page")
            assertEquals(Color(0xFFF3F1EB), c.surface, "$look bars")
            assertEquals(Color(0xFF333333), c.onBackground)
            assertEquals(Color(0xFF4F4F4D), c.onSurfaceVariant)
            assertEquals(Color(0xFFE9E9E9), c.outlineVariant)
            // Goodreads' own grey: its #B7AB9A field border is under 3:1 on white.
            assertEquals(Color(0xFF707070), c.outline)
            assertEquals(Color(0xFF29615D), c.primary)
            assertEquals(Color(0xFFFFFFFF), c.surfaceContainerLowest)
        }
    }

    @Test
    fun classicIsGoodreadsDark() {
        for ((look, systemDark) in listOf(Look.CLASSIC_DARK to false, Look.CLASSIC to true)) {
            val c = lookColors(look, systemDark)
            assertEquals(Color(0xFF1D1915), c.background, "$look page")
            assertEquals(Color(0xFF33362E), c.surface, "$look bars")
            assertEquals(Color(0xFFF2F2F2), c.onBackground)
            assertEquals(Color(0xFFC3C7CB), c.onSurfaceVariant)
            assertEquals(Color(0xFF4F4F4D), c.outlineVariant)
            assertEquals(Color(0xFFCECCC9), c.outline)
            assertEquals(Color(0xFF8AB0AD), c.primary)
            assertEquals(Color(0xFF424242), c.surfaceContainerLow)
        }
    }

    @Test
    fun classicIsLightDarkOrAsThePhone() {
        assertFalse(Look.CLASSIC_LIGHT.isDark(systemDark = true))
        assertTrue(Look.CLASSIC_DARK.isDark(systemDark = false))
        assertTrue(Look.CLASSIC.isDark(systemDark = true))
        assertFalse(Look.CLASSIC.isDark(systemDark = false))
    }

    @Test
    fun classicIsOfferedOnceWithItsModeBeside() {
        assertEquals(Look.CLASSIC, offeredLook(Look.CLASSIC_DARK))
        assertEquals(Look.CLASSIC, offeredLook(Look.CLASSIC_LIGHT))
        assertEquals(Look.NIGHT, offeredLook(Look.NIGHT))
        assertEquals(listOf(Look.CLASSIC_LIGHT, Look.CLASSIC_DARK, Look.CLASSIC), CLASSIC_MODES.map { it.first })
        assertEquals(listOf("Light", "Dark", "Use system setting"), CLASSIC_MODES.map { it.second })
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
        // Classic once: its light, dark or the phone's is chosen beside it.
        val all = listOf(Look.CLASSIC, Look.PAPER, Look.NIGHT, Look.SEPIA, Look.INK, Look.OCEAN, Look.WALLPAPER)
        assertEquals(all, offeredLooks(supportsWallpaper = true))
        assertEquals(all - Look.WALLPAPER, offeredLooks(supportsWallpaper = false))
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
    fun dataBarsAreTheLooksAccent() {
        // Bars (the statistics chart, a book's score bars) are drawn in the accent, so it must stand out from the page.
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            assertTrue(contrast(s.primary, s.background) >= 3.0, "$look bars")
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

    /** Friends' stars, on the page (the feed) and on a book page's card. */
    @Test
    fun starsAreReadableOnEveryLook() {
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            val stars = com.mcosta.mybooks.ui.social.starColorOn(s.surface)
            for (page in listOf(s.surface, s.background, s.surfaceContainerLow)) {
                assertTrue(contrast(stars, page) >= 4.5, "$look stars: ${contrast(stars, page)}")
            }
        }
    }
}
