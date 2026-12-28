package com.mcosta.mybooks

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewModelScope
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
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.FeedPage
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.ui.social.ActivityScreen
import com.mcosta.mybooks.ui.social.ActivityViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Instant

/** The way from Community to the book clubs, whatever the feed below it does, and the feed's heading. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h1200dp")
class ClubsOnCommunityUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val db = createAndroidDatabase(ApplicationProvider.getApplicationContext<Application>(), "clubs-${System.nanoTime()}.db")
    private var clubsOpened = 0
    private var peopleOpened = 0

    /** The feed's own work: it reads the library until it ends, so it has to end before the database closes. */
    private var work: Job? = null

    @After
    fun tearDown() {
        work?.cancel()
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            work?.isCompleted != false
        }
        db.close()
    }

    private fun community(mine: MyClubs = tuesday, feed: () -> FeedPage) {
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
        work = vm.viewModelScope.coroutineContext.job
        val clubs = clubsViewModel(TestClubs(mine = mine), ana)
        compose.setContent {
            MyBooksTheme {
                ActivityScreen(
                    vm, onJoin = {}, onFindPeople = {}, onOpenPerson = {}, onOpenFriends = { peopleOpened++ },
                    clubs = clubs, onOpenClubs = { clubsOpened++ },
                )
            }
        }
        compose.waitForIdle()
    }

    private val entry = FeedEntry(
        id = 1, actor = ana, kind = ActivityKind.FINISHED, rating = null, progress = null, createdAt = Instant.fromEpochSeconds(1_800_000_000),
        book = FeedBook("b1", null, "Emma", "A", null), review = null, likeCount = 0, likedByMe = false,
    )

    @Test
    fun theButtonsAreOnBothTabsWithoutTheClubsThemselves() {
        community { FeedPage(emptyList(), null) }
        compose.onNodeWithText("Book clubs").performClick()
        compose.onNodeWithText("People").performClick()
        assertEquals(1 to 1, clubsOpened to peopleOpened)
        compose.onAllNodesWithText("Tuesday").assertCountEquals(0)
        compose.onNodeWithText("Everyone").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Book clubs").assertExists()
    }

    @Test
    fun invitationsWaitingAreCounted() {
        community(MyClubs(invitations = listOf(ClubInvitation(3, "Night", 2, "Ana", ana), ClubInvitation(4, "Day", 2, "Ana", ana)))) { FeedPage(emptyList(), null) }
        compose.onNodeWithText("Book clubs (2 waiting)").assertExists()
    }

    @Test
    fun theButtonsStayWhenTheFeedCannotLoad() {
        community { error("offline") }
        compose.onNodeWithText("Book clubs").assertExists()
        compose.onNodeWithText("Retry").assertExists()
        compose.onAllNodesWithText("Feed").assertCountEquals(0)
    }

    @Test
    fun theFeedHasAHeading() {
        community { FeedPage(listOf(entry), null) }
        compose.onNodeWithText("Feed").assertExists()
    }
}

private val tuesday = MyClubs(listOf(ClubSummary(3, "Tuesday", 4, emptyList(), emptyList())))
