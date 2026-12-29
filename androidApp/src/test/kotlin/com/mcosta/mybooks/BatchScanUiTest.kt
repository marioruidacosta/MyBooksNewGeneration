package com.mcosta.mybooks

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import com.mcosta.mybooks.data.Look
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.platform.CameraHandle
import com.mcosta.mybooks.platform.CameraRead
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.CoverPhotoPicker
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.LiveScanner
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanFrame
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.scan.BatchScanScreen
import com.mcosta.mybooks.ui.scan.BatchScanViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import java.time.Duration
import kotlinx.coroutines.flow.first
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

/** A new book found by a scan: its details open from its row, and the reader decides there or on the row. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BatchScanUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val dune = "9780441013593"
    private val emma = "9780141439587"
    private val unknown = "9789720000002"
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "batch-scan-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val repo = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = if (isbn == unknown) LookupResult.NotFound else LookupResult.Found(
            if (isbn == dune) Book(title = "Dune", authors = "Frank Herbert", publisher = "Ace", publishedYear = 2005, pageCount = 592, description = "A desert planet.")
            else Book(title = "Emma", authors = "Jane Austen"),
        )
    })

    /** What the camera reads, sent by the test. */
    private var read: (CameraRead) -> Unit = {}
    private val services = PlatformServices(
        scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Cancelled },
        camera = object : CoverCamera { override suspend fun takePhoto(): ByteArray? = null },
        shrinker = object : PhotoShrinker { override fun shrink(photo: ByteArray, maxSide: Int) = photo },
        documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        },
        photoPicker = object : CoverPhotoPicker { override suspend fun pickPhoto(): ByteArray? = null },
        liveScanner = object : LiveScanner {
            @Composable
            override fun Camera(modifier: Modifier, frame: ScanFrame, onRead: (CameraRead) -> Unit, onUnavailable: (String) -> Unit, onReady: (CameraHandle?) -> Unit) {
                read = onRead
            }
        },
    )

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun show(shelf: String? = null, services: PlatformServices = this.services, look: () -> Look = { Look.LIBRAVIO }) {
        val vm = BatchScanViewModel(repo, shelf)
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) { MyBooksTheme(look = look()) { BatchScanScreen(vm, onAddManually = {}, onOpenBook = {}) } }
        }
        compose.waitForIdle()
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun inSheet(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))
    private fun sheetIsOpen() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
    private fun waitForSheetGone() = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        !sheetIsOpen()
    }

    private fun library() = runBlocking { repo.observeBooks(null, "").first() }

    @Test
    fun aPrintedIsbnShowsTheBookAndItsDetailsAddIt() {
        show()
        // Two readings that agree: the book is looked up at once, and still nothing is added.
        repeat(2) { compose.runOnUiThread { read(CameraRead.Text("ISBN 978-0-441-01359-3")) } }
        waitFor("Dune")
        compose.onNodeWithText("Not in your library").assertIsDisplayed()
        compose.onNodeWithText("Dune").performClick()
        waitFor("A desert planet.")
        for (text in listOf("Publisher", "Ace", "Published", "2005", "Pages", "592", "ISBN", dune)) inSheet(text).assertExists()
        assertTrue(library().isEmpty())
        inSheet("To buy").performClick()
        waitForSheetGone()
        waitFor("Added to To buy")
        assertEquals(ReadingStatus.WISHLIST, library().single().status)
    }

    @Test
    fun closingTheDetailsDecidesNothingAndNothingIsReadBehindThem() {
        show()
        compose.runOnUiThread { read(CameraRead.Barcode(dune)) }
        waitFor("Dune")
        compose.onNodeWithText("Dune").performClick()
        waitFor("A desert planet.")
        compose.runOnUiThread { read(CameraRead.Barcode(emma)) }
        inSheet("Close").performClick()
        waitForSheetGone()
        compose.onNodeWithText("Not in your library").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("Emma").fetchSemanticsNodes().size)
        assertTrue(library().isEmpty())
        compose.onNodeWithText("Dune").performClick()
        waitFor("A desert planet.")
        inSheet("Skip").performClick()
        waitForSheetGone()
        compose.onNodeWithText("Not added").assertIsDisplayed()
    }

    /** On a narrow phone too, in every look: the row's choices share one line, from the cover's edge. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun theChoicesOfARowStandOnOneLineUnderTheCover() {
        val look = mutableStateOf(Look.CLASSIC)
        show(look = { look.value })
        compose.runOnUiThread { read(CameraRead.Barcode(dune)) }
        waitFor("Dune")
        for (each in Look.entries) {
            look.value = each
            compose.waitForIdle()
            // The first "To read" is the pile's choice, above.
            val first = compose.onAllNodesWithText("To read").onLast().getBoundsInRoot()
            assertEquals("$each", 16f, first.left.value, 1f)
            assertEquals("$each", first.top.value, compose.onNodeWithText("Skip").getBoundsInRoot().top.value, 1f)
        }
    }

    @Test
    fun aPileOfReadBooksIsAddedWithOneChoice() {
        runBlocking { repo.save(Book(title = "Emma", authors = "Jane Austen", isbn = emma, status = ReadingStatus.TO_READ)) }
        show()
        compose.onNodeWithText("Add everything I scan as").assertIsDisplayed()
        // It opens on Ask me, today's way.
        compose.onNodeWithText("Ask me").assertIsSelected()
        for (text in listOf("To read", "To buy")) compose.onNodeWithText(text).assertIsDisplayed()
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("New books go straight to Read, without a finish date").assertIsDisplayed()
        for (isbn in listOf(dune, emma, unknown)) compose.runOnUiThread { read(CameraRead.Barcode(isbn)) }
        waitFor("1 added as Read, without a finish date")
        compose.onNodeWithText("Added to Read").assertExists()
        compose.onNodeWithText("Already in To read, left as it is").assertExists()
        compose.onNodeWithText("Not found").assertExists()
        compose.onNodeWithText("Add by hand").assertExists()
        val added = library().single { it.isbn == dune }
        assertEquals(ReadingStatus.READ to null, added.status to added.dateRead)
        compose.onNodeWithText("Undo").performClick()
        waitFor("New books go straight to Read, without a finish date")
        assertEquals(listOf("Emma"), library().map { it.title })
    }

    @Test
    fun ontoAShelfAPileIsNeverToBuyAndACoverIsAlwaysAsked() {
        show(shelf = "s1")
        compose.onNodeWithText("Ask me").assertIsSelected()
        assertEquals(0, compose.onAllNodesWithText("To buy").fetchSemanticsNodes().size)
        // A cover's title is checked by the reader anyway, who chooses there.
        compose.onNodeWithText("Cover").performClick()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("Add everything I scan as").fetchSemanticsNodes().size)
    }

    /** The scanner's own error text is for a developer: the page says what to do instead. */
    @Test
    fun aScannerThatCannotOpenSaysWhatToDo() {
        show(
            services = PlatformServices(
                scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Failed("MlKitException: 13") },
                camera = services.camera, shrinker = services.shrinker, documents = services.documents,
            ),
        )
        waitFor("Couldn't open the scanner. Try again, or type the ISBN.")
    }
}
