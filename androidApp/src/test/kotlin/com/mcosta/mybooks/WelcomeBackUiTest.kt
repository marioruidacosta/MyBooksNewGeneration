package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.sync.SyncRecorder
import com.mcosta.mybooks.sync.SyncStatus
import com.mcosta.mybooks.sync.SyncingBookDao
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.home.HomeScreen
import com.mcosta.mybooks.ui.home.HomeViewModel
import com.mcosta.mybooks.ui.home.WelcomeBack
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** "Still reading …?" on Home after a break; its pictures in every look go under build/screenshots/welcome. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h780dp-xhdpi")
class WelcomeBackUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/screenshots/welcome").apply { mkdirs() }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "welcome-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val day = 24L * 60 * 60 * 1000
    private var clock = System.currentTimeMillis() - 20 * day
    private val away = MutableStateFlow(true)
    private var look by mutableStateOf(Look.entries.first())

    private val repo = BookRepository(
        SyncingBookDao(db.bookDao(), SyncRecorder(db.syncQueueDao(), { clock }, { true }, { it() })),
        object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        },
        clock = { clock },
    )

    private var home: HomeViewModel? = null

    @After
    fun tearDown() {
        compose.endWork(home)
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun settle(ready: () -> Boolean = { true }) {
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); ready() }
        compose.waitForIdle()
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun inSheet(text: String) = compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun open(title: String = "Middlemarch"): Long {
        val id = runBlocking {
            val id = (repo.save(Book(title = title, authors = "George Eliot", status = ReadingStatus.READING, pageCount = 880)) as SaveResult.Saved).id
            repo.setProgressPages(id, 212)
            id
        }
        clock += 20 * day
        val vm = HomeViewModel(
            repo, ChallengeRepository(db.challengeDao()), welcome = WelcomeBack(away, MutableStateFlow(SyncStatus.Synced(clock)), { clock }) { away.value = false },
        )
        home = vm
        measureDialogs()
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme(look) { HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {}) }
            }
        }
        settle { shown("Still reading $title?") }
        return id
    }

    private fun book(id: Long) = runBlocking { repo.getBook(id)!! }

    @Test
    fun theQuestionStandsAboveReadingNow() {
        open()
        val question = compose.onNodeWithText("Still reading Middlemarch?").fetchSemanticsNode().boundsInRoot.top
        assertTrue(question < compose.onNodeWithText("Reading now").fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun stillReadingTakesThePageItIsAtNow() {
        val id = open()
        compose.onNodeWithText("Still reading").performClick()
        compose.onNodeWithContentDescription("Page now").assertIsFocused()
        compose.onNodeWithContentDescription("Page now").performTextReplacement("")
        inSheet("Save").performClick()
        compose.onNodeWithText("Enter a page number").assertExists()
        compose.onNodeWithContentDescription("Page now").performTextReplacement("430")
        compose.onNodeWithText("Enter a page number").assertDoesNotExist()
        inSheet("Save").performClick()
        settle { !shown("Still reading Middlemarch?") && book(id).currentPage == 430 }
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun noChangeOnlyClosesIt() {
        val id = open()
        compose.onNodeWithText("Still reading").performClick()
        inSheet("No change").performClick()
        settle { !shown("Still reading Middlemarch?") }
        assertEquals(212, book(id).currentPage)
    }

    @Test
    fun finishedOnAnotherDayNeedsTheDay() {
        val id = open()
        compose.onNodeWithText("Finished").performClick()
        inSheet("Another day").performClick()
        inSheet("Finished").performClick()
        compose.onNodeWithText("Choose the day, or \"Don't know\".").assertExists()
        assertEquals(ReadingStatus.READING, book(id).status)
        inSheet("Don't know").performClick()
        inSheet("Finished").performClick()
        settle { book(id).status == ReadingStatus.READ && !shown("Still reading Middlemarch?") }
        assertNull(book(id).dateRead)
    }

    @Test
    fun stoppedCanBeUndone() {
        val id = open()
        compose.onNodeWithText("Stopped").performClick()
        settle { shown("Undo") && book(id).status == ReadingStatus.DID_NOT_FINISH }
        compose.onNodeWithText("Status changed to Did not finish.").assertExists()
        compose.onNodeWithText("Undo").performClick()
        settle { book(id).status == ReadingStatus.READING }
        assertEquals(212, book(id).currentPage)
    }

    private fun shoot(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        settle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun picturesInEveryLook() {
        open()
        for (l in Look.entries) {
            look = l
            val name = "a-${l.name.lowercase()}"
            shoot("$name-1")
            compose.onNodeWithText("Still reading").performClick()
            shoot("$name-2", compose.onNode(isDialog()))
            compose.onNode(hasText("Page 212 of 880")).assertExists()
            back()
            compose.onNodeWithText("Finished").performClick()
            inSheet("Another day").performClick()
            shoot("$name-3", compose.onNode(isDialog()))
            inSheet("Cancel").performClick()
            settle()
        }
    }

    /** Closes the sheet as the Back button does: the question stays. */
    private fun back() {
        org.robolectric.shadows.ShadowDialog.getLatestDialog().onBackPressed()
        settle { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aLongTitleInLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        open("The Strange and Wonderful Life of a Lighthouse Keeper, as Told by His Own Hand")
        shoot("large-text")
        val finished = compose.onNodeWithText("Finished").fetchSemanticsNode().boundsInRoot
        val stopped = compose.onNodeWithText("Stopped").fetchSemanticsNode().boundsInRoot
        assertTrue("under each other: $finished, $stopped", stopped.top >= finished.bottom)
    }
}
