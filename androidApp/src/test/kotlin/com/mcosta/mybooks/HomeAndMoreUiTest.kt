package com.mcosta.mybooks

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.components.OWL_TITLE_TAG
import com.mcosta.mybooks.ui.home.HomeScreen
import com.mcosta.mybooks.ui.home.HomeViewModel
import com.mcosta.mybooks.ui.settings.MoreScreen
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Home opens with the reading activity, as the website does; Book news and Settings live under More. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeAndMoreUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "home-more-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun theReadingActivityComesBeforeTheBooksBeingRead() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        runBlocking { repo.save(Book(title = "Stoner", authors = "John Williams", status = ReadingStatus.READING)) }
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()))
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme {
                    HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {})
                }
            }
        }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
        compose.waitForIdle()

        val activity = compose.onNodeWithText("Your reading activity").getUnclippedBoundsInRoot().top
        val reading = compose.onNodeWithText("Reading now").getUnclippedBoundsInRoot().top
        assertTrue("activity at $activity, Reading at $reading", activity < reading)
    }

    @Test
    fun theOwlSitsLeftOfTheNameAtTheTop() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()))
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme {
                    HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {})
                }
            }
        }
        compose.waitForIdle()

        val owl = compose.onNodeWithTag(OWL_TITLE_TAG).getUnclippedBoundsInRoot()
        val name = compose.onNodeWithText(APP_NAME).getUnclippedBoundsInRoot()
        assertTrue("owl ends at ${owl.right}, name starts at ${name.left}", owl.right <= name.left)
        assertTrue("owl $owl, name $name", owl.top < name.bottom && name.top < owl.bottom)
    }

    @Test
    fun theAddMenuHasOneScanEntry() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()))
        var scans = 0
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme {
                    HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = { scans++ })
                }
            }
        }
        compose.onNodeWithContentDescription("Add book").performClick()
        compose.onNodeWithText("Scan several").assertDoesNotExist()
        compose.onNodeWithText("Scan barcode").assertDoesNotExist()
        compose.onNodeWithText("Scan books").performClick()
        assertEquals(1, scans)
    }

    @Test
    fun homeSearchIconOpensSearchAndThereIsNoBot() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()))
        var searches = 0
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme {
                    HomeScreen(
                        vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {},
                        onOpenSearch = { searches++ },
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("BookNerd").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search").performClick()
        assertEquals(1, searches)
    }

    @Test
    fun moreOpensBookNewsAndSettings() {
        val opened = mutableListOf<String>()
        compose.setContent {
            MyBooksTheme { MoreScreen(onOpenPhysical = {}, onOpenNews = { opened += "news" }, onOpenQuotes = { opened += "quotes" }, onOpenSettings = { opened += "settings" }, signOut = null, onOpenNotifications = { opened += "notifications" }) }
        }
        compose.onNodeWithText("Notifications").performClick()
        compose.onNodeWithText("Book news").performClick()
        compose.onNodeWithText("Quotes").performClick()
        compose.onNodeWithText("Settings").performClick()
        assertEquals(listOf("notifications", "news", "quotes", "settings"), opened)
    }

    @Test
    fun moreSignsOutLast() {
        val social = TestSocial(com.mcosta.mybooks.social.model.SessionState.SignedIn("u1", null))
        val vm = com.mcosta.mybooks.ui.social.SignOutViewModel(social.services)
        compose.setContent {
            MyBooksTheme {
                MoreScreen(onOpenPhysical = {}, onOpenNews = {}, onOpenQuotes = {}, onOpenSettings = {}, signOut = { com.mcosta.mybooks.ui.social.SignOutRow(vm) })
            }
        }
        val settings = compose.onNodeWithText("Settings").getUnclippedBoundsInRoot().top
        val signOut = compose.onNodeWithText("Sign out").getUnclippedBoundsInRoot().top
        assertTrue("Settings at $settings, Sign out at $signOut", settings < signOut)
        compose.onNodeWithText("Leave this account on this phone").assertExists()
        compose.onNodeWithText("Sign out").performClick()
        compose.waitUntil(5_000) { social.session.value == com.mcosta.mybooks.social.model.SessionState.SignedOut }
    }

    @Test
    fun settingsCallsTheAccountSectionAccount() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val documents = object : com.mcosta.mybooks.platform.DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        }
        val vm = com.mcosta.mybooks.ui.settings.SettingsViewModel(repo, documents)
        compose.setContent {
            MyBooksTheme { com.mcosta.mybooks.ui.settings.SettingsScreen(vm, accountLabel = "Your account", onOpenAccount = {}) }
        }
        compose.onNodeWithText("Account").assertExists()
        compose.onNodeWithText("Community").assertDoesNotExist()
    }

    private val openedActivity = mutableListOf<com.mcosta.mybooks.ui.activity.ActivityFocus?>()

    private fun homeWithGoals(vararg goals: Pair<Int, Int>): HomeViewModel {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val challenges = ChallengeRepository(db.challengeDao())
        runBlocking { for ((year, goal) in goals) challenges.setGoal(year, goal) }
        val vm = HomeViewModel(repo, challenges, today = { kotlinx.datetime.LocalDate(2026, 12, 6) })
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme {
                    HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = { openedActivity += it }, onAddManually = {}, onScan = {})
                }
            }
        }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
        compose.waitForIdle()
        return vm
    }

    @Test
    fun readingActivitySwipesBetweenChallenges() {
        homeWithGoals(2026 to 30, 2025 to 20)
        compose.onNodeWithText("2026 Reading Challenge").assertExists()
        compose.onNodeWithTag("activityDots").assertContentDescriptionEquals("Challenge 1 of 2")
        // The card takes the whole width: the next one doesn't peek in.
        compose.onNodeWithText("2025 Reading Challenge").assertDoesNotExist()
        compose.onNodeWithTag("activityPager").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithTag("activityDots").assertContentDescriptionEquals("Challenge 2 of 2")
        compose.onNodeWithText("2025 Reading Challenge").assertExists()
        // Each card opens the reading activity on its own challenge; this year's on today's.
        compose.onNodeWithText("2025 Reading Challenge").performClick()
        compose.onNodeWithTag("activityPager").performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithText("2026 Reading Challenge").performClick()
        assertEquals(listOf(com.mcosta.mybooks.ui.activity.ActivityFocus.Year(2025), null), openedActivity)
    }

    @Test
    fun oneChallengeShowsNoDots() {
        homeWithGoals(2026 to 30)
        compose.onNodeWithText("2026 Reading Challenge").assertExists()
        compose.onNodeWithTag("activityDots").assertDoesNotExist()
    }
}
