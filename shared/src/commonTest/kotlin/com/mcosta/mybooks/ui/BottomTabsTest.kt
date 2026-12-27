package com.mcosta.mybooks.ui

import androidx.compose.ui.graphics.Color
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.lookColors
import kotlin.test.Test
import kotlin.test.assertEquals

class BottomTabsTest {
    @Test
    fun theBarEndsWithMore() {
        assertEquals(listOf("Home", "New books", "Community", "More"), bottomTabs(community = true).map { it.label })
    }

    @Test
    fun withoutTheCommunityItsTabIsGone() {
        assertEquals(listOf("Home", "New books", "More"), bottomTabs(community = false).map { it.label })
    }

    @Test
    fun theCommunityRouteOpensOnlyWhereTheCommunityExists() {
        kotlin.test.assertFalse(canOpenRoute(Routes.ACTIVITY, community = false))
        kotlin.test.assertTrue(canOpenRoute(Routes.ACTIVITY, community = true))
        for (club in listOf(Routes.CLUBS, Routes.club(3))) kotlin.test.assertFalse(canOpenRoute(club, community = false))
        kotlin.test.assertTrue(canOpenRoute(Routes.RELEASES, community = false))
    }

    @Test
    fun aScreenBelongsToTheTabItWasOpenedFrom() {
        val tabs = bottomTabs(community = true)
        assertEquals(Routes.LIBRARY, owningTab(listOf(Routes.LIBRARY, Routes.READING_ACTIVITY_FOCUS), tabs))
        assertEquals(Routes.RELEASES, owningTab(listOf(Routes.LIBRARY, Routes.RELEASES, Routes.RELEASE_GENRE, Routes.RELEASE_BOOK), tabs))
        assertEquals(Routes.MORE, owningTab(listOf(Routes.LIBRARY, Routes.MORE, Routes.SETTINGS), tabs))
        assertEquals(Routes.LIBRARY, owningTab(emptyList(), tabs))
    }

    @Test
    fun theBookPageSaysWhereBackGoesAsOnTheWeb() {
        assertEquals("Back to the shelf", bookBackLabel(Routes.PHYSICAL_SHELF))
        assertEquals("Back to Without a place", bookBackLabel(Routes.UNPLACED))
        assertEquals("Back to Physical library", bookBackLabel(Routes.PHYSICAL))
        assertEquals("Back to Physical library", bookBackLabel(Routes.BOOKCASE))
        assertEquals("Back to Quotes", bookBackLabel(Routes.QUOTES))
        assertEquals("Back to the club", bookBackLabel(Routes.CLUB))
        assertEquals("Back to the community", bookBackLabel(Routes.ACTIVITY))
        for (route in listOf(Routes.SEARCH, Routes.NOTIFICATIONS, Routes.TAG, Routes.PROFILE, Routes.BOOK)) assertEquals("Back", bookBackLabel(route))
        assertEquals("Back to the library", bookBackLabel(Routes.LIBRARY))
        assertEquals("Back to the library", bookBackLabel(Routes.SHELF))
        assertEquals("Back to the library", bookBackLabel(null))
    }

    @Test
    fun theOpenTabTakesTheWebappsColours() {
        assertEquals(Color(0xFFF3DCA6), selectedTabColor(Look.NIGHT, lookColors(Look.NIGHT, false)))
        val paper = lookColors(Look.PAPER, false)
        assertEquals(paper.primary, selectedTabColor(Look.PAPER, paper))
        val sepia = lookColors(Look.SEPIA, false)
        assertEquals(sepia.primary, selectedTabColor(Look.SEPIA, sepia))
        // Classic as Goodreads: the open tab in its strongest ink, the others grey.
        val classic = lookColors(Look.CLASSIC_LIGHT, false)
        assertEquals(Color(0xFF1D1915), selectedTabColor(Look.CLASSIC_LIGHT, classic))
        assertEquals(Color(0xFF707070), tabColor(Look.CLASSIC_LIGHT, classic))
        val classicDark = lookColors(Look.CLASSIC_DARK, false)
        assertEquals(Color(0xFFF2F2F2), selectedTabColor(Look.CLASSIC_DARK, classicDark))
        assertEquals(Color(0xFFC3C7CB), tabColor(Look.CLASSIC_DARK, classicDark))
    }
}
