package com.mcosta.mybooks

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.ProfileService
import com.mcosta.mybooks.social.SafetyService
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.FeedPage
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.ui.social.ActivityScreen
import com.mcosta.mybooks.ui.social.ActivityViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Where the book clubs are on Community, whatever the feed below them does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h1200dp")
class ClubsOnCommunityUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val db = createAndroidDatabase(ApplicationProvider.getApplicationContext<Application>(), "clubs-${System.nanoTime()}.db")
    private val opened = mutableListOf<Long>()

    @After
    fun tearDown() = db.close()

    private fun community(feed: () -> FeedPage) {
        val repository = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val social = SocialServices(
            TestSocial(SessionState.SignedIn("me", "me@example.com")).auth,
            fake<ProfileService> { name -> if (name == "myProfile") Profile("me", "maria", "Maria", null, Visibility.FRIENDS, true) else error("offline") },
            fake<FriendsService> { name -> if (name == "friends") listOf(ana) else error("offline") },
            fake<SafetyService>(),
            fake<ActivityService> { name -> if (name == "feed") feed() else error("offline") },
        )
        val vm = ActivityViewModel(social, repository)
        val clubs = clubsViewModel(TestClubs(mine = MyClubs(listOf(ClubSummary(3, "Tuesday", 4, emptyList(), emptyList())))), ana)
        compose.setContent {
            MyBooksTheme {
                ActivityScreen(vm, onJoin = {}, onFindPeople = {}, onOpenPerson = {}, clubs = clubs, onOpenClub = { opened += it })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun theyAreOnTheFriendsTabOnly() {
        community { FeedPage(emptyList(), null) }
        compose.onNodeWithText("Book clubs").assertExists()
        compose.onNodeWithText("Tuesday").performClick()
        assertEquals(listOf(3L), opened)
        compose.onNodeWithText("Everyone").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Book clubs").assertCountEquals(0)
    }

    @Test
    fun theyShowWhenTheFeedCannotLoad() {
        community { error("offline") }
        compose.onNodeWithText("Tuesday").assertExists()
        compose.onNodeWithText("Retry").assertExists()
    }

    @Test
    fun aClubJustStartedOpens() {
        community { FeedPage(emptyList(), null) }
        compose.onNodeWithText("Start a club").performClick()
        compose.onNodeWithText("Name").performTextInput("Tuesday")
        compose.onNodeWithText("Start club").performClick()
        compose.waitForIdle()
        assertEquals(listOf(9L), opened)
        compose.onAllNodesWithText("Start club").assertCountEquals(0)
    }
}
