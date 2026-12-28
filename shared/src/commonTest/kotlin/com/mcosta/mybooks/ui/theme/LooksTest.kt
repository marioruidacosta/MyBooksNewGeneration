package com.mcosta.mybooks.ui.theme

import com.mcosta.mybooks.data.Look
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LooksTest {
    /** The six looks, which have a style of their own beyond Material's colours. */
    private val styled = listOf(Look.LIBRAVIO, Look.READING_ROOM, Look.AZULEJO, Look.CARD_CATALOGUE, Look.PAPERBACK, Look.INK)

    @Test
    fun libravioFollowsThePhoneAndTheOthersDoNot() {
        assertTrue(Look.LIBRAVIO.isDark(systemDark = true))
        assertFalse(Look.LIBRAVIO.isDark(systemDark = false))
        assertTrue(Look.READING_ROOM.isDark(systemDark = false))
        assertTrue(Look.CLASSIC_DARK.isDark(systemDark = false))
        for (light in listOf(Look.AZULEJO, Look.CARD_CATALOGUE, Look.PAPERBACK, Look.INK, Look.CLASSIC_LIGHT)) assertFalse(light.isDark(systemDark = true), "$light")
    }

    @Test
    fun onlyTheSixLooksHaveAStyle() {
        for (look in Look.entries) for (dark in listOf(false, true)) assertEquals(look in styled, lookStyle(look, dark) != null, "$look")
    }

    @Test
    fun whatIsWrittenOnBarsTabsAndButtonsIsReadable() {
        for (look in styled) for (dark in listOf(false, true)) {
            val s = lookStyle(look, dark)!!
            assertTrue(contrast(s.onBar, s.bar) >= 4.5, "$look bar")
            assertTrue(contrast(s.word, s.bar) >= 4.5, "$look name")
            assertTrue(contrast(s.barError, s.bar) >= 4.5, "$look bar's error")
            assertTrue(contrast(s.onTabs, s.tabs) >= 4.5, "$look tabs")
            assertTrue(contrast(s.tabOn, s.tabOnBack) >= 4.5, "$look open tab")
            assertTrue(contrast(s.onButton, s.button) >= 4.5, "$look button")
            assertTrue(contrast(s.onFace, s.face) >= 4.5, "$look face")
        }
    }

    @Test
    fun progressStandsOutFromWhatIsLeft() {
        for (look in styled) for (dark in listOf(false, true)) {
            val s = lookStyle(look, dark)!!
            // Gold on Azulejo's pale blue is 1.55 in lightness; its colour tells them apart too.
            assertTrue(contrast(s.progress, s.track) >= 1.5, "$look progress")
        }
    }

    @Test
    fun inkIsOnlyBlackAndOnlyWhite() {
        val c = lookColors(Look.INK, systemDark = false)
        val s = lookStyle(Look.INK, systemDark = false)!!
        val all = listOf(
            c.background, c.surface, c.onBackground, c.onSurface, c.onSurfaceVariant, c.primary, c.onPrimary, c.primaryContainer, c.onPrimaryContainer,
            c.outline, c.outlineVariant, c.error, c.surfaceVariant, c.surfaceContainerLowest, c.surfaceContainerLow, c.surfaceContainer, c.surfaceContainerHigh,
            c.surfaceContainerHighest, c.inverseSurface, c.inverseOnSurface, c.inversePrimary,
            s.bar, s.onBar, s.word, s.barError, s.tabs, s.onTabs, s.tabOn, s.tabOnBack, s.button, s.onButton, s.progress, s.track, s.starOn, s.face, s.onFace,
        )
        for (color in all) assertTrue(color == Color.Black || color == Color.White, "$color")
    }

    @Test
    fun eachPartOfPaperbackHasAColourThatCarriesWhiteText() {
        val base = lookStyle(Look.PAPERBACK, systemDark = false)!!
        val pages = PageColour.entries.map { base.on(it) }
        assertEquals(PageColour.entries.size, pages.map { it.progress }.toSet().size)
        for (p in pages) {
            assertTrue(contrast(Color.White, p.page) >= 4.5, "${p.page}")
            assertEquals(p.page, p.tabOnBack)
        }
        // The other looks are the same all over the app.
        val libravio = lookStyle(Look.LIBRAVIO, systemDark = false)!!
        assertEquals(libravio.progress, libravio.on(PageColour.COMMUNITY).progress)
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
            listOf(
                "Libravio", "Reading Room", "Azulejo", "Card Catalogue", "Paperback", "Ink", "Classic", "Classic light", "Classic dark", "My wallpaper's colours",
            ),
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
        assertEquals(Look.INK, offeredLook(Look.INK))
        assertEquals(listOf(Look.CLASSIC_LIGHT, Look.CLASSIC_DARK, Look.CLASSIC), CLASSIC_MODES.map { it.first })
        assertEquals(listOf("Light", "Dark", "Use system setting"), CLASSIC_MODES.map { it.second })
    }

    @Test
    fun wallpaperLookWithoutWallpaperColoursIsLibravio() {
        assertEquals(Color(0xFFEEF4F2), themeColors(Look.WALLPAPER, systemDark = false, platform = null).background)
        val wallpaper = lookColors(Look.READING_ROOM, systemDark = true)
        assertEquals(wallpaper, themeColors(Look.WALLPAPER, systemDark = true, platform = wallpaper))
        // Only the wallpaper's look takes the platform's colours.
        assertEquals(Color(0xFFF5F8FC), themeColors(Look.AZULEJO, systemDark = false, platform = wallpaper).background)
    }

    @Test
    fun theWallpaperLookIsOfferedOnlyWithWallpaperColours() {
        // Classic once: its light, dark or the phone's is chosen beside it.
        val all = styled + Look.CLASSIC + Look.WALLPAPER
        assertEquals(all, offeredLooks(supportsWallpaper = true))
        assertEquals(all - Look.WALLPAPER, offeredLooks(supportsWallpaper = false))
    }

    @Test
    fun noMaterialPurpleShowsThroughALook() {
        // The website has one accent: Material's secondary and tertiary containers take it, not its default purple.
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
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
    fun aWallpaperLookNotOfferedShowsAsLibravio() {
        assertEquals(Look.LIBRAVIO, shownLook(Look.WALLPAPER, supportsWallpaper = false))
        assertEquals(Look.WALLPAPER, shownLook(Look.WALLPAPER, supportsWallpaper = true))
        assertEquals(Look.INK, shownLook(Look.INK, supportsWallpaper = false))
    }

    /** Friends' stars, on the page (the feed) and on a book page's card: 4.5 in Classic, whose stars were made so; 3 for an icon elsewhere. */
    @Test
    fun starsAreReadableOnEveryLook() {
        for (look in Look.entries) for (systemDark in listOf(false, true)) {
            val s = lookColors(look, systemDark)
            val style = lookStyle(look, systemDark)
            val stars = style?.starOn ?: com.mcosta.mybooks.ui.social.starColorOn(s.surface)
            for (page in listOf(s.surface, s.background, s.surfaceContainerLow)) {
                assertTrue(contrast(stars, page) >= if (style == null) 4.5 else 3.0, "$look stars: ${contrast(stars, page)}")
            }
        }
    }
}
