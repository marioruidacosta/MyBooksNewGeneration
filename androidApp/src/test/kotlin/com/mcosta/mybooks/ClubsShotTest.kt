package com.mcosta.mybooks

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.ui.social.clubs.ClubScreen
import com.mcosta.mybooks.ui.social.clubs.ClubSheet
import com.mcosta.mybooks.ui.social.clubs.ClubsSection
import com.mcosta.mybooks.ui.social.clubs.ClubsState
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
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
        suggestions = listOf(ClubSuggestion(7, aBook("Solaris", "Stanisław Lem"), ana), ClubSuggestion(8, aBook("Walden", "Henry David Thoreau"), me)),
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
    fun theSection() = everyLook("section") { Column { ClubsSection(ClubsState(mine), {}, {}, { _, _ -> }) } }

    @Test
    fun theClub() {
        val vm = clubViewModel(TestClubs(club), library)
        everyLook("club") { ClubScreen(vm, onBack = {}, onOpenPerson = {}) }
    }

    @Test
    fun theClubReadingOneBook() {
        val vm = clubViewModel(TestClubs(club.copy(readings = listOf(stoner), suggestions = emptyList(), earlier = emptyList())), library)
        everyLook("one") { ClubScreen(vm, onBack = {}, onOpenPerson = {}) }
    }

    @Test
    fun theClubWithoutABook() {
        val vm = clubViewModel(TestClubs(aClub()))
        everyLook("empty") { ClubScreen(vm, onBack = {}, onOpenPerson = {}) }
    }

    @Test
    @Config(qualifiers = "w360dp-h3400dp-xhdpi")
    fun theClubInLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        val vm = clubViewModel(TestClubs(club.copy(readings = listOf(stoner.copy(copy = null, excluded = true)))))
        compose.setContent { MyBooksTheme(Look.entries.first()) { ClubScreen(vm, onBack = {}, onOpenPerson = {}) } }
        shoot("large-text-club")
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun theSheets() {
        val vm = clubViewModel(TestClubs(club), library, ana, rui, Person("eva2", "eva2", "Eva", null))
        compose.setContent { MyBooksTheme(look) { ClubScreen(vm, onBack = {}, onOpenPerson = {}) } }
        val book = aBook("Solaris", "Stanisław Lem", pages = 204)
        val sheets = mapOf(
            "start" to ClubSheet.Start(book, ClubPick.Suggested(7)), "edit" to ClubSheet.EditReading(stoner), "finish" to ClubSheet.Finish(stoner),
            "suggest" to ClubSheet.Suggest, "copy" to ClubSheet.ChooseCopy(emma), "invite" to ClubSheet.Invite, "rename" to ClubSheet.Rename, "close" to ClubSheet.Close,
        )
        for (l in Look.entries) {
            look = l
            for ((name, sheet) in sheets) {
                if (l != Look.PAPER && l != Look.NIGHT && name != "start" && name != "edit") continue
                compose.waitForIdle()
                vm.open(sheet)
                compose.waitForIdle()
                shoot("${l.name.lowercase()}-sheet-$name", compose.onNode(isDialog()))
                vm.closeSheet()
            }
        }
    }
}
