package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.ViewModel
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookReadings
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.sync.SyncRecorder
import com.mcosta.mybooks.sync.SyncingBookDao
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.ui.detail.BookDetailScreen
import com.mcosta.mybooks.ui.detail.BookDetailViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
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
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration

/** Every reading of a book on its page; its pictures in every look go under build/screenshots/readings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h1250dp-xhdpi")
class ReadingsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/screenshots/readings").apply { mkdirs() }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "readings-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private var clock = day("2026-12-29")
    private var look by mutableStateOf(Look.LIBRAVIO)
    private val stored = mutableMapOf<String, String>()
    private val repo = BookRepository(
        SyncingBookDao(db.bookDao(), SyncRecorder(db.syncQueueDao(), { clock }, { false }, { it() })),
        object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        },
        clock = { clock },
        readings = BookReadings(
            object : Preferences {
                override fun get(key: String) = stored[key]
                override fun set(key: String, value: String) { stored[key] = value }
            },
            { stored.keys }, {},
        ),
    )
    private var model: ViewModel? = null
    private val services = PlatformServices(
        scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Cancelled },
        camera = object : CoverCamera { override suspend fun takePhoto(): ByteArray? = null },
        shrinker = object : PhotoShrinker { override fun shrink(photo: ByteArray, maxSide: Int) = photo },
        documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        },
    )

    @After
    fun tearDown() {
        compose.endWork(model)
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun day(text: String) = LocalDate.parse(text).atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    /** Read in March 2024, and again in December 2026. */
    private fun twice(title: String = "The Left Hand of Darkness", author: String = "Ursula K. Le Guin"): Long = runBlocking {
        val id = (repo.save(
            Book(title = title, authors = author, status = ReadingStatus.READ, pageCount = 288, currentPage = 288, progressPercent = 100, dateStarted = day("2026-12-05"), dateRead = day("2026-12-27")),
        ) as SaveResult.Saved).id
        repo.addReading(id, Reading(null, day("2024-03-12")))
        id
    }

    private fun again(id: Long) = runBlocking { repo.setStatus(id, ReadingStatus.READING); repo.setProgressPages(id, 52) }
    private fun book(id: Long) = runBlocking { repo.getBook(id)!! }
    private fun earlier(id: Long) = runBlocking { repo.observeReadings(id).first() }

    private fun settle(ready: () -> Boolean = { true }) {
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); ready() }
        compose.waitForIdle()
    }

    private fun show(id: Long) {
        val vm = BookDetailViewModel(repo, id, CoroutineScope(Dispatchers.Default))
        model = vm
        measureDialogs()
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) {
                MyBooksTheme(look) { BookDetailScreen(vm, onBack = {}, onEdit = {}) }
            }
        }
        settle { vm.book.value != null && vm.earlierReadings.value == earlier(id) }
    }

    private fun inSheet(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))
    private fun closed() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aBookReadTwiceSaysWhenAndListsBoth() {
        show(twice())
        for (text in listOf(
            "Read twice", "March 2024, December 2026", "Finished 27 Dec 2026", "Started 5 Dec 2026, 22 days", "Finished 12 Mar 2024", "Start date not known",
        )) compose.onNodeWithText(text).assertExists()
    }

    /** Nothing is asked: the reading before is kept, and the page says which time this is. */
    @Test
    fun readAgainStartsAtOnceAndStopGoesBack() {
        val id = twice()
        val before = book(id)
        show(id)
        compose.onNodeWithText("Read again").performScrollTo().performClick()
        settle { shown("Reading for the 3rd time") }
        assertTrue(closed())
        assertEquals(ReadingStatus.READING, book(id).status)
        compose.onNodeWithText("Now").assertExists()
        compose.onNodeWithText("Finished 27 Dec 2026").assertExists()
        compose.onNodeWithContentDescription("Stop reading it again").performScrollTo().performClick()
        settle { shown("Read twice") }
        assertEquals(before, book(id))
        assertEquals(1, earlier(id).size)
    }

    @Test
    fun aReadingIsDeletedAndPutBack() {
        val id = twice()
        show(id)
        compose.onNodeWithContentDescription("Change: Finished 12 Mar 2024").performScrollTo().performClick()
        inSheet("Change this reading").assertExists()
        inSheet("Delete this reading").performClick()
        settle { closed() && shown("Reading deleted") && !shown("Read twice") }
        assertEquals(emptyList<Reading>(), earlier(id))
        compose.onNodeWithText("Undo").performClick()
        settle { shown("Read twice") }
        assertEquals(listOf(Reading(null, day("2024-03-12"))), earlier(id))
    }

    /** A start date can go; the only reading of a Read book can't. */
    @Test
    fun theStartDateCanBeRemoved() {
        val id = runBlocking {
            (repo.save(Book(title = "Emma", status = ReadingStatus.READ, dateStarted = day("2026-12-05"), dateRead = day("2026-12-27"))) as SaveResult.Saved).id
        }
        show(id)
        compose.onNodeWithText("Read twice").assertDoesNotExist()
        compose.onNodeWithContentDescription("Change: Finished 27 Dec 2026").performScrollTo().performClick()
        inSheet("Delete this reading").assertDoesNotExist()
        inSheet("Remove date").performClick()
        inSheet("Save").performClick()
        settle { closed() && shown("Start date not known") }
        assertEquals(null, book(id).dateStarted)
        assertEquals(day("2026-12-27"), book(id).dateRead)
    }

    /** A reading whose days aren't known is one too. */
    @Test
    fun anEarlierReadingIsAddedWithoutItsDays() {
        val id = runBlocking { (repo.save(Book(title = "Emma", status = ReadingStatus.READING)) as SaveResult.Saved).id }
        show(id)
        compose.onNodeWithText("Add an earlier reading").performScrollTo().performClick()
        inSheet("Without this day it counts as a time read, but toward no year's challenge.").assertExists()
        inSheet("Save").performClick()
        settle { closed() && shown("Reading for the 2nd time") }
        compose.onNodeWithText("Finish date not known").assertExists()
        assertEquals(listOf(Reading()), earlier(id))
    }

    /** Every word of the status buttons and of "Pages, %" on one line, clear of its button's edges, in every look. */
    private fun buttonsFit(width: Int) {
        val id = runBlocking { (repo.save(Book(title = "Emma", status = ReadingStatus.READING, pageCount = 474)) as SaveResult.Saved).id }
        show(id)
        val problems = mutableListOf<String>()
        for (l in Look.entries) {
            look = l
            compose.onNodeWithText("Pages").performScrollTo()
            settle()
            for (word in listOf("Reading", "To read", "Read", "To buy", "Pages", "%", "Update")) {
                val button = compose.onAllNodes(hasText(word) and hasClickAction()).onFirst().fetchSemanticsNode().boundsInRoot
                val found = compose.onAllNodes(hasText(word) and !hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
                    .first { it.boundsInRoot.overlaps(button) }
                val layout = mutableListOf<TextLayoutResult>().also { found.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
                val room = minOf(found.boundsInRoot.left - button.left, button.right - found.boundsInRoot.right) / 2
                if (layout.lineCount > 1 || room < 6) problems += "$l $word: ${layout.lineCount} lines, $room dp"
            }
            shoot("$width-${l.name.lowercase()}")
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun theButtonsFit() = buttonsFit(360)

    @Test
    @Config(qualifiers = "w411dp-h900dp-xhdpi")
    fun theButtonsFitAWiderPhone() = buttonsFit(411)

    @Test
    @Config(qualifiers = "w320dp-h1250dp-xhdpi")
    fun theButtonsFitANarrowPhone() = buttonsFit(320)

    private fun shoot(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        settle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun pictures(dark: Boolean) {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        val id = twice()
        show(id)
        for (again in listOf(false, true)) {
            if (again) {
                again(id)
                settle { shown("Page 52 of 288") }
            }
            for (l in Look.entries) {
                look = l
                val name = l.name.lowercase() + (if (dark) "-dark" else "") + if (again) "-again" else ""
                shoot(name)
                if (again) continue
                compose.onNodeWithContentDescription("Change: Finished 27 Dec 2026").performScrollTo().performClick()
                shoot("$name-sheet", compose.onNode(isDialog()))
                ShadowDialog.getLatestDialog().onBackPressed()
                settle(::closed)
            }
        }
    }

    @Test
    fun picturesInEveryLook() = pictures(dark = false)

    @Test
    fun picturesInEveryLookAtNight() = pictures(dark = true)
}
