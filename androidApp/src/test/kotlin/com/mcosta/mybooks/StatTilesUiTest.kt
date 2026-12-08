package com.mcosta.mybooks

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.mcosta.mybooks.domain.YearStats
import com.mcosta.mybooks.ui.activity.STAT_TILE_TAG
import com.mcosta.mybooks.ui.activity.StatsSection
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StatTilesUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theBooksPagesAndScoreBoxesAreTheSameHeight() {
        // Every book has a page count, so Pages has no note under its number; the other two have one.
        val stats = YearStats(
            year = 2026, books = 30, perMonth = List(12) { if (it < 6) 5 else 0 }, pages = 9000, withoutPages = 0,
            averageScore = 4.2, rated = 3, topAuthors = emptyList(), topPublishers = emptyList(), previousYearBooks = 25,
        )
        compose.setContent { MyBooksTheme { StatsSection(listOf(2026), stats, onYear = {}) } }
        val heights = compose.onAllNodesWithTag(STAT_TILE_TAG).fetchSemanticsNodes().map { it.size.height }
        assertEquals(3, heights.size)
        assertEquals("all three boxes as tall as the tallest: $heights", 1, heights.distinct().size)
    }
}
