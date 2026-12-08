package com.mcosta.mybooks

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.notifications.NoticeCenter
import com.mcosta.mybooks.notifications.NoticeInputs
import com.mcosta.mybooks.notifications.NoticeStore
import com.mcosta.mybooks.notifications.NoticeTarget
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.notifications.NoticesBell
import com.mcosta.mybooks.ui.notifications.NoticesScreen
import com.mcosta.mybooks.ui.notifications.NoticesViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoticesBellUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }
    private val now = Instant.parse("2026-12-08T12:00:00Z")
    private fun center(requests: List<Person>) = NoticeCenter(
        source = { NoticeInputs(emptyList(), emptyList(), requests, emptyList(), emptyList(), "me", emptyMap(), emptyList()) },
        store = NoticeStore(prefs), clock = { Instant.parse("2026-12-08T10:00:00Z") }, zone = { TimeZone.UTC },
    )

    @Test
    fun theBellOpensThePageAndAsksToNotifyOnce() {
        val people = (1..10).map { Person("p$it", "p$it", "Person $it", null) }
        var asked = 0
        var opened = 0
        val vm = NoticesViewModel(center(people)) { asked++; true }
        compose.setContent { MyBooksTheme { NoticesBell(vm, onOpenList = { opened++ }) } }

        compose.onNodeWithText("9+").assertExists()
        compose.onNodeWithTag("notices-bell").performClick()
        compose.onNodeWithTag("notices-bell").performClick()
        compose.waitForIdle()
        assertEquals(2, opened)
        assertEquals(1, asked)                                      // the first opening asks to notify
    }

    @Test
    fun thePageReadsOnlyTheTappedRowAndMarkAllReadTheRest() {
        val people = (1..10).map { Person("p$it", "p$it", "Person $it", null) }
        val vm = NoticesViewModel(center(people))
        var opened: NoticeTarget? = null
        var favourites = false
        var back = false
        compose.setContent {
            MyBooksTheme { NoticesScreen(vm, onBack = { back = true }, onOpen = { opened = it }, onOpenFavouriteAuthors = { favourites = true }, now = { now }) }
        }

        compose.onNodeWithText("Notifications").assertExists()
        fun unread(i: Int) = hasText("Person $i wants to be friends") and hasTestTag("notice-unread")
        compose.onNode(unread(1)).assertExists()                    // opening the page reads nothing
        compose.onNode(unread(2)).assertExists()
        compose.onAllNodesWithText("2 hours ago").onFirst().assertExists()
        compose.onNodeWithText("Person 1 wants to be friends").performClick()
        compose.waitForIdle()
        assertEquals(NoticeTarget.People, opened)
        assertEquals(setOf("request:p1"), center(people).read)      // only that one, kept on the device
        compose.onNode(unread(1)).assertDoesNotExist()
        compose.onNode(unread(2)).assertExists()

        compose.onNodeWithText("Mark all read").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithTag("notice-unread").assertCountEquals(0)
        compose.onNode(hasText("Person 1 wants to be friends")).assertExists()
        compose.onNodeWithText("Mark all read").assertDoesNotExist()
        assertEquals(people.map { "request:${it.id}" }.toSet(), center(people).read)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Favourite authors"))
        compose.onNodeWithText("Favourite authors").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assert(favourites && back)
    }

    @Test
    fun anEmptyPageSaysNothingNew() {
        val vm = NoticesViewModel(center(emptyList()))
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onBack = {}, onOpen = {}, onOpenFavouriteAuthors = {}) } }
        compose.onNodeWithText("Nothing new").assertExists()
    }
}
