package com.mcosta.mybooks

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedCursor
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.social.ActivityState
import com.mcosta.mybooks.ui.social.CommunityFeed
import com.mcosta.mybooks.ui.social.FeedCallbacks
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
class FeedFocusUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val people = listOf(Person("ana", "ana", "Ana", null), Person("rui", "rui", "Rui", null))
    private fun entry(id: Long) = FeedEntry(
        id = id, actor = people[(id % 2).toInt()], kind = if (id % 3 == 0L) ActivityKind.STARTED else ActivityKind.FINISHED,
        rating = null, progress = null, createdAt = Instant.fromEpochSeconds(1_800_000_000 - id * 3600),
        book = FeedBook("b$id", null, "Book $id", "A", null), review = null, likeCount = 0, likedByMe = false,
    )

    @Test
    fun aDaysNotificationOpensTheFeedAtItsEntryLoadingMorePagesFirst() {
        var state by mutableStateOf(ActivityState(signedIn = true, myId = "me", entries = (1L..20).map(::entry), next = FeedCursor(Instant.fromEpochSeconds(0), 20)))
        var focused = 0
        val more = { state = state.copy(entries = (1L..40).map(::entry), next = null) }
        compose.setContent {
            MyBooksTheme { CommunityFeed(state, FeedCallbacks(onLoadMore = more), header = {}, focusEntry = 35, onFocused = { focused++ }) }
        }
        compose.waitUntil(5_000) { focused == 1 }
        compose.onNodeWithText("Book 35", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Book 34", substring = true).assertIsNotDisplayed()   // 35 is at the top
        assertEquals(1, focused)
    }
}
