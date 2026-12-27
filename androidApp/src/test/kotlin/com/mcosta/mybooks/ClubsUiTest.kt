package com.mcosta.mybooks

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.CLUB_CHANGED
import com.mcosta.mybooks.social.CLUB_GONE
import com.mcosta.mybooks.social.FINISH_READING
import com.mcosta.mybooks.social.FIVE_BOOKS
import com.mcosta.mybooks.social.NO_CLUBS
import com.mcosta.mybooks.social.NO_COPY
import com.mcosta.mybooks.social.PRIVATE_BOOK
import com.mcosta.mybooks.social.PROGRESS_SEEN
import com.mcosta.mybooks.social.READ_LATER
import com.mcosta.mybooks.social.SocialException.Kind
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.social.clubs.ClubLibrary
import com.mcosta.mybooks.ui.social.clubs.ClubScreen
import com.mcosta.mybooks.ui.social.clubs.ClubsScreen
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

/** The Book clubs page and a club's own page, with the website's texts and button names (web/src/clubs/clubs.test.tsx). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h2600dp")
class ClubsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<Long>()
    private val openedBooks = mutableListOf<Long>()
    private var left = 0

    private fun clubsPage(clubs: TestClubs, vararg people: Person) {
        val vm = clubsViewModel(clubs, *people)
        compose.setContent {
            MyBooksTheme {
                ClubsScreen(vm, onBack = { left++ }, onOpen = { opened += it })
            }
        }
        compose.waitForIdle()
    }

    private fun page(clubs: TestClubs, library: ClubLibrary = TestClubLibrary(), vararg people: Person) {
        val vm = clubViewModel(clubs, library, *people)
        val covers = CoverStore(FileSystem.SYSTEM, ApplicationProvider.getApplicationContext<Application>().filesDir.toOkioPath() / "covers")
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides covers) { MyBooksTheme { ClubScreen(vm, onBack = { left++ }, onOpenPerson = {}, onOpenBook = { openedBooks += it }) } }
        }
        compose.waitForIdle()
    }

    private fun text(text: String) = compose.onNodeWithText(text)
    private fun named(name: String) = compose.onNodeWithContentDescription(name)

    /** A button of the open dialog or sheet. */
    private fun answer(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and (hasAnyAncestor(isDialog()) or hasAnyAncestor(isPopup())))

    /** Says [text] in the open sheet. */
    private fun inSheet(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    /** Takes [item] from the menu called [menu]. */
    private fun choose(menu: String, item: String) {
        named(menu).performClick()
        text(item).performClick()
        compose.waitForIdle()
    }

    private fun noDialog() = compose.onAllNodes(isDialog()).assertCountEquals(0)

    // ---- the Book clubs page ----

    @Test
    fun saysWhatAClubIsWhenThereIsNone() {
        clubsPage(TestClubs())
        text(NO_CLUBS).assertExists()
        text("Start a club").assertExists()
    }

    @Test
    fun listsMyClubsAndOpensOne() {
        val clubs = listOf(
            ClubSummary(3, "Tuesday", 4, listOf(CoverBook("Stoner", "Someone", null), CoverBook("Emma", "Someone", null)), listOf(me, ana)),
            ClubSummary(4, "Alone", 1, emptyList(), listOf(me)),
        )
        clubsPage(TestClubs(mine = MyClubs(clubs)))
        text("Stoner, Emma").assertExists()
        text("No book being read now").assertExists()
        text("1 member").assertExists()
        text("Tuesday").performClick()
        assertEquals(listOf(3L), opened)
    }

    @Test
    fun joinsOrSaysNoThanks() {
        val clubs = TestClubs(mine = MyClubs(invitations = listOf(ClubInvitation(3, "Tuesday", 4, "Ana", ana), ClubInvitation(4, "Sci-fi", 2, null, null))))
        clubsPage(clubs)
        text("Ana invited you to Tuesday").assertExists()
        text("You're invited to Sci-fi").assertExists()
        text("4 members. They will see your progress on the books the club reads.").assertExists()
        named("Join Tuesday").performClick()
        named("No thanks to Sci-fi").performClick()
        compose.waitForIdle()
        assertEquals(listOf("answer 3 true", "answer 4 false"), clubs.calls)
    }

    @Test
    fun saysWhyJoiningFailed() {
        val clubs = TestClubs(mine = MyClubs(invitations = listOf(ClubInvitation(3, "Tuesday", 4, "Ana", ana))))
        clubs.fails["answer"] = Kind.TOO_MANY
        clubsPage(clubs)
        named("Join Tuesday").performClick()
        text("You can be in up to 20 clubs.").assertExists()
        named("Join Tuesday").assertIsEnabled()
    }

    @Test
    fun triesAgainWhenTheClubsCannotLoad() {
        val clubs = TestClubs(mine = MyClubs(listOf(ClubSummary(3, "Tuesday", 4, emptyList(), emptyList()))))
        clubs.fails["mine"] = Kind.OFFLINE
        clubsPage(clubs)
        clubs.fails.clear()
        text("Retry").performClick()
        text("Tuesday").assertExists()
        compose.onAllNodesWithText("Retry").assertCountEquals(0)
    }

    @Test
    fun startsAClubWithTheChosenFriends() {
        val clubs = TestClubs()
        clubsPage(clubs, ana, rui)
        text("Start a club").performClick()
        answer("Start club").assertIsNotEnabled()
        text("Name").performTextInput(" Tuesday ")
        text("Ana").assertIsOff().performClick().assertIsOn()
        answer("Start club").performClick()
        compose.waitForIdle()
        assertEquals(listOf("start Tuesday [ana]"), clubs.calls)
        assertEquals(listOf(9L), opened)
        noDialog()
    }

    @Test
    fun goesBackToCommunity() {
        clubsPage(TestClubs())
        text("Book clubs").assertExists()
        text("Community").performClick()
        assertEquals(1, left)
    }

    @Test
    fun startsAClubWithoutFriends() {
        val clubs = TestClubs()
        clubsPage(clubs)
        text("Start a club").performClick()
        text("Add friends in Community to invite them.").assertExists()
        text("Name").performTextInput("x".repeat(70))
        answer("Start club").performClick()
        assertEquals(listOf("start ${"x".repeat(60)} []"), clubs.calls)
    }

    // ---- a club without a book ----

    private val suggestions = listOf(ClubSuggestion(6, aBook("Emma"), rui), ClubSuggestion(7, aBook("Solaris"), me), ClubSuggestion(8, aBook("Walden"), null))

    @Test
    fun asksForTheFirstBookAndSaysNothingOfWhatIsNotThere() {
        page(TestClubs())
        text("2 members").assertExists()
        text("What shall we read first?").assertExists()
        text("Start a book now, or suggest one and decide together.").assertExists()
        text("Start a book").assertExists()
        text("Suggest a book").assertExists()
        for (heading in listOf("Reading now", "Suggested books", "Read together")) compose.onAllNodesWithText(heading).assertCountEquals(0)
    }

    @Test
    fun theOrganiserMayStartOrRemoveEverySuggestion() {
        val clubs = TestClubs(aClub().copy(suggestions = suggestions))
        page(clubs)
        text("Suggested books").assertExists()
        text("Suggested by Rui").assertExists()
        text("Suggested by you").assertExists()
        compose.onAllNodesWithText("Suggested by", substring = true).assertCountEquals(2)
        compose.onAllNodesWithContentDescription("Start reading", substring = true).assertCountEquals(3)
        // Removing is in the book's details, away from the votes and the start.
        compose.onAllNodesWithText("Remove suggestion").assertCountEquals(0)
        text("Emma").performClick()
        answer("Remove suggestion").performClick()
        compose.waitForIdle()
        assertEquals("removeSuggestion 6", clubs.calls.last())
        noDialog()
    }

    @Test
    fun aMemberOnlySuggestsAndRemovesWhatTheySuggested() {
        val clubs = TestClubs(aClub(organiser = false).copy(suggestions = suggestions))
        page(clubs)
        text("Suggest a book. Ana chooses when to start.").assertExists()
        compose.onAllNodes(hasText("Start", substring = true) and hasClickAction()).assertCountEquals(0)
        compose.onAllNodesWithText("Invite friends").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Options for", substring = true).assertCountEquals(0)
        text("Emma").performClick()
        compose.onAllNodesWithText("Remove suggestion").assertCountEquals(0)
        named("Close").performClick()
        text("Solaris").performClick()
        answer("Remove suggestion").performClick()
        compose.waitForIdle()
        assertEquals("removeSuggestion 7", clubs.calls.last())
        named("Club options").performClick()
        text("Leave club").assertExists()
        for (theirs in listOf("Rename club", "Close club")) compose.onAllNodesWithText(theirs).assertCountEquals(0)
    }

    @Test
    fun startsASuggestionWithADate() {
        val clubs = TestClubs(aClub().copy(suggestions = listOf(ClubSuggestion(6, aBook("Emma", pages = 300), rui))))
        page(clubs)
        named("Start reading Emma").performClick()
        text("300 pages").assertExists()
        compose.onAllNodesWithText("goes on reading", substring = true).assertCountEquals(0)
        named("Finish by (optional): Choose a date").performClick()
        answer("OK").performClick()
        answer("Start reading").performClick()
        compose.waitForIdle()
        assertEquals("startBook 6 ${today()}", clubs.calls.last())
        noDialog()
    }

    @Test
    fun setsTheDateByALengthOfTimeAndTakesItAwayAgain() {
        val clubs = TestClubs(aClub().copy(suggestions = suggestions))
        page(clubs)
        named("Start reading Emma").performClick()
        compose.onAllNodesWithText("Remove").assertCountEquals(0)
        answer("1 month").performClick().assertIsSelected()
        answer("Remove").performClick()
        named("Finish by (optional): Choose a date").assertExists()
        answer("2 months").performClick()
        answer("Start reading").performClick()
        compose.waitForIdle()
        assertEquals("startBook 6 ${today().plus(2, DateTimeUnit.MONTH)}", clubs.calls.last())
    }

    @Test
    fun startsABookOfMineThatNobodySuggested() {
        val clubs = TestClubs()
        page(clubs, TestClubLibrary("Walden"))
        text("Start a book").performClick()
        text("Title, author or ISBN").performTextInput("wal")
        compose.onAllNodesWithText("Search for other books").assertCountEquals(0)
        text("Walden").performClick()
        answer("Start reading").performClick()
        compose.waitForIdle()
        assertEquals("startBook Walden null", clubs.calls.last())
    }

    @Test
    fun suggestsABookOfMine() {
        val clubs = TestClubs(aClub(organiser = false))
        page(clubs, TestClubLibrary("Walden", "Solaris"))
        text("Suggest a book").performClick()
        text("Title, author or ISBN").performTextInput("some wald")
        compose.onAllNodesWithText("Solaris").assertCountEquals(0)
        text("Walden").performClick()
        compose.waitForIdle()
        assertEquals("suggest Walden", clubs.calls.last())
        noDialog()
    }

    /** The cover of a copy in my library may be a photo on this phone: members get its shared copy, or none. */
    @Test
    fun sendsTheSharedCopyOfMyCoverPhoto() {
        val walden = Book(id = 1, title = "Walden", authors = "Someone", coverUrl = "cover:w.jpg")
        val library = TestClubLibrary(listOf(walden, walden.copy(id = 2, title = "Solaris", coverUrl = "cover:s.jpg")))
        library.coverCopies = mapOf(1L to "shared-covers/me/w.jpg")
        val clubs = TestClubs()
        page(clubs, library)
        text("Suggest a book").performClick()
        text("Walden").performClick()
        compose.waitForIdle()
        assertEquals("shared-covers/me/w.jpg", clubs.sent?.coverUrl)
        text("Start a book").performClick()
        text("Solaris").performClick()
        answer("Start reading").performClick()
        compose.waitForIdle()
        assertEquals("Solaris", clubs.sent?.title)
        assertEquals(null, clubs.sent?.coverUrl)
    }

    @Test
    fun asksBeforeTheClubSeesTheCoverOfABookNotShared() {
        val library = TestClubLibrary(listOf(Book(id = 1, title = "Walden", authors = "Someone", coverUrl = "cover:w.jpg")))
        library.heldBack = setOf(1)
        val clubs = TestClubs()
        page(clubs, library)
        text("Suggest a book").performClick()
        text("Walden").performClick()
        compose.waitForIdle()
        assertEquals(null, clubs.sent)
        text("This book is marked \"Don't share\".").assertExists()
        text("Show its cover to the club").assertIsOn()
        answer("Suggest").performClick()
        compose.waitForIdle()
        assertEquals("shared-covers/me/1.jpg", clubs.sent?.coverUrl)
        noDialog()
        // The same while starting it, and members don't get it when I say so.
        text("Start a book").performClick()
        text("Walden").performClick()
        text("Show its cover to the club").assertIsOn().performClick().assertIsOff()
        answer("Start reading").performClick()
        compose.waitForIdle()
        assertEquals("startBook Walden null", clubs.calls.last())
        assertEquals(null, clubs.sent?.coverUrl)
    }

    private fun list() = compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog()) and hasAnyDescendant(hasText("Someone", substring = true)))

    @Test
    fun showsMoreOfMyBooksThirtyAtATime() {
        page(TestClubs(), TestClubLibrary(*Array(70) { "Book ${(it + 1).toString().padStart(2, '0')}" }))
        text("Suggest a book").performClick()
        list().performScrollToNode(hasText("Show more"))
        text("Book 30").assertExists()
        compose.onAllNodesWithText("Book 31").assertCountEquals(0)
        text("Show more").performClick()
        list().performScrollToNode(hasText("Book 60"))
        list().performScrollToNode(hasText("Show more"))
        text("Show more").performClick()
        list().performScrollToNode(hasText("Book 70"))
        compose.onAllNodesWithText("Show more").assertCountEquals(0)
    }

    @Test
    fun ordersMyBooksByTitleAuthorOrPublisher() {
        page(
            TestClubs(),
            TestClubLibrary(
                listOf(
                    Book(id = 1, title = "Emma", authors = "Jane Austen", publisher = "Collins"),
                    Book(id = 2, title = "Solaris", authors = "Adam Lem"),
                    Book(id = 3, title = "Walden", authors = "Zoe Abbey", publisher = "Vintage"),
                ),
            ),
        )
        text("Suggest a book").performClick()
        fun shown() = listOf("Emma", "Solaris", "Walden").sortedBy { text(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(listOf("Emma", "Solaris", "Walden"), shown())
        compose.onAllNodesWithText("Collins").assertCountEquals(0)
        text("Author").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Walden", "Emma", "Solaris"), shown())
        text("Publisher").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Emma", "Walden", "Solaris"), shown())
        text("Collins").assertExists()
    }

    @Test
    fun suggestsABookFoundBySearchingAndSaysWhenItIsAlreadyThere() {
        val clubs = TestClubs().apply { suggested = false }
        page(clubs)
        text("Suggest a book").performClick()
        text("Your library is empty.").assertExists()
        text("Title, author or ISBN").performTextInput("emma")
        text("Search for other books").performClick()
        text("Found emma").performClick()
        assertEquals("suggest Found emma", clubs.calls.last())
        text("It's already on the list").assertExists()
    }

    // ---- votes and details ----

    private val solaris = ClubSuggestion(6, aBook("Solaris", pages = 300).copy(blurb = "A living ocean."), rui, likes = 3, dislikes = 1)
    private fun suggested(vararg suggestions: ClubSuggestion, organiser: Boolean = false) =
        TestClubs(aClub(organiser = organiser).copy(suggestions = suggestions.toList()))

    @Test
    fun takesMyVoteChangesItAndTakesItBack() {
        val clubs = suggested(solaris)
        page(clubs)
        named("Like Solaris: 3").assertIsNotSelected().performClick()
        named("Like Solaris: 4").assertIsSelected()
        named("Don't like Solaris: 1").assertIsNotSelected().performClick()
        named("Like Solaris: 3").assertIsNotSelected()
        named("Don't like Solaris: 2").assertIsSelected().performClick()
        named("Don't like Solaris: 1").assertIsNotSelected()
        assertEquals(listOf("vote 6 true", "vote 6 false", "vote 6 null"), clubs.calls)
    }

    @Test
    fun showsOnlyTheTotalsOnMyOwnSuggestionAndToTheOrganiser() {
        page(suggested(solaris.copy(by = me)))
        text("Like 3").assertExists()
        text("Don't like 1").assertExists()
        compose.onAllNodesWithContentDescription("ike Solaris", substring = true).assertCountEquals(0)
        text("Solaris").performClick()
        inSheet("What members think").assertExists()
        answer("Remove suggestion").assertExists()
        compose.onAllNodes(hasText("Start reading")).assertCountEquals(0)
    }

    @Test
    fun theOrganiserStartsFromTheDetails() {
        val clubs = suggested(solaris, organiser = true)
        page(clubs)
        text("Like 3").assertExists()
        compose.onAllNodesWithContentDescription("ike Solaris", substring = true).assertCountEquals(0)
        text("Solaris").performClick()
        inSheet("What members think").assertExists()
        answer("Start reading").performClick()
        named("Finish by (optional): Choose a date").assertExists()
        answer("Start reading").performClick()
        compose.waitForIdle()
        assertEquals("startBook 6 null", clubs.calls.last())
    }

    @Test
    fun showsASuggestedBookToVoteOnAndToAddToMyLibrary() {
        val clubs = suggested(solaris)
        page(clubs)
        text("Solaris").performClick()
        for (what in listOf("Solaris", "300 pages", "Suggested by Rui", "A living ocean.", "Should the club read it?")) inSheet(what).assertExists()
        compose.onNode(hasContentDescription("Like Solaris: 3") and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(hasContentDescription("Like Solaris: 4") and hasAnyAncestor(isDialog())).assertIsSelected()
        answer("To buy").performClick()
        compose.waitForIdle()
        inSheet("In your library · To buy").assertExists()
        compose.onAllNodesWithText("Add to my library").assertCountEquals(0)
        answer("Open").performClick()
        assertEquals(listOf(77L), openedBooks)
    }

    @Test
    fun showsABookBeingReadWhichHasNoVoteAndLinksTheCopyIAdd() {
        val clubs = TestClubs(aClub(reading(finishBy = LocalDate(2099, 1, 31), copy = null), organiser = false))
        page(clubs)
        text("Stoner").performClick()
        inSheet("The club is reading it until 31 January 2099").assertExists()
        for (theirs in listOf("Should the club read it?", "What members think", "Remove suggestion")) compose.onAllNodesWithText(theirs).assertCountEquals(0)
        answer("To read").performClick()
        compose.waitForIdle()
        assertTrue("${clubs.calls}", "openBook 5 uuid77" in clubs.calls)
        inSheet("In your library · To read").assertExists()
    }

    @Test
    fun saysALinkedCopyIsInMyLibraryWhateverItsTitle() {
        val copy = Book(id = 1, title = "Um homem bom", authors = "Another", status = ReadingStatus.READ)
        page(TestClubs(aClub(reading(copy = "uuid1"))), TestClubLibrary(listOf(copy)))
        text("Stoner").performClick()
        inSheet("In your library · Read").assertExists()
    }

    @Test
    fun saysInTheDetailsThatFiveBooksAreTheMost() {
        val five = listOf("A", "B", "C", "D", "E").mapIndexed { i, title -> reading(title, 10L + i) }
        page(TestClubs(aClub(*five.toTypedArray()).copy(suggestions = listOf(solaris))))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Solaris"))
        text("Solaris").performClick()
        answer("Start reading").assertIsNotEnabled()
        inSheet(FIVE_BOOKS).assertExists()
    }

    // ---- a club reading ----

    /** Android may end the app behind an open sheet; what was chosen there is not for the next book. */
    @Test
    fun aDateNotSavedNeverMovesToAnotherBook() {
        val clubs = TestClubs(aClub(reading(finishBy = LocalDate(2099, 1, 31)), emma()))
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            val vm = remember { clubViewModel(clubs) }
            MyBooksTheme { ClubScreen(vm, onBack = {}, onOpenPerson = {}, onOpenBook = {}) }
        }
        named("Edit reading, Stoner").performClick()
        answer("+ 1 week").performClick()
        named("Finish by: 7 February 2099").assertExists()
        restoration.emulateSavedInstanceStateRestore()
        noDialog()
        named("Edit reading, Emma").performClick()
        named("Finish by: Choose a date").assertExists()
    }

    private fun reads(percent: Int) = ClubProgress(ProgressKind.READING, percent)

    // Real graphics: without them every letter is one pixel wide.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun givesALongNameItsOwnLineInLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        val eva = Person("e", "eva", "Eva Maria dos Santos Albuquerque", null)
        page(TestClubs(aClub(reading(), members = listOf(ClubMember(me, true, true), ClubMember(eva, true, false)))))
        val name = compose.onAllNodesWithText(eva.displayName, useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        val progress = compose.onNodeWithText("Not opened yet", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("$name, $progress", progress.top >= name.bottom)
    }

    @Test
    fun showsWhereEveryoneIs() {
        val zoe = Person("z", "zoe", "Zoe", null)
        val members = listOf(ClubMember(ana, true, false), ClubMember(me, true, true), ClubMember(rui, true, false), ClubMember(zoe, false, false))
        val progress = mapOf("me" to reads(47), "ana" to ClubProgress(ProgressKind.STOPPED, 12))
        page(TestClubs(aClub(reading(finishBy = LocalDate(2099, 1, 31), progress = progress), members = members)))
        text("3 members").assertExists()
        text(PROGRESS_SEEN).assertExists()
        text("Finish by 31 January 2099").assertExists()
        compose.onNodeWithText("days left", substring = true).assertExists()
        // On the line only where that is known, in its order.
        named("Ana: Stopped at 12%, You: 47%").assertExists()
        text("Stopped at 12%").assertExists()
        text("Not opened yet").assertExists()
        // I come first in the list; who is only invited isn't in it.
        val tops = listOf("47%", "Stopped at 12%", "Not opened yet").map { text(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        compose.onAllNodesWithText("Zoe").assertCountEquals(1)
        text("Invited").assertExists()
        text("Organiser").assertExists()
        text("@rui").assertExists()
    }

    @Test
    fun opensTheListOfTheOnlyBook() {
        page(TestClubs(aClub(reading())))
        text("You").assertExists()
        text("Hide list").performClick()
        compose.onAllNodesWithText("You").assertCountEquals(0)
        text("Ana hasn't started.").assertExists()
        text("Show everyone").assertExists()
    }

    @Test
    fun opensTheListOfOneOfSeveralBooksWhenAsked() {
        page(TestClubs(aClub(reading(progress = mapOf("me" to reads(47), "ana" to reads(9))), emma())))
        compose.onAllNodesWithText("You").assertCountEquals(0)
        text("Nobody has started yet.").assertExists()
        named("Show everyone, Emma").performClick()
        compose.onAllNodesWithText("Not opened yet").assertCountEquals(2)
        named("Show everyone, Stoner").assertExists()
    }

    @Test
    fun showsEachBookWithItsOwnDateAndCopy() {
        val clubs = TestClubs(aClub(reading(finishBy = LocalDate(2099, 1, 31), copy = "uuid1"), emma(copy = null)))
        page(clubs, TestClubLibrary("Stoner: a novel"))
        text("Your copy: Stoner: a novel").assertExists()
        text("No finish date").assertExists()
        text("Started 20 December 2025").assertExists()
        text(NO_COPY).assertExists()
        assertTrue(text("Stoner").getUnclippedBoundsInRoot().top < text("Emma").getUnclippedBoundsInRoot().top)
        text("Add to my library").performClick()
        compose.waitForIdle()
        assertTrue("${clubs.calls}", "openBook 6 uuid77" in clubs.calls)
    }

    @Test
    fun saysWhenMyLibraryIsNotSavedOnlineYet() {
        val clubs = TestClubs(aClub(reading(copy = null)))
        page(clubs)
        clubs.fails["openBook"] = Kind.REJECTED
        text("Add to my library").performClick()
        text("Your library isn't saved online yet. Try again in a moment.").assertExists()
        text("Add to my library").assertIsEnabled()
    }

    @Test
    fun choosesMyCopy() {
        val clubs = TestClubs(aClub(reading(copy = null)))
        page(clubs, TestClubLibrary("Walden", "Stoner, 2nd edition"))
        text("Choose my copy").performClick()
        text("Stoner, 2nd edition").performClick()
        compose.waitForIdle()
        assertEquals("openBook 5 uuid2", clubs.calls.last())
        noDialog()
    }

    @Test
    fun tellsTwoCopiesApart() {
        val clubs = TestClubs(aClub(reading(copy = "uuid1")))
        page(
            clubs,
            TestClubLibrary(
                listOf(
                    Book(id = 1, title = "Stoner", authors = "Someone", status = ReadingStatus.READ, publisher = "Vintage", publishedYear = 2012),
                    Book(id = 2, title = "Stoner", authors = "Someone", publishedYear = 2003),
                ),
            ),
        )
        compose.onAllNodesWithText("Your copy", substring = true).assertCountEquals(0)
        text("Change copy").performClick()
        text("Read · Vintage · 2012").assertExists()
        text("To read · 2003").performClick()
        compose.waitForIdle()
        assertEquals("openBook 5 uuid2", clubs.calls.last())
    }

    @Test
    fun showsAPrivateBookOnlyWhenISaySo() {
        val clubs = TestClubs(aClub(reading(excluded = true)))
        page(clubs)
        text(PRIVATE_BOOK).assertExists()
        clubs.club = aClub(reading(excluded = true, shown = true))
        text("Show my progress").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText(PRIVATE_BOOK).assertCountEquals(0)
        text("Hide my progress").performClick()
        assertEquals(listOf("showProgress 5 true", "showProgress 5 false"), clubs.calls)
    }

    @Test
    fun startsAnotherBookBesideTheOnesBeingRead() {
        val clubs = TestClubs(aClub(reading()).copy(suggestions = suggestions))
        page(clubs)
        text("Start another book").assertIsEnabled()
        named("Start reading Emma").performClick()
        text("The club goes on reading Stoner too.").assertExists()
        answer("Cancel").performClick()
        compose.waitForIdle()
        noDialog()
        assertEquals(emptyList<String>(), clubs.calls)
    }

    @Test
    fun startsNoSixthBook() {
        val five = listOf("A", "B", "C", "D", "E").mapIndexed { i, title -> reading(title, 10L + i) }
        page(TestClubs(aClub(*five.toTypedArray()).copy(suggestions = suggestions.take(1))))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Emma"))
        text(FIVE_BOOKS).assertExists()
        text("Start another book").assertIsNotEnabled()
        named("Start reading Emma").assertIsNotEnabled()
        text("Suggest a book").assertIsEnabled()
    }

    @Test
    fun finishesOneReadingAfterAsking() {
        val clubs = TestClubs(aClub(reading(), emma()))
        page(clubs)
        named("Edit reading, Emma").performClick()
        text("Emma goes to the \"Read together\" shelf.").performClick()
        text("Finish reading Emma?").assertExists()
        text(FINISH_READING).assertExists()
        assertEquals(emptyList<String>(), clubs.calls)
        answer("Finish reading").performClick()
        compose.waitForIdle()
        assertEquals(listOf("finishBook 6"), clubs.calls)
        noDialog()
    }

    @Test
    fun putsAReadingOffForLaterAfterAsking() {
        val clubs = TestClubs(aClub(reading()))
        page(clubs)
        text("Edit reading").performClick()
        text("Stoner goes back to \"Suggested books\".").performClick()
        text("Read Stoner later?").assertExists()
        text(READ_LATER).assertExists()
        answer("Read it later").performClick()
        assertEquals(listOf("readLater 5"), clubs.calls)
    }

    @Test
    fun showsWhatWasReadTogether() {
        page(TestClubs(aClub(reading()).copy(earlier = listOf(EarlierBook(2, aBook("Persuasion"), Instant.parse("2026-11-15T12:00:00Z"))))))
        text("Read together").assertExists()
        text("Nov 2026").assertExists()
        named("Persuasion").performClick()
        inSheet("Read together in Nov 2026").assertExists()
        for (theirs in listOf("Start reading", "What members think")) compose.onAllNodesWithText(theirs).assertCountEquals(0)
        named("Close").performClick()
        compose.waitForIdle()
        noDialog()
    }

    @Test
    fun changesAndClearsTheFinishDate() {
        val clubs = TestClubs(aClub(reading(finishBy = LocalDate(2099, 1, 31))))
        page(clubs)
        text("Edit reading").performClick()
        text("Started 20 December 2025, 2 members").assertExists()
        // The same date again is nothing to save.
        answer("Save").performClick()
        compose.waitForIdle()
        noDialog()
        assertEquals(emptyList<String>(), clubs.calls)
        text("Edit reading").performClick()
        answer("+ 1 week").performClick()
        answer("+ 1 month").performClick()
        named("Finish by: 7 March 2099").assertExists()
        answer("Save").performClick()
        compose.waitForIdle()
        assertEquals("setFinish 5 2099-03-07", clubs.calls.last())
        text("Edit reading").performClick()
        answer("Remove").performClick()
        answer("Save").performClick()
        assertEquals("setFinish 5 null", clubs.calls.last())
    }

    // The server takes dates the picker's usual years leave out.
    @Test
    fun opensTheCalendarOnADateFarAway() {
        val clubs = TestClubs(aClub(reading(finishBy = LocalDate(2150, 1, 31))))
        page(clubs)
        text("Edit reading").performClick()
        named("Finish by: 31 January 2150").performClick()
        answer("OK").performClick()
        named("Finish by: 31 January 2150").assertExists()
    }

    @Test
    fun aMemberEditsNoReading() {
        page(TestClubs(aClub(reading(), organiser = false)))
        text("Hide list").assertExists()
        text("Suggest a book").assertExists()
        for (theirs in listOf("Edit reading", "Start another book")) compose.onAllNodesWithText(theirs).assertCountEquals(0)
    }

    // ---- members ----

    @Test
    fun invitesFriendsWhoAreNotHereYet() {
        val clubs = TestClubs()
        page(clubs, TestClubLibrary(), ana, rui)
        text("Invite friends").performClick()
        answer("Send invitations").assertIsNotEnabled()
        // Ana is a member: they are only on the page behind.
        compose.onAllNodesWithText("Ana").assertCountEquals(1)
        text("Rui").performClick()
        answer("Send invitations").performClick()
        text("Invitation sent").assertExists()
        assertEquals(listOf("invite [rui]"), clubs.calls)
    }

    @Test
    fun invitesNoMoreThanFit() {
        val here = List(14) { ClubMember(Person("p$it", "p$it", "Person $it", null), true, false) }
        page(TestClubs(aClub(members = here)), TestClubLibrary(), ana, rui)
        text("Invite friends").performClick()
        text("Ana").performClick()
        text("Rui").performClick().assertIsOff()
        text("A club has at most 15 people, open invitations included.").assertExists()
    }

    @Test
    fun takesBackAnInvitationAndRemovesAMember() {
        val clubs = TestClubs(aClub().let { it.copy(members = it.members + ClubMember(rui, false, false)) })
        page(clubs)
        choose("Options for Rui", "Take back invitation")
        assertEquals(listOf("remove rui"), clubs.calls)
        choose("Options for Ana", "Remove from club")
        text("Ana stops seeing the club, and members stop seeing their progress.").assertExists()
        answer("Remove").performClick()
        assertEquals(listOf("remove rui", "remove ana"), clubs.calls)
    }

    @Test
    fun renamesTheClub() {
        val clubs = TestClubs()
        page(clubs)
        choose("Club options", "Rename club")
        fun type(name: String) = compose.onNode(hasSetTextAction()).performTextReplacement(name)
        type(" ")
        answer("Save").assertIsNotEnabled()
        type("Wednesday")
        answer("Save").performClick()
        assertEquals(listOf("rename Wednesday"), clubs.calls)
    }

    @Test
    fun leavesAfterSayingWhatThatDoes() {
        val clubs = TestClubs()
        page(clubs)
        choose("Club options", "Leave club")
        text("You stop seeing the club, and members stop seeing your progress. Ana becomes the organiser.").assertExists()
        answer("Leave club").performClick()
        compose.waitForIdle()
        assertEquals(listOf("leave"), clubs.calls)
        assertEquals(1, left)
    }

    @Test
    fun closesTheClubAfterAsking() {
        val clubs = TestClubs()
        page(clubs)
        choose("Club options", "Close club")
        text("This deletes the club for everyone. It can't be undone.").assertExists()
        answer("Close club").performClick()
        compose.waitForIdle()
        assertEquals(listOf("close"), clubs.calls)
        assertEquals(1, left)
    }

    // ---- when something changed meanwhile ----

    @Test
    fun saysTheClubIsGoneOnlyWhenItIs() {
        val clubs = TestClubs(aClub().copy(suggestions = suggestions))
        page(clubs)
        clubs.fails["removeSuggestion"] = Kind.NOT_AVAILABLE
        fun removeEmma() {
            text("Emma").performClick()
            answer("Remove suggestion").performClick()
            compose.waitForIdle()
        }
        removeEmma()
        text(CLUB_CHANGED).assertExists()
        text("Tuesday").assertExists()
        clubs.fails["page"] = Kind.NOT_AVAILABLE
        removeEmma()
        text(CLUB_GONE).assertExists()
        compose.onAllNodesWithText("Tuesday").assertCountEquals(0)
    }

    @Test
    fun triesAgainWhenOffline() {
        val clubs = TestClubs()
        clubs.fails["page"] = Kind.OFFLINE
        page(clubs)
        clubs.fails.clear()
        text("Retry").performClick()
        text("Tuesday").assertExists()
    }
}
