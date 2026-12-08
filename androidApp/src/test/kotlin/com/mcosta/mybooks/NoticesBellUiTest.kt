package com.mcosta.mybooks

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.notifications.NoticeCenter
import com.mcosta.mybooks.notifications.NoticeInputs
import com.mcosta.mybooks.notifications.NoticeStore
import com.mcosta.mybooks.notifications.NoticeTarget
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.notifications.NoticesBell
import com.mcosta.mybooks.ui.notifications.NoticesViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Instant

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
    private fun center(requests: List<Person>) = NoticeCenter(
        source = { NoticeInputs(emptyList(), emptyList(), requests, emptyList(), emptyList(), "me", emptyMap(), emptyList()) },
        store = NoticeStore(prefs), clock = { Instant.parse("2026-12-08T10:00:00Z") }, zone = { TimeZone.UTC },
    )

    @Test
    fun openingReadsOnlyTheTappedRowAndMarkAllReadTheRest() {
        val people = (1..10).map { Person("p$it", "p$it", "Person $it", null) }
        var asked = 0
        val vm = NoticesViewModel(center(people)) { asked++; true }
        var opened: NoticeTarget? = null
        var favourites = false
        compose.setContent { MyBooksTheme { NoticesBell(vm, onOpen = { opened = it }, onOpenFavouriteAuthors = { favourites = true }) } }

        compose.onNodeWithText("9+").assertExists()
        compose.onNodeWithTag("notices-bell").performClick()
        compose.onNodeWithText("Notifications").assertExists()
        compose.onNodeWithText("9+").assertExists()                // opening the list reads nothing
        compose.onNodeWithText("Person 1 wants to be friends").performClick()
        compose.waitForIdle()
        assertEquals(NoticeTarget.People, opened)
        assertEquals(1, asked)                                      // the first opening asks to notify
        assertEquals(setOf("request:p1"), center(people).read)      // only that one, kept on the device
        compose.onNodeWithText("9").assertExists()

        compose.onNodeWithTag("notices-bell").performClick()
        compose.onNodeWithText("Mark all read").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("9").assertDoesNotExist()
        assertEquals(people.map { "request:${it.id}" }.toSet(), center(people).read)
        compose.onNodeWithText("Favourite authors").performClick()
        compose.waitForIdle()
        assert(favourites)
        assertEquals(1, asked)
    }

    @Test
    fun anEmptyListSaysNothingNew() {
        val vm = NoticesViewModel(center(emptyList()))
        compose.setContent { MyBooksTheme { NoticesBell(vm, onOpen = {}, onOpenFavouriteAuthors = {}) } }
        compose.onNodeWithTag("notices-bell").performClick()
        compose.onNodeWithText("Nothing new").assertExists()
    }
}
