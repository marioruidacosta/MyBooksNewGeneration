package com.mcosta.mybooks

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.BrainshelfDayCard
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.social.FeedEntryCard
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedBrainshelfUiTest {
    @get:Rule
    val compose = createComposeRule()

    private fun entry(streak: Int) = FeedEntry(
        id = 8, actor = Person("a", "ana", "Ana", null), kind = ActivityKind.BRAINSHELF_DAY, rating = null, progress = null,
        createdAt = Instant.fromEpochSeconds(1_800_000_000), book = null, review = null, likeCount = 0, likedByMe = false,
        brainshelfDay = BrainshelfDayCard("2026-12-20", 9, listOf(Status.SOLVED, Status.FAILED, Status.GAVE_UP, Status.SOLVED, Status.SOLVED), 340, streak),
    )

    @Test
    fun aPostedDayShowsItsResultAndOpensTheGame() {
        var opened = 0
        compose.setContent {
            MyBooksTheme {
                FeedEntryCard(entry(5), onPerson = {}, onBook = {}, onLike = {}, onLikers = {}, onReport = {}, onOpenBrainshelf = { opened++ })
            }
        }
        compose.onNodeWithText("played Brainshelf #9", substring = true).assertExists()
        compose.onNodeWithText("✓✗➖✓✓").assertExists()
        compose.onNodeWithText("340 pts · 🔥5").assertExists()
        compose.onNodeWithText("Play Brainshelf").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun noStreakNoFlameAndNoGameNoButton() {
        compose.setContent {
            MyBooksTheme { FeedEntryCard(entry(0), onPerson = {}, onBook = {}, onLike = {}, onLikers = {}, onReport = {}) }
        }
        compose.onNodeWithText("340 pts").assertExists()
        compose.onAllNodes(hasText("Play Brainshelf")).assertCountEquals(0)
    }
}
