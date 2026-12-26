package com.mcosta.mybooks

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.LoanReminder
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.platform.DocumentPicker
import org.junit.After
import com.mcosta.mybooks.notifications.NoticeKind
import com.mcosta.mybooks.notifications.NoticeSwitches
import com.mcosta.mybooks.platform.MonthlyAlerts
import com.mcosta.mybooks.ui.settings.SettingsScreen
import com.mcosta.mybooks.ui.settings.SettingsViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsNoticesUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "settings-notices-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }

    @Test
    fun eachKindOfPhoneNotificationHasItsSwitchAndFavouriteAuthorsTheirPage() {
        var asked = 0
        val platform = object : MonthlyAlerts {
            override suspend fun enable(): Boolean { asked++; return true }
            override fun disable() {}
        }
        val switches = NoticeSwitches(prefs)
        val loans = LoanReminder(prefs)
        var openedAuthors = false
        var openedPublishers = false
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        }
        val vm = SettingsViewModel(repo, documents, noticeSwitches = switches, noticePlatform = platform, loanReminder = loans)
        compose.setContent { MyBooksTheme { SettingsScreen(vm, onOpenFavouriteAuthors = { openedAuthors = true }, onOpenFavouritePublishers = { openedPublishers = true }) } }

        for (label in listOf("Year in review", "Friends", "Reading reminders", "Favourite authors", "New editions", "Favourite publishers")) {
            compose.onNodeWithTag("notice-switch:$label").performScrollTo().assertIsOn()
        }
        compose.onNodeWithTag("notice-switch:Reading reminders").performClick()
        compose.onNodeWithTag("notice-switch:Reading reminders").assertIsOff()
        assertFalse(switches.allows(NoticeKind.STALLED))
        compose.onNodeWithTag("notice-switch:Reading reminders").performClick()
        compose.waitForIdle()
        assertEquals(1, asked)        // turning one on asks the phone for permission to notify
        compose.onNodeWithText("30 days").performScrollTo().assertIsSelected()
        compose.onNodeWithText("90 days").performClick()
        compose.onNodeWithText("90 days").assertIsSelected()
        compose.waitForIdle()
        assertEquals(2, asked)
        compose.onNodeWithText("Never").performClick()
        compose.onNodeWithText("Never").assertIsSelected()
        assertEquals(null, loans.days.value)
        compose.waitForIdle()
        assertEquals(2, asked)
        compose.onNodeWithText("Choose favourite authors").performScrollTo().performClick()
        assert(openedAuthors)
        compose.onNodeWithText("Choose favourite publishers").performScrollTo().performClick()
        assert(openedPublishers)
    }
}
