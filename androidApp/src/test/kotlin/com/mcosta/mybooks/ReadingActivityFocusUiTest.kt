package com.mcosta.mybooks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performClick
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.challenges.DatedChallenges
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.activity.ActivityFocus
import com.mcosta.mybooks.ui.activity.ReadingActivityScreen
import com.mcosta.mybooks.ui.activity.ReadingActivityViewModel
import com.mcosta.mybooks.ui.components.LocalOwlClips
import com.mcosta.mybooks.ui.components.OWL_DONE_TAG
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** A challenge tapped on Home opens the reading activity on that challenge. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReadingActivityFocusUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "activity-focus-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val utc = TimeZone.UTC

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private val opened = mutableListOf<ActivityFocus>()
    private val clips = mutableListOf<String>()
    private lateinit var goals: ChallengeRepository

    private fun show(focus: ActivityFocus, setUp: suspend (BookRepository, ChallengeRepository, DatedChallenges) -> Unit) {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val challenges = ChallengeRepository(db.challengeDao())
        goals = challenges
        val values = mutableMapOf<String, String>()
        val prefs = object : Preferences {
            override fun get(key: String) = values[key]
            override fun set(key: String, value: String) { values[key] = value }
        }
        val dated = DatedChallenges(prefs, { values.keys }, {})
        runBlocking { setUp(repo, challenges, dated) }
        val vm = ReadingActivityViewModel(repo, challenges, today = { LocalDate(2026, 11, 3) }, timeZone = utc, dated = dated, focus = focus)
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalOwlClips provides { clips += it; Bitmap.createBitmap(4, 7, Bitmap.Config.ARGB_8888).asImageBitmap() },
            ) {
                MyBooksTheme { ReadingActivityScreen(vm, onOpenBook = {}, onOpenYear = {}, onOpenChallenge = { opened += it }) }
            }
        }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
        compose.waitForIdle()
    }

    private suspend fun BookRepository.read(title: String, date: String) {
        save(Book(title = title, status = ReadingStatus.READ, dateRead = LocalDate.parse(date).atStartOfDayIn(utc).toEpochMilliseconds()))
    }

    @Test
    fun aPastYearShowsItsChallengeAndBooks() {
        show(ActivityFocus.Year(2025)) { repo, challenges, _ ->
            repo.read("Old", "2025-06-01")
            repo.read("New", "2026-10-01")
            challenges.setGoal(2025, 10)
        }
        compose.onNodeWithText("2025 Reading Challenge").assertExists()
        compose.onNodeWithText("1 of 10 books").assertExists()
        // Below the statistics, off screen at first.
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Read in 2025 · 1"))
        compose.onNodeWithText("Read in 2025 · 1").assertExists()
    }

    @Test
    fun aChallengeWithDatesShowsItsOwnView() {
        show(ActivityFocus.Dated("a")) { repo, _, dated ->
            repo.read("Oct", "2026-10-20")
            repo.read("Sep", "2026-09-30")
            dated.save(DatedChallenge("a", "Autumn", 4, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-30")))
        }
        compose.onNodeWithText("Autumn").assertExists()
        compose.onNodeWithText("1 of 4 books").assertExists()
        compose.onNodeWithText("Read in this challenge · 1").assertExists()
        compose.onNodeWithText("Read in 2026", substring = true).assertDoesNotExist()
    }

    @Test
    fun everyOtherChallengeOpensItsOwnPage() {
        show(ActivityFocus.Dated("a")) { _, challenges, dated ->
            dated.save(DatedChallenge("a", "Xmas Break", 4, LocalDate.parse("2026-12-20"), LocalDate.parse("2027-01-06")))
            dated.save(DatedChallenge("s", "Summer", 2, LocalDate.parse("2026-06-01"), LocalDate.parse("2026-09-30")))
            challenges.setGoal(2026, 10)
            challenges.setGoal(2027, 30)
        }
        // A challenge with dates has no year statistics.
        compose.onNodeWithText("Statistics").assertDoesNotExist()
        compose.onNodeWithText("in review", substring = true).assertDoesNotExist()
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("2026 · 0 of 10 books"))
        compose.onNodeWithText("2026 · 0 of 10 books").performClick()
        list.performScrollToNode(hasText("2027 · 0 of 30 books"))
        compose.onNodeWithText("2027 · 0 of 30 books").performClick()
        // Summer ended on 30 September: it is under Archived.
        list.performScrollToNode(hasText("Archived (1)"))
        compose.onNodeWithText("Archived (1)").performClick()
        list.performScrollToNode(hasText("Summer · 0 of 2 books"))
        compose.onNodeWithText("Summer · 0 of 2 books").performClick()
        assertEquals(listOf(ActivityFocus.Year(2026), ActivityFocus.Year(2027), ActivityFocus.Dated("s")), opened)
    }

    private fun withPastChallenges() = show(ActivityFocus.Year(2026)) { _, challenges, dated ->
        dated.save(DatedChallenge("s", "Summer", 2, LocalDate.parse("2026-06-01"), LocalDate.parse("2026-09-30")))
        challenges.setGoal(2025, 10)
        challenges.setGoal(2026, 12)
    }

    @Test
    fun archivedChallengesHideBehindTheirButton() {
        withPastChallenges()
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("Archived (2)"))
        compose.onNodeWithText("New challenge", substring = true).assertExists()
        compose.onNodeWithText("2025 · 0 of 10 books").assertDoesNotExist()
        compose.onNodeWithText("Summer · 0 of 2 books").assertDoesNotExist()
        compose.onNodeWithText("Archived (2)").performClick()
        list.performScrollToNode(hasText("2025 · 0 of 10 books"))
        compose.onNodeWithText("Archived").assertExists()
        compose.onNodeWithText("Summer · 0 of 2 books").assertExists()
        compose.onNodeWithText("2025 · 0 of 10 books").assertExists()
        list.performScrollToNode(hasText("Archived (2)"))
        compose.onNodeWithText("Archived (2)").performClick()
        compose.onNodeWithText("2025 · 0 of 10 books").assertDoesNotExist()
    }

    @Test
    fun noArchivedButtonWithoutArchivedChallenges() {
        show(ActivityFocus.Year(2026)) { _, challenges, _ -> challenges.setGoal(2026, 12) }
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("New challenge", substring = true))
        compose.onNodeWithText("Archived", substring = true).assertDoesNotExist()
    }

    @Test
    fun anArchivedRowOpensItsChallenge() {
        withPastChallenges()
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("Archived (2)"))
        compose.onNodeWithText("Archived (2)").performClick()
        list.performScrollToNode(hasText("2025 · 0 of 10 books"))
        compose.onNodeWithText("2025 · 0 of 10 books").performClick()
        assertEquals(listOf<ActivityFocus>(ActivityFocus.Year(2025)), opened)
    }

    private fun assertDone(text: String) {
        compose.onNodeWithTag(OWL_DONE_TAG).assertExists()
        compose.onNodeWithText(text).assertExists()
    }

    @Test
    fun aCompletedYearShowsTheOwl() {
        show(ActivityFocus.Year(2026)) { repo, challenges, _ -> repo.read("One", "2026-10-01"); challenges.setGoal(2026, 1) }
        assertDone("Challenge complete!")
    }

    @Test
    fun aCompletedChallengeWithDatesShowsTheOwl() {
        show(ActivityFocus.Dated("a")) { repo, _, dated ->
            repo.read("Oct", "2026-10-20")
            dated.save(DatedChallenge("a", "Autumn", 1, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-30")))
        }
        assertDone("1 Oct – 30 Nov 2026 · Challenge complete!")
    }

    @Test
    fun anArchivedCompletedChallengeShowsTheOwl() {
        show(ActivityFocus.Year(2025)) { repo, challenges, _ -> repo.read("Old", "2025-06-01"); challenges.setGoal(2025, 1) }
        assertDone("Challenge complete!")
    }

    private fun waitForOwl(shown: Boolean) = compose.waitUntil(10_000) {
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        compose.onAllNodesWithTag(OWL_DONE_TAG).fetchSemanticsNodes().isNotEmpty() == shown
    }

    @Test
    fun anUnfinishedChallengeHasNoOwl() {
        show(ActivityFocus.Year(2026)) { repo, challenges, _ -> repo.read("One", "2026-10-01"); challenges.setGoal(2026, 2) }
        compose.onNodeWithTag(OWL_DONE_TAG).assertDoesNotExist()
        // The goal is edited while the page is open.
        runBlocking { goals.setGoal(2026, 1) }
        waitForOwl(shown = true)
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(listOf("files/owl/hop.webp"), clips)
        runBlocking { goals.setGoal(2026, 2) }
        waitForOwl(shown = false)
    }

    @Test
    fun theOwlHopsOnceEvenAfterScrollingAwayAndBack() {
        show(ActivityFocus.Year(2026)) { repo, challenges, _ ->
            repeat(24) { repo.read("Book $it", "2026-10-01") }
            challenges.setGoal(2026, 24)
        }
        compose.mainClock.advanceTimeBy(2_000)
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("New challenge", substring = true))
        compose.onNodeWithTag(OWL_DONE_TAG).assertDoesNotExist()
        list.performScrollToIndex(0)
        compose.onNodeWithTag(OWL_DONE_TAG).assertExists()
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(listOf("files/owl/hop.webp"), clips)
    }

    /** Large text on a narrow phone: the second button goes below the first instead of being squeezed. */
    @Test
    @Config(qualifiers = "w320dp-h640dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Real text widths.
    fun theButtonsWrapWithLargeText() {
        RuntimeEnvironment.setFontScale(1.5f)
        withPastChallenges()
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        list.performScrollToNode(hasText("Archived (2)"))
        val new = compose.onNodeWithText("New challenge", substring = true).getUnclippedBoundsInRoot()
        val archived = compose.onNodeWithText("Archived (2)").getUnclippedBoundsInRoot()
        assertTrue("archived $archived is not below new $new", archived.top >= new.bottom)
    }
}
