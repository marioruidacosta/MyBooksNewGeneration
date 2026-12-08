package com.mcosta.mybooks

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.ProfileService
import com.mcosta.mybooks.social.SafetyService
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.social.ActivityEntryScreen
import com.mcosta.mybooks.ui.social.ActivityEntryViewModel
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
class ActivityEntryUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val me = Person("me", "me", "Me", null)
    private val ana = Person("ana", "ana", "Ana", null)
    private val rui = Person("rui", "rui", "Rui", null)
    private val entry = FeedEntry(
        id = 7, actor = me, kind = ActivityKind.FINISHED, rating = null, progress = null, createdAt = Instant.fromEpochSeconds(1_800_000_000),
        book = FeedBook("b", null, "Os Maias", "Eça de Queirós", null), review = null, likeCount = 2, likedByMe = false,
    )

    private fun social(found: FeedEntry?) = SocialServices(
        TestSocial(SessionState.SignedIn("me", null)).auth, fake<ProfileService>(), fake<FriendsService>(), fake<SafetyService>(),
        fake<ActivityService> { name -> when (name) { "activityEntry" -> found; "likers" -> listOf(ana, rui); else -> throw IllegalStateException("offline") } },
    )

    @Test
    fun aLikedActivityShowsWithWhoLikedIt() {
        var opened: String? = null
        val vm = ActivityEntryViewModel(social(entry), 7)
        compose.setContent { MyBooksTheme { ActivityEntryScreen(vm, onBack = {}, onOpenPerson = { opened = it }) } }
        compose.onNodeWithText("Os Maias", substring = true).assertExists()
        compose.onNodeWithText("Liked by").assertExists()
        compose.onNodeWithText("Ana").assertExists()
        compose.onNodeWithText("Rui").performScrollTo().performClick()
        assertEquals("rui", opened)
    }

    @Test
    fun aGoneActivitySaysSo() {
        val vm = ActivityEntryViewModel(social(null), 7)
        compose.setContent { MyBooksTheme { ActivityEntryScreen(vm, onBack = {}, onOpenPerson = {}) } }
        compose.onNodeWithText("This activity is no longer available.").assertExists()
    }
}
