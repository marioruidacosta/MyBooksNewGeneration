package com.mcosta.mybooks

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.ProfileService
import com.mcosta.mybooks.social.SafetyService
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.FeedPage
import com.mcosta.mybooks.social.model.FriendReading
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.social.ActivityScreen
import com.mcosta.mybooks.ui.social.ActivityViewModel
import com.mcosta.mybooks.ui.social.clubs.ClubScreen
import com.mcosta.mybooks.ui.social.clubs.ClubSheet
import com.mcosta.mybooks.ui.social.clubs.ClubsScreen
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import okio.FileSystem
import okio.Path.Companion.toOkioPath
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
import java.io.File
import java.time.Duration
import kotlin.time.Clock
import kotlin.time.Instant

/** The book clubs on Community and one club's page, in every look, under build/screenshots/clubs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h2150dp-xhdpi")
class ClubsShotTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/screenshots/clubs").apply { mkdirs() }
    private var look by mutableStateOf(Look.entries.first())
    private val eva = Person("eva", "eva", "Eva Maria dos Santos Albuquerque", null)

    private val joao = Person("joao", "joao", "João", null)
    private val zoe = Person("zoe", "zoe", "Zoe", null)
    private val people = listOf(me, ana, rui, joao, eva)

    private val mine = MyClubs(
        listOf(
            ClubSummary(1, "Tuesday readers", 5, listOf(CoverBook("Stoner", "John Williams", null), CoverBook("Emma", "Jane Austen", null)), people),
            ClubSummary(
                2, "Science fiction from the seventies and later", 12,
                listOf(CoverBook("The Dispossessed: An Ambiguous Utopia", "Ursula K. Le Guin", null), CoverBook("Solaris", "", null), CoverBook("Ubik", "", null)), people,
            ),
            ClubSummary(3, "New club", 1, emptyList(), listOf(me)),
        ),
        listOf(ClubInvitation(4, "Crime on Fridays", 3, "Ana", ana)),
    )

    private val stoner = reading(
        "Stoner", 5, today().plus(36, DateTimeUnit.DAY), copy = "uuid1", authors = "John Williams",
        progress = mapOf(
            "me" to ClubProgress(ProgressKind.READING, 47), "ana" to ClubProgress(ProgressKind.READING, 71),
            "rui" to ClubProgress(ProgressKind.READING, 18), "joao" to ClubProgress(ProgressKind.FINISHED, 100),
        ),
    )
    private val emma = reading("Emma", 6, copy = null, authors = "Jane Austen", progress = mapOf("me" to ClubProgress(ProgressKind.NOT_STARTED), "ana" to ClubProgress(ProgressKind.READING, 12)))

    private val club = aClub(stoner, emma, members = people.map { ClubMember(it, true, it == me) } + ClubMember(zoe, false, false)).copy(
        name = "Tuesday readers",
        suggestions = listOf(
            ClubSuggestion(
                7,
                aBook("Solaris", "Stanisław Lem", pages = 214).copy(
                    blurb = "Kris Kelvin arrives at a station above the planet Solaris, whose ocean is alive. It answers the crew with visitors made from their own memories.",
                ),
                ana, likes = 3, dislikes = 1,
            ),
            ClubSuggestion(8, aBook("Walden", "Henry David Thoreau"), me, likes = 1),
        ),
        earlier = listOf("Persuasion", "The Remains of the Day", "Ubik").mapIndexed { i, title ->
            EarlierBook(20L + i, aBook(title, "Jane Austen"), Instant.parse("2026-${listOf("11", "10", "09")[i]}-15T12:00:00Z"))
        },
    )

    private val library = TestClubLibrary(
        listOf(
            Book(id = 1, title = "Stoner: A Novel", authors = "John Williams", status = ReadingStatus.READING, publisher = "Vintage", publishedYear = 2012),
            Book(id = 2, title = "Stoner", authors = "John Williams", status = ReadingStatus.READ, publishedYear = 2003),
            Book(id = 3, title = "Emma", authors = "Jane Austen"),
        ),
    )

    private fun shoot(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
        compose.waitForIdle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun everyLook(name: String, content: @Composable () -> Unit) {
        compose.setContent { MyBooksTheme(look) { Surface { content() } } }
        for (l in Look.entries) {
            look = l
            shoot("${l.name.lowercase()}-$name")
        }
    }

    @Test
    fun theClubs() {
        val vm = clubsViewModel(TestClubs(mine = mine))
        everyLook("clubs") { ClubsScreen(vm, onBack = {}, onOpen = {}) }
    }

    /** Community, with the two buttons, "Friends are reading" and the feed. */
    @Test
    fun theCommunity() {
        val now = Clock.System.now()
        val entries = listOf("Emma", "Solaris").mapIndexed { i, title ->
            FeedEntry(i + 1L, if (i == 0) ana else rui, ActivityKind.FINISHED, 4, null, now, aBook(title), null, likeCount = i, likedByMe = false)
        }
        val db = createAndroidDatabase(ApplicationProvider.getApplicationContext<Application>(), "clubs-shot-${System.nanoTime()}.db")
        val social = SocialServices(
            TestSocial(SessionState.SignedIn("me", "me@example.com")).auth,
            fake<ProfileService> { Profile("me", "maria", "Maria", null, Visibility.FRIENDS, true) },
            fake<FriendsService> { listOf(ana) },
            fake<SafetyService>(),
            fake<ActivityService> { name ->
                if (name == "feed") FeedPage(entries, null) else listOf(FriendReading(ana, aBook("Stoner"), 71, now), FriendReading(rui, aBook("Ubik"), 18, now))
            },
        )
        val vm = ActivityViewModel(social, BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        }))
        val clubs = clubsViewModel(TestClubs(mine = mine))
        everyLook("community") {
            ActivityScreen(vm, onJoin = {}, onFindPeople = {}, onOpenPerson = {}, onOpenFriends = {}, clubs = clubs)
        }
        db.close()
    }

    /** A cover kept on this phone is in the list of my books, though members never get it. Robolectric can't decode files. */
    @OptIn(DelicateCoilApi::class)
    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun myBooksHaveTheCoversOfMyLibrary() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val asked = mutableSetOf<String>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).components {
                add(Interceptor { chain ->
                    asked += chain.request.data.toString()
                    SuccessResult(ColorImage(Color.RED, 100, 150), chain.request)
                })
            }.build(),
        )
        try {
            val covers = CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")
            val books = listOf(
                Book(id = 1, title = "Middlemarch", authors = "George Eliot", publisher = "Vintage", coverUrl = "cover:m.jpg"),
                Book(id = 2, title = "Solaris", authors = "Stanisław Lem", publisher = "Antígona", coverUrl = "https://covers.openlibrary.org/s.jpg"),
            ) + List(40) { Book(id = 3L + it, title = "Volume ${it + 1}", authors = "Someone Else") }
            val vm = clubViewModel(TestClubs(club), TestClubLibrary(books))
            compose.setContent {
                CompositionLocalProvider(LocalCoverStore provides covers) { MyBooksTheme(look) { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) } }
            }
            compose.waitForIdle()
            vm.open(ClubSheet.ChooseBook)
            compose.waitForIdle()
            compose.onNodeWithText("Publisher").performClick()
            for (l in Look.entries) {
                look = l
                shoot("${l.name.lowercase()}-sheet-pick", compose.onNode(isDialog()))
            }
            assertEquals(setOf("file://${covers.dir / "m.jpg"}", "https://covers.openlibrary.org/s.jpg"), asked)
            val row = compose.onNodeWithText("Middlemarch").captureToImage().asAndroidBitmap()
            assertEquals(Color.RED, row.getPixel(40, row.height / 2))
            // And while starting it.
            compose.onNodeWithText("Middlemarch").performClick()
            compose.waitForIdle()
            val sheet = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
            assertTrue((0 until sheet.width).any { x -> (0 until sheet.height).any { y -> sheet.getPixel(x, y) == Color.RED } })
        } finally {
            SingletonImageLoader.reset()
        }
    }

    @Test
    fun theClub() {
        val vm = clubViewModel(TestClubs(club), library)
        everyLook("club") { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) }
    }

    /** As a member, who votes; the books are in no library but one. */
    private val asMember = club.copy(organiser = false, suggestions = club.suggestions.map { if (it.id == 7L) it.withVote(true) else it })

    @Test
    fun theClubToAMember() {
        val vm = clubViewModel(TestClubs(asMember), library)
        everyLook("member") { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) }
    }

    private fun details(who: String, of: Club, books: Map<String, Long>) {
        val vm = clubViewModel(TestClubs(of), library)
        compose.setContent { MyBooksTheme(look) { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) } }
        for (l in Look.entries) {
            look = l
            for ((name, id) in books) {
                compose.waitForIdle()
                vm.open(ClubSheet.Details(id))
                compose.waitForIdle()
                shoot("${l.name.lowercase()}-details-$who$name", compose.onNode(isDialog()))
                vm.closeSheet()
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun theDetailsToAMember() = details("member", asMember, mapOf("" to 7L, "-reading" to 5L))

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun theDetailsToTheOrganiser() = details("organiser", club, mapOf("" to 7L))

    @Test
    @Config(qualifiers = "w360dp-h1600dp-xhdpi")
    fun theDetailsInLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        val vm = clubViewModel(TestClubs(asMember), library)
        compose.setContent { MyBooksTheme(Look.entries.first()) { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) } }
        compose.waitForIdle()
        vm.open(ClubSheet.Details(7))
        shoot("large-text-details", compose.onNode(isDialog()))
    }

    @Test
    fun theClubReadingOneBook() {
        val vm = clubViewModel(TestClubs(club.copy(readings = listOf(stoner), suggestions = emptyList(), earlier = emptyList())), library)
        everyLook("one") { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) }
    }

    @Test
    fun theClubWithoutABook() {
        val vm = clubViewModel(TestClubs(aClub()))
        everyLook("empty") { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) }
    }

    @Test
    @Config(qualifiers = "w360dp-h3400dp-xhdpi")
    fun theClubInLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        val vm = clubViewModel(TestClubs(club.copy(readings = listOf(stoner.copy(copy = null, excluded = true)))))
        compose.setContent { MyBooksTheme(Look.entries.first()) { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) } }
        shoot("large-text-club")
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun theSheets() {
        val vm = clubViewModel(TestClubs(club), library, ana, rui, Person("eva2", "eva2", "Eva", null))
        compose.setContent { MyBooksTheme(look) { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) } }
        val book = aBook("Solaris", "Stanisław Lem", pages = 204)
        val sheets = mapOf(
            "start" to ClubSheet.Start(book, ClubPick.Suggested(7)), "ask" to ClubSheet.SuggestPrivate(book, 1),
            "start-ask" to ClubSheet.Start(book, ClubPick.Other(book), 1, asksCover = true), "edit" to ClubSheet.EditReading(stoner), "finish" to ClubSheet.Finish(stoner),
            "suggest" to ClubSheet.Suggest, "copy" to ClubSheet.ChooseCopy(emma), "invite" to ClubSheet.Invite, "rename" to ClubSheet.Rename, "close" to ClubSheet.Close,
        )
        for (l in Look.entries) {
            look = l
            for ((name, sheet) in sheets) {
                if (l != Look.LIBRAVIO && l != Look.READING_ROOM && "start" !in name && name != "ask" && name != "edit") continue
                compose.waitForIdle()
                vm.open(sheet)
                compose.waitForIdle()
                shoot("${l.name.lowercase()}-sheet-$name", compose.onNode(isDialog()))
                vm.closeSheet()
            }
        }
    }
}
