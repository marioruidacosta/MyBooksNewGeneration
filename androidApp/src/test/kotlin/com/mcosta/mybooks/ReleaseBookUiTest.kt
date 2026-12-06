package com.mcosta.mybooks

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.releases.ReleasesClient
import com.mcosta.mybooks.data.releases.ReleasesRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.releases.ReleaseBookScreen
import com.mcosta.mybooks.ui.releases.ReleaseBookViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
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

/** A new book you have: the very book, or another edition. Either way, Open follows the statement. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReleaseBookUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "release-book-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val repo = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })
    private val opened = mutableListOf<Long>()

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun show(mine: Book): Long {
        val id = runBlocking { (repo.save(mine) as SaveResult.Saved).id }
        val dir = context.filesDir.toOkioPath() / "releases-$dbName"
        FileSystem.SYSTEM.createDirectories(dir)
        FileSystem.SYSTEM.write(dir / "2026-12.json") {
            writeUtf8("""{"version":1,"month":"2026-12","updated":"2026-12-06T03:00:00Z","books":[{"id":"7","isbn":"9789722116954","title":"Ensaio sobre a Lucidez","authors":["José Saramago"],"translators":[],"publisher":"Porto Editora","place":"Porto","year":2026,"genre":"novel"}]}""")
        }
        FileSystem.SYSTEM.write(dir / "2026-12.at") { writeUtf8("1") }
        val http = HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) })
        val vm = ReleaseBookViewModel(ReleasesRepository(ReleasesClient(http), FileSystem.SYSTEM, dir), repo, "2026-12", "7")
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme { ReleaseBookScreen(vm, onBack = {}, onOpenBook = { opened += it }) }
            }
        }
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            vm.state.value.own != null || vm.state.value.otherEdition != null
        }
        compose.waitForIdle()
        return id
    }

    @Test
    fun theVeryBookOpensAndOffersNothingElse() {
        val id = show(Book(title = "Ensaio sobre a Lucidez", authors = "José Saramago", isbn = "9789722116954", status = ReadingStatus.READ))
        compose.onNodeWithText("Already in your library").performScrollTo().assertExists()
        compose.onNodeWithText("To read").assertDoesNotExist()
        compose.onNodeWithText("Where to buy").assertDoesNotExist()
        compose.onNodeWithText("Open").performScrollTo().performClick()
        assertEquals(listOf(id), opened)
    }

    @Test
    fun anotherEditionSaysSoThenOpenThenTheChoices() {
        val id = show(Book(title = "Ensaio Sobre a Lucidez", authors = "José Saramago", isbn = "9789722123457", status = ReadingStatus.READ))
        val said = compose.onNodeWithText("You have this book in another edition").performScrollTo().getUnclippedBoundsInRoot()
        compose.onNodeWithText("· Read", substring = true).assertDoesNotExist()
        val open = compose.onNodeWithText("Open").getUnclippedBoundsInRoot()
        val toRead = compose.onNodeWithText("To read").getUnclippedBoundsInRoot()
        // Open on the statement's line; To read and To buy below it.
        assertTrue("statement $said, Open $open", open.top < said.bottom && open.bottom > said.top)
        assertTrue("Open $open, To read $toRead", toRead.top >= open.bottom)
        compose.onNodeWithText("Where to buy").assertExists()
        compose.onNodeWithText("Open").performClick()
        assertEquals(listOf(id), opened)
    }
}
