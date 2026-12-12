package com.mcosta.mybooks

import android.content.Context
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.compose.runtime.CompositionLocalProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.LocalPlatformServices
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.social.SocialException
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import com.mcosta.mybooks.ui.activity.REVIEW_PICTURE_TAG
import com.mcosta.mybooks.ui.activity.YearReviewScreen
import com.mcosta.mybooks.ui.activity.YearReviewViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class YearReviewPublishUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "year-publish-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val repo = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })
    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }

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
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun library() = runBlocking {
        val read = Instant.parse("2026-05-01T12:00:00Z").toEpochMilliseconds()
        repo.save(Book(title = "Stoner", authors = "John Williams", status = ReadingStatus.READ, dateRead = read, rating = 5, coverUrl = "content://photos/1"))
        repo.save(Book(title = "Os Maias", authors = "Eça de Queirós", status = ReadingStatus.READ, dateRead = read, rating = 4, coverUrl = "https://covers.example/maias.jpg"))
    }

    private fun show(
        publisher: (suspend (ReviewCardData) -> Unit)?,
        photoCopy: (suspend (Long) -> String?)? = null,
    ): YearReviewViewModel {
        val vm = YearReviewViewModel(
            repo, ChallengeRepository(db.challengeDao()), 2026, TimeZone.UTC, publisher = publisher, prefs = prefs, photoCopy = photoCopy,
        )
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) { MyBooksTheme { YearReviewScreen(vm, onOpenBook = {}) } }
        }
        settle { vm.review.value != null }
        if (publisher != null) settle { compose.onAllNodes(hasText("Publish to community")).fetchSemanticsNodes().isNotEmpty() } else compose.waitForIdle()
        return vm
    }

    /** Waits for [ready]; on a timeout, says what the screen showed. */
    private fun settle(ready: () -> Boolean) = try {
        compose.waitUntil(10_000, ready)
    } catch (e: Throwable) {
        throw AssertionError(compose.onRoot().printToString(), e)
    }

    @Test
    fun publishingSendsTheFriendsSnapshotAndThenOffersAnUpdate() {
        library()
        val sent = mutableListOf<ReviewCardData>()
        show(publisher = { sent += it })
        compose.onNodeWithText("Publish to community").performClick()
        settle { sent.isNotEmpty() }
        settle { compose.onAllNodes(hasText("Published · Update")).fetchSemanticsNodes().isNotEmpty() }
        val card = sent.single()
        assertEquals(2, card.books)
        // A friend gets no private photo and no way into this library.
        assertEquals(listOf(null, "https://covers.example/maias.jpg"), card.mosaic.map { it.cover }.sortedBy { it ?: "" })
        assertNull(card.mosaic.firstNotNullOfOrNull { it.bookId })
        compose.onNodeWithText("Published · Update").assertExists()
    }

    @Test
    fun aSharedPhotoGoesAsItsPublicCopy() {
        library()
        val sent = mutableListOf<ReviewCardData>()
        show(publisher = { sent += it }, photoCopy = { id -> "shared-covers/me/s$id.jpg" })
        compose.onNodeWithText("Publish to community").performClick()
        settle { sent.isNotEmpty() }
        val covers = sent.single().mosaic.associate { it.title to it.cover }
        assertEquals(true, covers["Stoner"]?.startsWith("shared-covers/me/s"))
        assertEquals("https://covers.example/maias.jpg", covers["Os Maias"])
    }

    @Test
    fun thePictureToShareIsMadeForChats() {
        library()
        show(null)
        // Share draws this hidden copy, so its size is the picture's: 1080 × 1350 px on any phone.
        settle { compose.onAllNodesWithTag(REVIEW_PICTURE_TAG, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        val picture = compose.onNodeWithTag(REVIEW_PICTURE_TAG, useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(1080 to 1350, picture.size.width to picture.size.height)
        // Screen readers read the card once, not its hidden copy too.
        assertEquals(1, compose.onAllNodesWithText("My 2026 in books").fetchSemanticsNodes().size)
    }

    @Test
    fun withSharingOffItSaysWhatToTurnOn() {
        library()
        show(publisher = { throw SocialException(SocialException.Kind.SHARING_OFF, "sharing_off") })
        compose.onNodeWithText("Publish to community").performClick()
        settle { compose.onAllNodes(hasText("Turn on sharing your activity to publish")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Publish to community").assertExists()
    }

    @Test
    fun signedOutThereIsNoPublishing() {
        library()
        show(null)
        compose.onNodeWithText("Publish to community").assertDoesNotExist()
    }
}
