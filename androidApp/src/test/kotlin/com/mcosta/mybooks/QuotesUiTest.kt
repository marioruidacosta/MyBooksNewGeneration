package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.QuoteRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.ImageSharer
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.components.OWL_MASCOT_TAG
import com.mcosta.mybooks.ui.quotes.QuotesScreen
import com.mcosta.mybooks.ui.quotes.QuotesViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Every quote on one page, searched, opened, and shared as a picture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuotesUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "quotes-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val books = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })
    private var now = 0L
    private val quotes = QuoteRepository(db.quoteDao(), clock = { now })
    private var shared: ImageBitmap? = null
    private var opened: Long? = null

    private var shareFails = false

    private fun services(withSharer: Boolean) = PlatformServices(
        scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Cancelled },
        camera = object : CoverCamera { override suspend fun takePhoto(): ByteArray? = null },
        shrinker = object : PhotoShrinker { override fun shrink(photo: ByteArray, maxSide: Int) = photo },
        documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        },
        imageSharer = if (!withSharer) null else object : ImageSharer {
            override suspend fun share(image: ImageBitmap, name: String) { if (shareFails) throw IllegalStateException("EACCES") else shared = image }
        },
    )

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun idleUntil(ready: () -> Boolean) =
        // Generous: the picture is laid out off the main thread, which the whole suite running at once slows down.
        compose.waitUntil(30_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); ready() }

    private fun library(): Long = runBlocking {
        val eca = (books.save(Book(title = "A Relíquia", authors = "Eça de Queirós")) as SaveResult.Saved).id
        val dickens = (books.save(Book(title = "A Tale of Two Cities", authors = "Charles Dickens")) as SaveResult.Saved).id
        now = 100
        quotes.add(eca, "Sobre a nudez forte da verdade, o manto diáfano da fantasia.", 3)
        now = 200
        quotes.add(dickens, "It is a far, far better thing that I do, than I have ever done.", 390)
        eca
    }

    private fun show(withSharer: Boolean = true) {
        val vm = QuotesViewModel(quotes, books)
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services(withSharer),
            ) { MyBooksTheme { QuotesScreen(vm, onOpenBook = { opened = it }) } }
        }
        idleUntil { vm.state.value != null }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun listsQuotesNewestFirstAndSearches() {
        library()
        show()
        idleUntil { shows("Quotes · 2") }
        compose.onNode(hasSetTextAction()).performTextInput("diafano")
        idleUntil { !shows("It is a far, far better thing that I do, than I have ever done.") }
        assert(shows("Sobre a nudez forte da verdade, o manto diáfano da fantasia."))
        assert(shows("1 of 2"))
    }

    @Test
    fun titleOpensTheBook() {
        val eca = library()
        show()
        compose.onNodeWithText("A Relíquia").performClick()
        idleUntil { opened != null }
        assertEquals(eca, opened)
    }

    @Test
    fun shareSendsA1080WidePicture() {
        library()
        show()
        compose.onAllNodesWithText("Share").onFirst().performClick()
        idleUntil { shows("Share quote") }
        idleUntil { compose.onAllNodesWithText("Send").fetchSemanticsNodes().any { n -> n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled).not() } }
        compose.onNodeWithText("Send").performClick()
        idleUntil { shared != null }
        assertEquals(1080, shared!!.width)
        assertEquals(1350, shared!!.height)
        // Kept for a look: build/quote-picture.png.
        File("build").mkdirs()
        File("build/quote-picture.png").outputStream().use { shared!!.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun aCoverThatCantBeLoadedStillGivesThePicture() {
        runBlocking {
            val id = (books.save(Book(title = "Stoner", authors = "John Williams", coverUrl = "${CoverStore.PREFIX}missing.jpg")) as SaveResult.Saved).id
            quotes.add(id, "He had come to the university a stranger.", null)
        }
        show()
        compose.onNodeWithText("Share").performClick()
        idleUntil { compose.onAllNodesWithText("Send").fetchSemanticsNodes().any { n -> n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled).not() } }
        compose.onNodeWithText("Send").performClick()
        idleUntil { shared != null }
        assertEquals(1080, shared!!.width)
    }

    @Test
    fun emptyShowsTheOwl() {
        show()
        idleUntil { shows("No quotes yet. Add one from a book's page, or highlight a passage while reading.") }
        compose.onNodeWithTag(OWL_MASCOT_TAG, useUnmergedTree = true).assertExists()
    }

    @Test
    fun noSharerNoShareButton() {
        library()
        show(withSharer = false)
        idleUntil { shows("Quotes · 2") }
        assertEquals(0, compose.onAllNodesWithText("Share").fetchSemanticsNodes().size)
    }

    /** The sheet closes, so the message under it is seen; the cause stays out of it. */
    @Test
    fun aPictureThatCannotBeSentSaysToTryAgain() {
        shareFails = true
        library()
        show()
        compose.onAllNodesWithText("Share").onFirst().performClick()
        idleUntil { shows("Share quote") }
        idleUntil { compose.onAllNodesWithText("Send").fetchSemanticsNodes().any { n -> n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled).not() } }
        compose.onNodeWithText("Send").performClick()
        idleUntil { shows("Couldn't share the picture. Try again.") }
        idleUntil { !shows("Share quote") }
    }
}
