package com.mcosta.mybooks

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.social.FeedEntryCard
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedYearReviewUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val card = ReviewCardData(
        year = 2026, books = 42, pages = 12300, average = 4.1, goal = null, favourites = emptyList(), longest = null,
        shortest = null, busiestMonth = null, topAuthor = null, first = "Ulysses", latest = "Dune", mosaic = emptyList(),
    )

    @Test
    fun aPublishedYearInReviewOpensItsCard() {
        val entry = FeedEntry(
            id = 7, actor = Person("a", "ana", "Ana", null), kind = ActivityKind.YEAR_REVIEW, rating = null, progress = null,
            createdAt = Instant.fromEpochSeconds(1_800_000_000), book = null, review = null, likeCount = 0, likedByMe = false,
            yearReview = card,
        )
        compose.setContent {
            MyBooksTheme { FeedEntryCard(entry, onPerson = {}, onBook = {}, onLike = {}, onLikers = {}, onReport = {}) }
        }
        compose.onNodeWithText("42 books · 12 300 pages · 4.1 ★").assertIsDisplayed()
        compose.onNodeWithText("See the card").performClick()
        compose.onNodeWithText("Ulysses").assertIsDisplayed()
    }
}
