package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.UP_NEXT_FULL
import com.mcosta.mybooks.data.UpNext
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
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
import com.mcosta.mybooks.ui.home.HomeScreen
import com.mcosta.mybooks.ui.home.HomeViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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

/** Up next and the ideas for it, on Home and on the book page; its pictures in every look go under build/screenshots/upnext. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h1250dp-xhdpi")
class UpNextUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/screenshots/upnext").apply { mkdirs() }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "upnext-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private var clock = 0L
    private var look by mutableStateOf(Look.LIBRAVIO)
    private var opened: Long? = null
    private val repo = BookRepository(
        SyncingBookDao(db.bookDao(), SyncRecorder(db.syncQueueDao(), { clock }, { false }, { it() })),
        object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        },
        clock = { clock },
    )
    private val upNext = UpNext(
        null, db.bookDao().observeToRead().map { all -> all.associate { it.uuid to it.id } }, scope = CoroutineScope(Dispatchers.Unconfined),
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

    private fun save(title: String, author: String, status: ReadingStatus = ReadingStatus.TO_READ, added: String = "2026-12-01", book: Book.() -> Book = { this }): Long = runBlocking {
        clock = day(added)
        (repo.save(Book(title = title, authors = author, status = status).book()) as SaveResult.Saved).id
    }

    /** Six books in To read, three of them worth an idea. */
    private fun library(): Map<String, Long> {
        save("Middlemarch", "George Eliot", ReadingStatus.READING)
        save("Persuasion", "Jane Austen", ReadingStatus.READ) { copy(rating = 5, dateRead = day("2026-03-01")) }
        save("Rocannon's World", "Ursula K. Le Guin", ReadingStatus.READ) { copy(series = "Hainish Cycle", seriesNumber = "1", dateRead = day("2026-05-01")) }
        return mapOf(
            "Emma" to save("Emma", "Jane Austen") { copy(pageCount = 474) },
            "Planet of Exile" to save("Planet of Exile", "Ursula K. Le Guin") { copy(series = "Hainish Cycle", seriesNumber = "2") },
            "Moby-Dick" to save("Moby-Dick", "Herman Melville", added = "2023-03-10"),
            "Walden" to save("Walden", "Henry David Thoreau"),
            "Dracula" to save("Dracula", "Bram Stoker"),
            "Long" to save("The Strange and Wonderful Life of a Lighthouse Keeper, as Told by His Own Hand", "A. N. Author"),
        )
    }

    private fun choose(vararg ids: Long?) = runBlocking { ids.forEach { assertTrue(upNext.add(it!!)) } }
    private fun chosen() = runBlocking { upNext.chosen.first() }
    private fun book(id: Long?) = runBlocking { repo.getBook(id!!)!! }

    private fun settle(ready: () -> Boolean = { true }) {
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); ready() }
        compose.waitForIdle()
    }

    private fun show(ready: () -> Boolean, content: @Composable () -> Unit) {
        measureDialogs()
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) {
                MyBooksTheme(look) { content() }
            }
        }
        settle(ready)
    }

    private fun home() {
        val vm = HomeViewModel(repo, ChallengeRepository(db.challengeDao()), today = { LocalDate(2026, 12, 29) }, upNext = upNext)
        model = vm
        show({ vm.state.value.loaded }) {
            HomeScreen(vm, SnackbarHostState(), onOpenBook = { opened = it }, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {})
        }
    }

    private fun bookPage(id: Long) {
        val vm = BookDetailViewModel(repo, id, CoroutineScope(Dispatchers.Default), upNext = upNext)
        model = vm
        show({ vm.book.value != null }) { BookDetailScreen(vm, onBack = {}, onEdit = {}) }
        settle { shown("Add to Up next") || shown("Remove from Up next") }
    }

    private fun inSheet(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))
    private fun closed() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun anIdeaTakesTheNextFreePlace() {
        val books = library()
        home()
        compose.onNodeWithText("You gave Jane Austen 5 stars").assertExists()
        compose.onNodeWithText("Next in Hainish Cycle").assertExists()
        compose.onNodeWithText("Waiting since March 2023").assertExists()
        assertEquals(5, compose.onAllNodesWithContentDescription("Choose a book for place", substring = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add Emma to Up next").performClick()
        settle { chosen() == listOf(books["Emma"]) && !shown("You gave Jane Austen 5 stars") }
        compose.onNodeWithContentDescription("Choose a book for place 1").assertDoesNotExist()
        compose.onNodeWithText("Edit").assertExists()
        compose.onNodeWithText("Next in Hainish Cycle").performClick()
        assertEquals(books["Planet of Exile"], opened)
    }

    @Test
    fun startingABookFreesItsPlaceAndUndoGivesItBack() {
        val books = library()
        choose(books["Emma"], books["Walden"])
        home()
        compose.onNodeWithContentDescription("Emma").performClick()
        inSheet("Jane Austen, 474 pages").assertExists()
        inSheet("Start reading").performClick()
        settle { shown("Undo") && book(books["Emma"]).status == ReadingStatus.READING }
        compose.onNodeWithText("Status changed to Reading.").assertExists()
        assertTrue(closed())
        assertEquals(listOf(books["Walden"]), chosen())
        compose.onNodeWithText("Undo").performClick()
        settle { chosen() == listOf(books["Emma"], books["Walden"]) }
    }

    @Test
    fun aBookOpensItsPageOrLeavesUpNext() {
        val books = library()
        choose(books["Emma"])
        home()
        compose.onNodeWithContentDescription("Emma").performClick()
        inSheet("Open the book's page").performClick()
        settle(::closed)
        assertEquals(books["Emma"], opened)
        compose.onNodeWithContentDescription("Emma").performClick()
        inSheet("Remove from Up next").performClick()
        settle { closed() && chosen().isEmpty() }
        assertEquals(ReadingStatus.TO_READ, book(books["Emma"]).status)
    }

    @Test
    fun theOrderIsChangedByHand() {
        val books = library()
        choose(books["Emma"], books["Walden"])
        home()
        compose.onNodeWithText("Edit").performClick()
        inSheet("2 of 5 books").assertExists()
        compose.onNodeWithContentDescription("Move Emma up").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Move Walden down").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Move Walden up").performClick()
        settle { chosen() == listOf(books["Walden"], books["Emma"]) }
        compose.onNodeWithContentDescription("Remove Walden").performClick()
        settle { shown("1 of 5 books") }
        inSheet("Choose from To read").performClick()
        settle { shown("Order by") }
        inSheet("Emma").assertDoesNotExist()
        inSheet("Dracula").performClick()
        // Back to the order, with the book last.
        settle { shown("2 of 5 books") }
        assertEquals(listOf(books["Emma"], books["Dracula"]), chosen())
        inSheet("Done").performClick()
        settle(::closed)
    }

    @Test
    fun theBookPagePutsABookInUpNextAndTakesItOut() {
        val books = library()
        bookPage(books["Emma"]!!)
        compose.onNodeWithText("Add to Up next").performClick()
        settle { shown("Remove from Up next") }
        assertEquals(listOf(books["Emma"]), chosen())
        compose.onNodeWithText("Remove from Up next").performClick()
        settle { shown("Add to Up next") }
    }

    @Test
    fun withFiveBooksInUpNextTheBookPageSaysSo() {
        val books = library()
        choose(books["Emma"], books["Planet of Exile"], books["Moby-Dick"], books["Walden"], books["Dracula"])
        bookPage(books["Long"]!!)
        compose.onNodeWithText("Add to Up next").performClick()
        settle { shown(UP_NEXT_FULL) }
        assertEquals(5, chosen().size)
    }

    @Test
    @Config(qualifiers = "w320dp-h700dp-xhdpi")
    fun onANarrowScreenTheButtonsGoUnderTheTitle() {
        val books = library()
        choose(books["Long"], books["Emma"])
        home()
        compose.onNodeWithText("Edit").performClick()
        settle()
        val title = compose.onNode(hasContentDescription(", 1 of 2", substring = true) and hasText("The Strange", substring = true)).getBoundsInRoot()
        val buttons = compose.onNodeWithContentDescription("Remove The Strange", substring = true).getBoundsInRoot()
        assertTrue("$title, $buttons", buttons.top >= title.bottom)
        assertTrue("$title", title.right - title.left > 180.dp)
        shoot("narrow", compose.onNode(isDialog()))
    }

    private fun shoot(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        settle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun back() {
        ShadowDialog.getLatestDialog().onBackPressed()
        settle(::closed)
    }

    private fun pictures(dark: Boolean) {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        val books = library()
        choose(books["Dracula"], books["Long"])
        home()
        for (l in Look.entries) {
            look = l
            val name = l.name.lowercase() + if (dark) "-dark" else ""
            shoot("$name-home")
            compose.onNodeWithContentDescription("Dracula").performClick()
            shoot("$name-book", compose.onNode(isDialog()))
            back()
            compose.onNodeWithText("Edit").performClick()
            shoot("$name-edit", compose.onNode(isDialog()))
            back()
            compose.onNodeWithContentDescription("Choose a book for place 3").performClick()
            settle { shown("Order by") }
            shoot("$name-choose", compose.onNode(isDialog()))
            back()
        }
    }

    @Test
    fun picturesInEveryLook() = pictures(dark = false)

    @Test
    fun picturesInEveryLookAtNight() = pictures(dark = true)

    @Test
    fun picturesOfTheBookPage() {
        bookPage(library()["Emma"]!!)
        for (l in Look.entries) {
            look = l
            shoot(l.name.lowercase() + "-page")
        }
    }
}
