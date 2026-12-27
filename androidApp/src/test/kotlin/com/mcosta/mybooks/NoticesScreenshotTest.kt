package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import com.mcosta.mybooks.data.FavouritePublishers
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.notifications.NoticeCenter
import com.mcosta.mybooks.notifications.NoticeInputs
import com.mcosta.mybooks.notifications.NoticeStore
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.ui.notifications.FavouritePublishersScreen
import com.mcosta.mybooks.ui.notifications.NoticesScreen
import com.mcosta.mybooks.ui.notifications.NoticesViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The notifications and Favourite publishers pages in every look, saved as images under build/screenshots/notices. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h1000dp-xhdpi")
class NoticesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }
    private val now = Instant.parse("2026-12-08T12:00:00Z")

    private fun listed(id: String, title: String, author: String, publisher: String) =
        ReleaseBook(id = id, isbn = "978000000000$id", title = title, authors = listOf(author), publisher = publisher)
    private val month = listOf(
        listed("1", "O Ano da Morte de Ricardo Reis", "José Saramago", "Porto Editora"),
        listed("2", "Um", "Ana Beta", "Tinta-da-china"), listed("3", "Dois", "Rui Gama", "Antígona"), listed("4", "Três", "Eva Delta", "Relógio D'Água"),
        listed("5", "Quatro", "Afonso Cruz", "Caminho"),
    )
    private val inputs = NoticeInputs(
        library = listOf(Book(id = 4, isbn = "9789720000001", title = "O Ano da Morte de Ricardo Reis", authors = "José Saramago"),
            Book(id = 5, title = "Dune", authors = "Frank Herbert", lentTo = "Ana", lentOn = Instant.parse("2026-10-20T09:00:00Z").toEpochMilliseconds())),
        suggestions = emptyList(), requests = emptyList(), news = emptyList(), friendsFeed = emptyList(), me = "me", releases = mapOf("2026-11" to month),
        favouriteAuthors = listOf("Afonso Cruz"), favouritePublishers = listOf("Tinta-da-china", "Antígona", "Relógio D'Água"), lentDays = 30,
        clubNews = listOf(
            ClubNews(ClubNews.Kind.INVITED, 4, "Crime on Fridays", "Ana", null, null, null, now - 5.minutes),
            ClubNews(ClubNews.Kind.SUGGESTED, 3, "Tuesday readers", "Rui", null, 6, CoverBook("Solaris", "Stanisław Lem", null), now - 3.hours),
            ClubNews(ClubNews.Kind.STARTED, 3, "Tuesday readers", "Rui", null, 5, CoverBook("Emma", "Jane Austen", null), now - 1.days),
        ),
    )

    @Test
    fun everyLook() {
        val out = File("build/screenshots/notices").apply { mkdirs() }
        val center = NoticeCenter({ inputs }, NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "notices-pictures-${System.nanoTime()}.db"
        val db = createAndroidDatabase(context, dbName)
        val books = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val notices = NoticesViewModel(center, books)
        val favourites = FavouritePublishers(prefs).apply { add("Relógio D'Água"); add("Tinta-da-china") }
        val known = MutableStateFlow(listOf("Antígona", "Editorial Caminho", "Porto Editora", "Texto Editores"))
        var look by mutableStateOf(Look.CLASSIC)
        var publishers by mutableStateOf(false)
        compose.setContent {
            MyBooksTheme(look) {
                if (publishers) FavouritePublishersScreen(favourites, known, onBack = {})
                else NoticesScreen(notices, onOpen = {}, onOpenFavouriteAuthors = {}, onOpenFavouritePublishers = {}, now = { now })
            }
        }
        compose.waitForIdle()
        notices.read(notices.notices.value.first { it.id.startsWith("authors:") })
        for (page in listOf(false, true)) {
            publishers = page
            compose.waitForIdle()
            if (page) compose.onNodeWithTag("favourite-publisher-input").performTextInput("edit")
            for (each in Look.entries) {
                look = each
                compose.waitForIdle()
                val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
                File(out, "${each.name.lowercase()}-${if (page) "publishers" else "notices"}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        db.close()
        context.deleteDatabase(dbName)
    }
}
