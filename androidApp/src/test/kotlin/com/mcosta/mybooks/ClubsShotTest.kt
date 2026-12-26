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
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.ui.social.clubs.ClubScreen
import com.mcosta.mybooks.ui.social.clubs.ClubSheet
import com.mcosta.mybooks.ui.social.clubs.ClubsSection
import com.mcosta.mybooks.ui.social.clubs.ClubsState
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.datetime.LocalDate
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

/** The book clubs on Community and one club's page, in every look, under build/screenshots/clubs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h1700dp-xhdpi")
class ClubsShotTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/screenshots/clubs").apply { mkdirs() }
    private var look by mutableStateOf(Look.entries.first())
    private val eva = Person("eva", "eva", "Eva Maria dos Santos Albuquerque", null)

    private val mine = MyClubs(
        listOf(
            ClubSummary(1, "Tuesday readers", 4, "Stoner", ClubProgress(ProgressKind.READING, 47)),
            ClubSummary(2, "Science fiction from the seventies and later", 12, "The Dispossessed: An Ambiguous Utopia", null),
            ClubSummary(3, "New club", 1, null, null),
        ),
        listOf(ClubInvitation(4, "Crime on Fridays", 3, "Ana")),
    )

    private val club = aClub(
        members = listOf(
            ClubMember(me, true, true, ClubProgress(ProgressKind.READING, 47)),
            ClubMember(ana, true, false, ClubProgress(ProgressKind.STOPPED, 68)),
            ClubMember(eva, true, false, ClubProgress(ProgressKind.UNOPENED)),
            ClubMember(rui, false, false, null),
        ),
        current = reading(aBook("Stoner", "John Williams"), finishBy = LocalDate(2099, 1, 31), copy = "uuid1"),
    ).copy(
        name = "Tuesday readers",
        suggestions = listOf(ClubSuggestion(6, aBook("Emma", "Jane Austen"), ana), ClubSuggestion(7, aBook("Solaris", "Stanisław Lem"), me)),
        earlier = listOf(EarlierBook(2, aBook("Persuasion", "Jane Austen"))),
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
    fun theClubInLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        val vm = clubViewModel(TestClubs(club.copy(current = club.current?.copy(copy = null, excluded = true))))
        compose.setContent { MyBooksTheme(Look.entries.first()) { ClubScreen(vm, onBack = {}, onOpenPerson = {}) } }
        shoot("large-text-club")
    }

    @Test
    fun theDialogs() {
        val vm = clubViewModel(TestClubs(club), library, ana, rui, Person("z", "zoe", "Zoe", null))
        compose.setContent { MyBooksTheme(look) { ClubScreen(vm, onBack = {}, onOpenPerson = {}) } }
        val sheets = mapOf(
            "suggest" to ClubSheet.Suggest, "copy" to ClubSheet.ChooseCopy, "start" to ClubSheet.Start("Emma", ClubPick.Suggested(6)), "date" to ClubSheet.FinishDate,
            "invite" to ClubSheet.Invite, "leave" to ClubSheet.Leave,
        )
        for (l in listOf(Look.PAPER, Look.NIGHT)) {
            look = l
            for ((name, sheet) in sheets) {
                compose.waitForIdle()
                vm.open(sheet)
                compose.waitForIdle()
                shoot("${l.name.lowercase()}-$name", compose.onNode(isDialog()))
                vm.closeSheet()
            }
        }
    }
}
