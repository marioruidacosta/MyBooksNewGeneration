package com.mcosta.mybooks

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.composable
import com.mcosta.mybooks.brainshelf.game.WordIndex
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.brainshelf.BrainshelfHome
import com.mcosta.mybooks.ui.brainshelf.brainshelfFor
import com.mcosta.mybooks.ui.brainshelf.today.BrainshelfFrame
import com.mcosta.mybooks.ui.brainshelf.today.FakePlay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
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
    fun anEmptyLibraryOffersToAddTheFirstBooks() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()))
        val opened = mutableListOf<String>()
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme {
                    HomeScreen(
                        vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {},
                        onScan = { opened += "scan" }, onOpenSearch = { opened += "search" }, onImport = { opened += "import" },
                    )
                }
            }
        }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
        compose.waitForIdle()
        compose.onNodeWithText("Add your first books").assertExists()
        compose.onNodeWithText("Nothing on the go. Pick your next book from To read.").assertDoesNotExist()
        for (name in listOf("Scan", "Import", "Search")) compose.onNodeWithText(name).performClick()
        assertEquals(listOf("scan", "import", "search"), opened)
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
        // 2025 is over: archived, not in the carousel.
        homeWithGoals(2026 to 30, 2027 to 20, 2025 to 20)
        compose.onNodeWithText("2026 Reading Challenge").assertExists()
        compose.onNodeWithTag("activityDots").assertContentDescriptionEquals("Challenge 1 of 2")
        // The card takes the whole width: the next one doesn't peek in.
        compose.onNodeWithText("2027 Reading Challenge").assertDoesNotExist()
        compose.onNodeWithTag("activityPager").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithTag("activityDots").assertContentDescriptionEquals("Challenge 2 of 2")
        compose.onNodeWithText("2027 Reading Challenge").assertExists()
        // Each card opens the reading activity on its own challenge; this year's on today's.
        compose.onNodeWithText("2027 Reading Challenge").performClick()
        compose.onNodeWithTag("activityPager").performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithText("2026 Reading Challenge").performClick()
        assertEquals(listOf(com.mcosta.mybooks.ui.activity.ActivityFocus.Year(2027), null), openedActivity)
    }

    @Test
    fun oneChallengeShowsNoDots() {
        homeWithGoals(2026 to 30)
        compose.onNodeWithText("2026 Reading Challenge").assertExists()
        compose.onNodeWithTag("activityDots").assertDoesNotExist()
    }

    @Test
    fun moreListsBrainshelfAfterQuotes() {
        compose.setContent {
            MyBooksTheme {
                MoreScreen(
                    onOpenPhysical = {}, onOpenNews = {}, onOpenQuotes = {}, onOpenSettings = {}, signOut = null,
                    onOpenNotifications = {}, onOpenBrainshelf = {},
                )
            }
        }
        val rows = listOf("Notifications", "Physical library", "Book news", "Quotes", "Brainshelf", "Settings")
        val tops = rows.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("Six daily puzzles and the board").assertExists()
    }

    @Test
    fun moreHasNoBrainshelfWithoutSocial() {
        val signedIn = com.mcosta.mybooks.social.model.SessionState.SignedIn("u1", null)
        val withGame = TestSocial(signedIn).services.let {
            com.mcosta.mybooks.social.SocialServices(it.auth, it.profiles, it.friends, it.safety, it.activity, brainshelf = FakePlay())
        }
        // No community backend, nobody signed in, or no Brainshelf client: no row.
        assertNull(brainshelfFor(null, signedIn))
        assertNull(brainshelfFor(withGame, com.mcosta.mybooks.social.model.SessionState.SignedOut))
        assertNull(brainshelfFor(TestSocial(signedIn).services, signedIn))
        assertNotNull(brainshelfFor(withGame, signedIn))

        compose.setContent {
            MyBooksTheme { MoreScreen(onOpenPhysical = {}, onOpenNews = {}, onOpenQuotes = {}, onOpenSettings = {}, signOut = null) }
        }
        compose.onNodeWithText("Quotes").assertExists()
        compose.onNodeWithText("Brainshelf").assertDoesNotExist()
    }

    @Test
    fun brainshelfRowOpensToday() {
        compose.setContent {
            BrainshelfFrame {
                val nav = androidx.navigation.compose.rememberNavController()
                androidx.navigation.compose.NavHost(nav, startDestination = "more") {
                    composable("more") {
                        MoreScreen(
                            onOpenPhysical = {}, onOpenNews = {}, onOpenQuotes = {}, onOpenSettings = {}, signOut = null,
                            onOpenBrainshelf = { nav.navigate("brainshelf") },
                        )
                    }
                    composable("brainshelf") {
                        BrainshelfHome(
                            FakePlay(), words = { WordIndex(emptyList(), emptySet()) }, hasProfile = true,
                            onOpenAccount = {}, onBack = { nav.popBackStack() },
                            clock = { kotlin.time.Instant.parse("2026-12-14T10:00:00Z") },
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Brainshelf").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Secret Rule")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Today").assertIsSelected()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Quotes")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun wordAssetsArePackaged() {
        fun lines(name: String) = context.assets.open("brainshelf/$name").bufferedReader().useLines { seq -> seq.filter { it.isNotBlank() }.toList() }
        val words = lines("words.txt")
        assertTrue("words.txt has ${words.size} lines", words.size > 25_000)
        assertTrue(words.contains("ocean"))
        val common = lines("common-words.txt")
        assertTrue("common-words.txt has ${common.size} lines", common.size > 10_000)
    }

    /** The pencil beside the percentage says progress can be updated; before, only a long press did it. */
    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun tappingTheProgressOpensItsUpdate() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        runBlocking {
            repo.save(Book(title = "Stoner", authors = "John Williams", status = ReadingStatus.READING, progressPercent = 26))
            repo.save(Book(title = "Emma", authors = "Jane Austen", status = ReadingStatus.READING))
        }
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()))
        val opened = mutableListOf<Long>()
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme {
                    HomeScreen(vm, SnackbarHostState(), onOpenBook = { opened += it }, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {})
                }
            }
        }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
        compose.waitForIdle()
        compose.onNodeWithText("Just started").assertExists()
        compose.onNodeWithText("26%").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Pages").assertExists()
        assertEquals(emptyList<Long>(), opened)
    }

    /** Every card of "Reading now" has the same parts at the same height: a bar without progress too, and room for two lines of title. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theBooksBeingReadLineUp() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val long = "The Long Way to a Small, Angry Planet"
        runBlocking {
            repo.save(Book(title = long, authors = "Becky Chambers", status = ReadingStatus.READING, progressPercent = 26))
            repo.save(Book(title = "Emma", authors = "Jane Austen", status = ReadingStatus.READING))
        }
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
        val far = compose.onNodeWithText("26%", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val started = compose.onNodeWithText("Just started", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the words under the bar", far.top.value, started.top.value, 0.5f)
        // A cover without a picture repeats the title: the caption is the lowest one.
        fun caption(title: String) = compose.onAllNodesWithText(title, useUnmergedTree = true).run {
            fetchSemanticsNodes().indices.map { get(it).getUnclippedBoundsInRoot() }.maxBy { it.top }
        }
        val two = caption(long)
        val one = caption("Emma")
        assertEquals("the titles start together", two.top.value, one.top.value, 0.5f)
        assertEquals("the titles take the same room", two.bottom.value, one.bottom.value, 0.5f)
        // As on the website: the title, then the bar and the words under it.
        assertTrue("the title is above the progress", two.bottom < far.top)
        // The words stand close under their bar, not in the middle of the finger's place, which is over both:
        // from the title 8 dp to the bar, Libravio's bar of 8 dp, then 6 dp.
        assertEquals("from the title to the words", 22f, (far.top - two.bottom).value, 0.5f)
        val button = compose.onNodeWithText("26%").getUnclippedBoundsInRoot()
        assertTrue("$button", button.top < far.top - 8.dp && button.bottom - button.top >= 40.dp)
        // No row of suggested books on Home.
        compose.onNodeWithText("Suggested for you").assertDoesNotExist()
    }

    /** The typewriter letters of Card Catalogue are wide: with large letters "Just started" makes itself smaller and leaves room for the pencil. */
    @Test
    fun justStartedLeavesRoomForItsPencil() {
        RuntimeEnvironment.setFontScale(1.3f)
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        runBlocking { repo.save(Book(title = "Emma", authors = "Jane Austen", status = ReadingStatus.READING)) }
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()))
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme(Look.CARD_CATALOGUE) {
                    HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {})
                }
            }
        }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
        compose.waitForIdle()
        val said = compose.onNodeWithText("Just started", useUnmergedTree = true)
        val bounds = said.getUnclippedBoundsInRoot()
        // The card is 112 dp wide; the pencil takes 14 of them, after a space of 4.
        assertTrue("${bounds.right - bounds.left} wide", bounds.right - bounds.left <= 94.5.dp)
        val layouts = mutableListOf<TextLayoutResult>()
        said.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!(layouts)
        assertEquals("lines", 1, layouts.single().lineCount)
        assertFalse("cut off", layouts.single().hasVisualOverflow)
    }
}
