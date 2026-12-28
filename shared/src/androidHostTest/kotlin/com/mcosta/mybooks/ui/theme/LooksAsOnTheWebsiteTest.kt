package com.mcosta.mybooks.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.mcosta.mybooks.data.Look
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The app's looks have the website's colours: read from web/src/looks.css, so a change to one shows up here. */
class LooksAsOnTheWebsiteTest {
    private val css = File("../web/src/looks.css").readText()

    /** The colours one look's block of the stylesheet sets, by name. */
    private fun block(start: String): Map<String, Color> {
        val from = css.indexOf(start).also { check(it >= 0) { start } } + start.length
        return Regex("--([a-z-]+): #([0-9a-f]{6});").findAll(css.substring(from, css.indexOf("}", from))).associate { (_, name, hex) -> name to Color(("ff$hex").toLong(16)) }
    }

    private operator fun MatchResult.component1() = groupValues[0]
    private operator fun MatchResult.component2() = groupValues[1]
    private operator fun MatchResult.component3() = groupValues[2]

    private fun check(look: Look, dark: Boolean, web: Map<String, Color>) {
        val c: ColorScheme = lookColors(look, dark)
        val s = lookStyle(look, dark)!!
        val app = mapOf(
            "paper" to c.background, "paper-low" to c.surfaceContainerLow, "paper-deep" to c.surfaceVariant, "paper-deeper" to c.surfaceContainerHighest,
            "field" to c.surfaceContainerLowest, "ink" to c.onBackground, "ink-soft" to c.onSurfaceVariant, "rule" to c.outlineVariant, "rule-strong" to c.outline,
            "teal" to c.primary, "on-teal" to c.onPrimary, "teal-soft" to c.primaryContainer, "on-teal-soft" to c.onPrimaryContainer, "error" to c.error,
            "primary" to s.button, "on-primary" to s.onButton, "gold" to s.gold, "star-on" to s.starOn, "hero-star" to s.heroStar, "progress" to s.progress, "track" to s.track,
            "bar" to s.bar, "on-bar" to s.onBar, "word" to s.word, "bar-error" to s.barError, "tabs" to s.tabs, "on-tabs" to s.onTabs, "tab-on" to s.tabOn,
            "face" to s.face, "on-face" to s.onFace, "map-author" to s.mapAuthor, "map-tag" to s.mapTag,
        )
        for ((name, color) in app) assertEquals(web[name] ?: error("$look has no --$name on the website"), color, "$look --$name")
        assertEquals(web["map-edge"] ?: Color.Unspecified, s.mapEdge, "$look --map-edge")
    }

    @Test
    fun everyLookHasTheWebsitesColours() {
        val libravio = block(":root[data-theme='libravio'] {")
        check(Look.LIBRAVIO, false, libravio)
        check(Look.LIBRAVIO, true, libravio + block("(prefers-color-scheme: dark) {\n  :root[data-theme='libravio'] {"))
        check(Look.READING_ROOM, true, block(":root[data-theme='reading-room'] {"))
        check(Look.AZULEJO, false, block(":root[data-theme='azulejo'] {"))
        check(Look.CARD_CATALOGUE, false, block(":root[data-theme='catalogue'] {"))
        check(Look.PAPERBACK, false, block(":root[data-theme='paperback'] {"))
        check(Look.INK, false, block(":root[data-theme='ink'] {\n  color-scheme"))
    }

    @Test
    fun paperbacksPagesHaveTheWebsitesColours() {
        val base = lookStyle(Look.PAPERBACK, systemDark = false)!!
        val web = Regex("--page: #([0-9a-f]{6});").findAll(css).map { Color(("ff" + it.groupValues[1]).toLong(16)) }.toSet()
        assertEquals(web, PageColour.entries.map { base.on(it).page }.toSet())
    }
}
