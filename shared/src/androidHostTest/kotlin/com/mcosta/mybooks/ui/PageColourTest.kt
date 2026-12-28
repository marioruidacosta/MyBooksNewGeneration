package com.mcosta.mybooks.ui

import com.mcosta.mybooks.ui.theme.PageColour
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which of Paperback's page colours each part of the app has: read from the app's own routes, so a renamed one shows up here. */
class PageColourTest {
    private val routes = Routes::class.java.declaredFields.filter { it.type == String::class.java }.map { it.get(null) as String }

    @Test
    fun everyPartOfTheAppHasTheWebsitesPageColour() {
        val byColour = routes.groupBy { pageColour(it) }.mapValues { (_, all) -> all.map { it.substringBefore('?').substringBefore('/') }.toSet() }
        assertEquals(setOf("activity", "friends", "clubs", "club", "profile", "account", "notifications"), byColour[PageColour.COMMUNITY])
        assertEquals(setOf("add", "scan-several", "paste-isbns", "shelf-photo", "add-ebook", "classics"), byColour[PageColour.ADD])
        assertEquals(setOf("releases", "news", "favourite-authors", "favourite-publishers", "suggestions", "catalog"), byColour[PageColour.NEW_BOOKS])
        assertEquals(setOf("physical", "quotes"), byColour[PageColour.SHELVES])
    }

    @Test
    fun noPageYetIsHome() = assertEquals(PageColour.HOME, pageColour(null))
}
