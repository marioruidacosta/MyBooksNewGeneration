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
import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.ui.noticeRoute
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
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
        store = NoticeStore(prefs), clock = { Instant.parse("2026-12-08T10:00:00Z") }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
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
        var publishers = false
        compose.setContent {
            MyBooksTheme { NoticesScreen(vm, onOpen = { opened = it }, onOpenFavouriteAuthors = { favourites = true }, onOpenFavouritePublishers = { publishers = true }, now = { now }) }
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
        compose.waitForIdle()
        assert(favourites)
        compose.onNodeWithText("Favourite publishers").performClick()
        assert(publishers)
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()   // a page under More: no back arrow
    }

    @Test
    fun aNewEditionOpensItsPageInNewInPortugal() {
        val maias = Book(id = 4, isbn = "9789720000001", title = "Os Maias", authors = "Eça de Queirós")
        val listed = ReleaseBook(id = "1", isbn = "9780000000001", title = "Os Maias", authors = listOf("Eça de Queirós"), publisher = "Porto Editora")
        val c = NoticeCenter(
            source = { NoticeInputs(listOf(maias), emptyList(), emptyList(), emptyList(), emptyList(), "me", mapOf("2026-11" to listOf(listed)), emptyList()) },
            store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
        )
        var opened: NoticeTarget? = null
        val vm = NoticesViewModel(c)
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onOpen = { opened = it }, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}, now = { now }) } }
        compose.onNodeWithText("New edition of Os Maias · Porto Editora").performClick()
        compose.waitForIdle()
        assertEquals(NoticeTarget.Release("2026-11", "1"), opened)
        assertEquals("releases/2026-11/book/1", noticeRoute(opened!!))
    }

    @Test
    fun thePageOpensWithTheLastListAtOnce() {
        val people = (1..3).map { Person("p$it", "p$it", "Person $it", null) }
        var calls = 0
        val c = NoticeCenter(
            source = { if (calls++ > 0) awaitCancellation(); NoticeInputs(emptyList(), emptyList(), people, emptyList(), emptyList(), "me", emptyMap(), emptyList()) },
            store = NoticeStore(prefs), clock = { Instant.parse("2026-12-08T10:00:00Z") }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
        )
        runBlocking { c.refresh() }   // the bell on Home made it; the page's own refresh never answers
        val vm = NoticesViewModel(c)
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onOpen = {}, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}, now = { now }) } }
        compose.onNodeWithText("Person 1 wants to be friends").assertExists()
        compose.onNodeWithText("Nothing new").assertDoesNotExist()
    }

    @Test
    fun whileTheFirstListLoadsItNeverSaysNothingNew() {
        val loading = NoticeCenter(source = { awaitCancellation() }, store = NoticeStore(prefs), dispatcher = Dispatchers.Unconfined)
        val vm = NoticesViewModel(loading)
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onOpen = {}, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Nothing new").assertDoesNotExist()
    }

    @Test
    fun anEmptyPageSaysNothingNew() {
        val vm = NoticesViewModel(center(emptyList()))
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onOpen = {}, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}) } }
        compose.onNodeWithText("Nothing new").assertExists()
    }
}
