package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.physical.Bookcase
import com.mcosta.mybooks.physical.BookcaseColumn
import com.mcosta.mybooks.physical.BookcaseStore
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import com.mcosta.mybooks.ui.physical.PhysicalLibraryScreen
import com.mcosta.mybooks.ui.physical.PhysicalLibraryViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** The physical library as a network and as rings, in every look, saved as images. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class LibraryViewsShotTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File(System.getenv("SHELF_SHOTS") ?: "build/screenshots").apply { mkdirs() }
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "views-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val values = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = values[key]
        override fun set(key: String, value: String) {
            values[key] = value
        }
    }
    private val store = BookcaseStore(prefs, { values.keys.toList() }, {})
    private val repo = BookRepository(
        db.bookDao(),
        object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        },
        bookcases = store,
        ebooks = db.ebookDao(),
    )

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private val authors = listOf(
        "Fyodor Dostoevsky", "José Saramago", "Eça de Queirós", "Sophia de Mello Breyner Andresen", "Agustina Bessa-Luís",
        "Franz Kafka", "Clarice Lispector", "Jorge Luis Borges", "Virginia Woolf", "Anton Chekhov",
    )
    private val tags = listOf("Russian Classics", "Nobel Prize", "PortugueseClassics", "Poetry", "PortugueseClassics", null, "BrasilClassics", null, null, "Russian Classics")

    private val covers = CoverStore(FileSystem.SYSTEM, File(context.filesDir, "covers").toOkioPath())
    private val pictures = mapOf("cover:1.jpg" to 0xFFE0A020, "cover:2.jpg" to 0xFF2090C0, "cover:3.jpg" to 0xFFC03050)

    /** A wide cover with a light band down its middle, to see that it is neither stretched nor off centre. Robolectric can't decode files. */
    private fun cover(colour: Long): Painter {
        val picture = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        Canvas(picture).apply {
            drawColor(colour.toInt())
            drawRect(120f, 0f, 180f, 300f, Paint().apply { color = Color.WHITE })
        }
        return BitmapPainter(picture.asImageBitmap())
    }

    private fun fill() = runBlocking {
        val shelves = List(4) { c -> BookcaseColumn("c$c", List(4) { "s$c$it" }) }
        store.save(Bookcase("m", "Main Library", "Home Office", shelves))
        repeat(150) { i ->
            val a = i * 7 % 23
            val shelf = shelves[i % 4].shelves[i / 4 % 4]
            repo.save(
                Book(
                    title = "A long enough title ${i + 1}", authors = authors.getOrNull(a) ?: "Writer number $i", status = ReadingStatus.READ,
                    tags = listOfNotNull(tags.getOrNull(a)), shelfId = shelf, shelfPosition = i.toDouble(),
                    coverUrl = pictures.keys.elementAtOrNull(i % 6),
                ),
            )
        }
    }

    private fun until(condition: () -> Boolean) {
        compose.waitUntil(20_000) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            condition()
        }
        compose.waitForIdle()
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "library-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun press(text: String) {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun top() = compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)

    @Test
    fun everyLook() {
        fill()
        val vm = PhysicalLibraryViewModel(repo, store)
        for ((url, colour) in pictures) vm.spot.network.covers[url] = cover(colour)
        var look by mutableStateOf(Look.LIBRAVIO)
        compose.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true, LocalCoverStore provides covers) {
                MyBooksTheme(look) { PhysicalLibraryScreen(vm, onOpenBookcase = {}, onAdd = {}, onOpenUnplaced = {}, onOpenBook = {}) }
            }
        }
        until { vm.state.value.books.size == 150 }
        shoot("cases")
        press("Network")
        until { vm.spot.network.drawn?.net?.isSettled == true }
        for (l in Look.entries) {
            look = l
            shoot("network-${l.name.lowercase()}")
        }
        look = Look.LIBRAVIO
        press("Franz Kafka")
        top()
        shoot("network-chosen")
        repeat(3) { compose.onNodeWithContentDescription("Zoom in").performClick() }
        shoot("network-close")
        press("Sunburst")
        for (l in Look.entries) {
            look = l
            shoot("sunburst-${l.name.lowercase()}")
        }
        look = Look.LIBRAVIO
        press("Column B")
        top()
        shoot("sunburst-column")
        press("Shelf B1")
        top()
        shoot("sunburst-shelf")
        press("By tag")
        shoot("sunburst-tag")
        press("PortugueseClassics")
        top()
        shoot("sunburst-tag-open")
    }
}
