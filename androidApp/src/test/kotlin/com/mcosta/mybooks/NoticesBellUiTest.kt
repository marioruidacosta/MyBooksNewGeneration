package com.mcosta.mybooks

import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import android.os.Looper
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.ui.noticeRoute
import com.mcosta.mybooks.notifications.NoticeCenter
import com.mcosta.mybooks.notifications.NoticeInputs
import com.mcosta.mybooks.notifications.NoticeStore
import com.mcosta.mybooks.notifications.NoticeTarget
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.notifications.NoticesBell
import com.mcosta.mybooks.ui.notifications.NoticesScreen
import com.mcosta.mybooks.ui.notifications.NoticesViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import java.time.Duration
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
import org.robolectric.Shadows.shadowOf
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

    /** While the app is on screen; [the page][NoticesScreen] too. */
    @Test
    fun theBellLooksAgainEveryFiveMinutes() {
        var asked = 0
        val vm = NoticesViewModel(NoticeCenter(
            source = { asked++; NoticeInputs(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "me", emptyMap(), emptyList()) },
            store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
        ))
        val screen = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        screen.lifecycle.currentState = Lifecycle.State.RESUMED
        compose.mainClock.autoAdvance = false
        compose.setContent { CompositionLocalProvider(LocalLifecycleOwner provides screen) { MyBooksTheme { NoticesBell(vm, onOpenList = {}) } } }
        fun pass(minutes: Long) {
            compose.mainClock.advanceTimeBy(minutes * 60_000)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(minutes))
        }
        pass(1)
        assertEquals(1, asked)
        pass(5)
        assertEquals(2, asked)
        pass(5)
        assertEquals(3, asked)
        // Not while another app is on screen, and at once when back.
        screen.lifecycle.currentState = Lifecycle.State.CREATED
        pass(20)
        assertEquals(3, asked)
        screen.lifecycle.currentState = Lifecycle.State.RESUMED
        pass(1)
        assertEquals(4, asked)
    }

    /** The account ended: its people and clubs go from the open page too, and the list is made again without them. */
    @Test
    fun theOpenPageForgetsAnEndedAccount() {
        var people = listOf(Person("p1", "p1", "Person 1", null))
        val c = NoticeCenter(
            source = { NoticeInputs(emptyList(), emptyList(), people, emptyList(), emptyList(), "me", emptyMap(), emptyList()) },
            store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
        )
        val vm = NoticesViewModel(c)
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onOpen = {}, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}, now = { now }) } }
        compose.onNodeWithText("Person 1 wants to be friends").assertExists()
        people = emptyList()
        compose.runOnIdle { c.forget() }
        compose.onNodeWithText("Person 1 wants to be friends").assertDoesNotExist()
        compose.onNodeWithText("Nothing new").assertExists()
    }

    @Test
    fun aClubsNoticeOpensTheClub() {
        val at = Instant.parse("2026-12-08T10:00:00Z")
        val news = listOf(
            ClubNews(ClubNews.Kind.STARTED, 3, "Tuesday readers", "Rui", null, 5, CoverBook("Emma", "Jane Austen", null), at),
            ClubNews(ClubNews.Kind.INVITED, 4, "Crime on Fridays", "Ana", null, null, null, at),
        )
        val vm = NoticesViewModel(NoticeCenter(
            source = { NoticeInputs(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "me", emptyMap(), emptyList(), clubNews = news) },
            store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
        ))
        val opened = mutableListOf<NoticeTarget>()
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onOpen = { opened += it }, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}, now = { now }) } }
        compose.onNodeWithText("Tuesday readers started Emma").performClick()
        compose.onNodeWithText("Ana invited you to Crime on Fridays").performClick()
        compose.waitForIdle()
        assertEquals(listOf("club/3", "clubs"), opened.map { noticeRoute(it) })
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

    @Test
    fun aLentBookIsReturnedOrAskedAboutLaterFromItsRow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "notices-${System.nanoTime()}.db"
        val db = createAndroidDatabase(context, dbName)
        val books = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val since = Instant.parse("2026-10-20T09:00:00Z").toEpochMilliseconds()
        val (dune, emma) = runBlocking {
            listOf("Dune" to "Ana", "Emma" to "Rui").map { (title, person) ->
                (books.save(Book(title = title)) as SaveResult.Saved).id.also { books.lend(it, person, since) }
            }
        }
        val c = NoticeCenter(
            source = {
                NoticeInputs(listOf(books.getBook(dune)!!, books.getBook(emma)!!), emptyList(), emptyList(), emptyList(), emptyList(), "me", emptyMap(), emptyList(), lentDays = 30)
            },
            store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
        )
        val vm = NoticesViewModel(c, books = books)
        fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        fun until(ready: () -> Boolean) = compose.waitUntil(30_000) { shadowOf(Looper.getMainLooper()).idle(); ready() }
        compose.setContent { MyBooksTheme { NoticesScreen(vm, onOpen = {}, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}, now = { now }) } }

        until { shows("Ana has had Dune for 49 days") && shows("Rui has had Emma for 49 days") }
        compose.onAllNodesWithText("Returned").onFirst().performClick()
        until { shows("“Dune” is back") }
        assertEquals(null, runBlocking { books.getBook(dune) }!!.lentTo)
        assert(!shows("Ana has had Dune for 49 days"))
        compose.onNodeWithText("Undo").performClick()
        until { shows("Ana has had Dune for 49 days") }
        assertEquals("Ana" to since, runBlocking { books.getBook(dune) }!!.let { it.lentTo to it.lentOn })

        compose.onAllNodesWithText("Remind me later").onFirst().performClick()
        until { !shows("Ana has had Dune for 49 days") }
        assertEquals(setOf("$dune"), NoticeStore(prefs).load().later.keys)
        assertEquals("Ana", runBlocking { books.getBook(dune) }!!.lentTo)
        db.close()
        context.deleteDatabase(dbName)
    }
}
