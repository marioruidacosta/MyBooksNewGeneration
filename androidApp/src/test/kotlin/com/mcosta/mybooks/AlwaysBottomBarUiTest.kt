package com.mcosta.mybooks

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.db.toEntity
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.library.LibraryFiles
import com.mcosta.mybooks.library.LibraryId
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.App
import com.mcosta.mybooks.ui.Routes
import com.mcosta.mybooks.ui.TAB_BAR_TAG
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** As in the webapp: the bottom bar is on every screen and no screen has a back arrow; the book page says where back goes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlwaysBottomBarUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val run = "bar-${System.nanoTime()}"
    private val files = context.filesDir.toOkioPath() / run
    private val account = LibraryId.Account("a")
    private fun dbName(id: LibraryId) = "$run-${id.key}.db"
    private val social = TestSocial(SessionState.SignedIn(account.userId, null))

    private fun container() = AppContainer(
        openDatabase = { id -> createAndroidDatabase(context, dbName(id)) },
        deleteDatabase = { id -> context.deleteDatabase(dbName(id)) },
        libraryFiles = LibraryFiles(FileSystem.SYSTEM, files),
        httpEngine = MockEngine { respondError(HttpStatusCode.NotFound) },
        googleBooksApiKey = "",
        userAgent = "MyBooks test",
        releasesFileSystem = FileSystem.SYSTEM,
        releasesDir = files / "releases",
        socialServices = social.services,
    ).also { runBlocking { it.start() } }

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
        for (id in listOf(LibraryId.Local, account)) context.deleteDatabase(dbName(id))
        FileSystem.SYSTEM.deleteRecursively(files)
    }

    private fun waitFor(condition: () -> Boolean) =
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); condition() }

    private fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aReadingChallengeKeepsTheBarAndHasNoBackArrow() {
        compose.setContent { App(container(), services, openRoute = Routes.READING_ACTIVITY) }
        waitFor { shown("New books") && shown("Your reading activity") && !shown("Add your first books") }
        compose.onNodeWithText("Home").assertIsSelected()
        // As thin as the webapp's: 56 high, no taller Material bar.
        compose.onNodeWithTag(TAB_BAR_TAG).assertHeightIsEqualTo(56.dp)
        assertTrue(compose.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().isEmpty())

        // Its tab goes back to the tab's own screen.
        compose.onNodeWithText("Home").performClick()
        waitFor { shown("Add your first books") }
    }

    /** From an empty library, Import opened Settings at its top, far above the buttons that import. */
    @Test
    fun importOnAnEmptyLibraryShowsTheImportButtons() {
        compose.setContent { App(container(), services) }
        waitFor { shown("Add your first books") }
        compose.onNodeWithText("Import").performScrollTo().performClick()
        waitFor { shown("Backup") }
        compose.waitForIdle()
        compose.onNodeWithText("Backup").assertIsDisplayed()
        compose.onNodeWithText("  Import library").assertIsDisplayed()
    }

    @Test
    fun theBookPageSaysBackToTheLibrary() {
        val id = runBlocking {
            createAndroidDatabase(context, dbName(account)).run {
                bookDao().insert(Book(title = "Os Maias", authors = "Eça de Queirós", status = ReadingStatus.READING).toEntity()).also { close() }
            }
        }
        compose.setContent { App(container(), services, openRoute = Routes.book(id)) }
        waitFor { shown("Back to the library") }
        assertTrue(compose.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Back to the library").performClick()
        waitFor { shown("Reading now") }
    }
}
