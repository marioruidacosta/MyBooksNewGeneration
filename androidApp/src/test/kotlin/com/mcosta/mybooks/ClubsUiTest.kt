package com.mcosta.mybooks

import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.CLUB_CHANGED
import com.mcosta.mybooks.social.CLUB_GONE
import com.mcosta.mybooks.social.INVITATION_NOTE
import com.mcosta.mybooks.social.NO_CLUBS
import com.mcosta.mybooks.social.NO_COPY
import com.mcosta.mybooks.social.PRIVATE_BOOK
import com.mcosta.mybooks.social.PROGRESS_SEEN
import com.mcosta.mybooks.social.SocialException.Kind
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.ui.social.clubs.ClubLibrary
import com.mcosta.mybooks.ui.social.clubs.ClubScreen
import com.mcosta.mybooks.ui.social.clubs.ClubsSection
import com.mcosta.mybooks.ui.social.clubs.StartClubSheet
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.today
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The book clubs' section and page, with the website's texts and button names (web/src/clubs/clubs.test.tsx). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h2600dp")
class ClubsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<Long>()
    private var left = 0

    private fun section(clubs: TestClubs, vararg people: Person) {
        val vm = clubsViewModel(clubs, *people)
        compose.setContent {
            MyBooksTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                ClubsSection(state, vm::openStart, { opened += it }, vm::answer, vm::load)
                if (state.naming) StartClubSheet(state, vm::friends, vm::start, vm::closeStart)
            }
        }
        compose.waitForIdle()
    }

    private fun page(clubs: TestClubs, library: ClubLibrary = TestClubLibrary(), vararg people: Person) {
        val vm = clubViewModel(clubs, library, *people)
        compose.setContent { MyBooksTheme { ClubScreen(vm, onBack = { left++ }, onOpenPerson = {}) } }
        compose.waitForIdle()
    }

    private fun text(text: String) = compose.onNodeWithText(text)
    private fun named(name: String) = compose.onNodeWithContentDescription(name)

    /** A button of the open dialog or sheet. */
    private fun answer(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and (hasAnyAncestor(isDialog()) or hasAnyAncestor(isPopup())))

    private fun noDialog() = compose.onAllNodes(isDialog()).assertCountEquals(0)

    // ---- on Community ----

    @Test
    fun saysWhatAClubIsWhenThereIsNone() {
        section(TestClubs())
        text(NO_CLUBS).assertExists()
        text("Start a club").assertExists()
    }

    @Test
    fun listsMyClubsAndOpensOne() {
        val clubs = listOf(
            ClubSummary(3, "Tuesday", 4, "Stoner", ClubProgress(ProgressKind.READING, 47)),
            ClubSummary(4, "Alone", 1, null, null),
        )
        section(TestClubs(mine = MyClubs(clubs)))
        text("Stoner · 47%").assertExists()
        text("No book being read now").assertExists()
        text("1 member").assertExists()
        text("Tuesday").performClick()
        assertEquals(listOf(3L), opened)
    }

    @Test
    fun joinsOrSaysNoThanks() {
        val clubs = TestClubs(mine = MyClubs(invitations = listOf(ClubInvitation(3, "Tuesday", 4, "Ana"), ClubInvitation(4, "Sci-fi", 2, null))))
        section(clubs)
        text("Ana invited you to Tuesday").assertExists()
        text("You're invited to Sci-fi").assertExists()
        compose.onAllNodesWithText(INVITATION_NOTE).assertCountEquals(2)
        named("Join Tuesday").performClick()
        named("No thanks to Sci-fi").performClick()
        compose.waitForIdle()
        assertEquals(listOf("answer 3 true", "answer 4 false"), clubs.calls)
    }

    @Test
    fun saysWhyJoiningFailed() {
        val clubs = TestClubs(mine = MyClubs(invitations = listOf(ClubInvitation(3, "Tuesday", 4, "Ana"))))
        clubs.fails["answer"] = Kind.TOO_MANY
        section(clubs)
        named("Join Tuesday").performClick()
        text("You can be in up to 20 clubs.").assertExists()
        named("Join Tuesday").assertIsEnabled()
    }

    @Test
    fun triesAgainWhenTheClubsCannotLoad() {
        val clubs = TestClubs(mine = MyClubs(listOf(ClubSummary(3, "Tuesday", 4, null, null))))
        clubs.fails["mine"] = Kind.OFFLINE
        section(clubs)
        clubs.fails.clear()
        text("Retry").performClick()
        text("Tuesday").assertExists()
        compose.onAllNodesWithText("Retry").assertCountEquals(0)
    }

    @Test
    fun startsAClubWithTheChosenFriends() {
        val clubs = TestClubs()
        section(clubs, ana, rui)
        text("Start a club").performClick()
        answer("Start club").assertIsNotEnabled()
        text("Name").performTextInput(" Tuesday ")
        text("Ana").assertIsOff().performClick().assertIsOn()
        answer("Start club").performClick()
        compose.waitForIdle()
        assertEquals(listOf("start Tuesday [ana]"), clubs.calls)
    }

    @Test
    fun startsAClubWithoutFriends() {
        val clubs = TestClubs()
        section(clubs)
        text("Start a club").performClick()
        text("Add friends in Community to invite them.").assertExists()
        text("Name").performTextInput("x".repeat(70))
        answer("Start club").performClick()
        assertEquals(listOf("start ${"x".repeat(60)} []"), clubs.calls)
    }

    // ---- a club without a book ----

    private val suggestions = listOf(ClubSuggestion(6, aBook("Emma"), rui), ClubSuggestion(7, aBook("Solaris"), me), ClubSuggestion(8, aBook("Walden"), null))

    @Test
    fun theOrganiserMayStartOrRemoveEverySuggestion() {
        page(TestClubs(aClub().copy(suggestions = suggestions)))
        text("2 members").assertExists()
        text("No book being read now").assertExists()
        text("Members can suggest books. You choose when to start.").assertExists()
        text("suggested by Rui").assertExists()
        text("suggested by you").assertExists()
        compose.onAllNodesWithText("suggested by", substring = true).assertCountEquals(2)
        compose.onAllNodesWithContentDescription("Start reading", substring = true).assertCountEquals(3)
        for (title in listOf("Emma", "Solaris", "Walden")) named("Remove $title").assertExists()
    }

    @Test
    fun aMemberOnlySuggestsAndRemovesWhatTheySuggested() {
        val clubs = TestClubs(aClub(organiser = false).copy(suggestions = suggestions))
        page(clubs)
        text("Members can suggest books. Ana chooses when to start.").assertExists()
        compose.onAllNodesWithText("Start", substring = true).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Remove", substring = true).assertCountEquals(1)
        for (theirs in listOf("Invite friends", "Rename", "Close club")) compose.onAllNodesWithText(theirs).assertCountEquals(0)
        named("Remove Solaris").performClick()
        assertEquals("removeSuggestion 7", clubs.calls.last())
    }

    @Test
    fun startsASuggestionWithADate() {
        val clubs = TestClubs(aClub().copy(suggestions = suggestions))
        page(clubs)
        named("Start reading Emma").performClick()
        compose.onAllNodesWithText("moves to Earlier books", substring = true).assertCountEquals(0)
        text("Finish by (optional)").assertExists()
        answer("Set").performClick()
        answer("OK").performClick()
        compose.onAllNodesWithText("Finish by (optional)").assertCountEquals(0)
        answer("Start reading").performClick()
        compose.waitForIdle()
        assertEquals("startBook 6 ${today()}", clubs.calls.last())
        noDialog()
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

    // ---- a club reading a book ----

    private fun member(person: Person, kind: ProgressKind, percent: Int? = null) = ClubMember(person, true, person == me, ClubProgress(kind, percent))

    // Real graphics: without them every letter is one pixel wide.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun givesALongNameItsOwnLineInLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        val eva = Person("e", "eva", "Eva Maria dos Santos Albuquerque", null)
        page(TestClubs(aClub(members = listOf(member(me, ProgressKind.READING, 47), member(eva, ProgressKind.UNOPENED)), current = reading())))
        val name = compose.onAllNodesWithText(eva.displayName)[0].getUnclippedBoundsInRoot()
        val progress = text("Hasn't opened it yet").getUnclippedBoundsInRoot()
        assertTrue("$name, $progress", progress.top >= name.bottom)
    }

    @Test
    fun showsHowFarEachOneIs() {
        val members = listOf(
            member(me, ProgressKind.READING, 47), member(ana, ProgressKind.STOPPED, 12), member(rui, ProgressKind.UNOPENED),
            ClubMember(Person("x", "x", "Eva", null), false, false, null),
        )
        page(TestClubs(aClub(members = members, current = reading(finishBy = LocalDate(2099, 1, 31))).copy(earlier = listOf(EarlierBook(2, aBook("Persuasion"))))))
        text("3 members").assertExists()
        text("Finish by 31 January 2099").assertExists()
        text(PROGRESS_SEEN).assertExists()
        named("You, 47%").assertExists()
        named("Ana, 12%").assertExists()
        text("Stopped at 12%").assertExists()
        text("Hasn't opened it yet").assertExists()
        // A bar only where the percentage is known.
        compose.onAllNodes(SemanticsMatcher("a bar") { it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null }).assertCountEquals(2)
        text("Earlier books").assertExists()
        // On the drawn cover and beside it.
        compose.onAllNodesWithText("Persuasion").assertCountEquals(2)
        text("Invited").assertExists()
        text("Organiser").assertExists()
    }

    @Test
    fun addsTheBookToMyLibrary() {
        val clubs = TestClubs(aClub(current = reading(copy = null)))
        page(clubs)
        text(NO_COPY).assertExists()
        text("Choose my copy").assertExists()
        text("Add to my library").performClick()
        compose.waitForIdle()
        assertTrue("${clubs.calls}", "openBook 5 uuid77" in clubs.calls)
    }

    @Test
    fun saysWhenMyLibraryIsNotSavedOnlineYet() {
        val clubs = TestClubs(aClub(current = reading(copy = null)))
        page(clubs)
        clubs.fails["openBook"] = Kind.REJECTED
        text("Add to my library").performClick()
        text("Your library isn't saved online yet. Try again in a moment.").assertExists()
        text("Add to my library").assertIsEnabled()
    }

    @Test
    fun usesAnotherCopy() {
        val clubs = TestClubs(aClub(current = reading()))
        page(clubs, TestClubLibrary("Walden", "Stoner, 2nd edition"))
        text("Use another copy").performClick()
        text("Stoner, 2nd edition").performClick()
        compose.waitForIdle()
        assertEquals("openBook 5 uuid2", clubs.calls.last())
        noDialog()
    }

    @Test
    fun namesMyCopyAndTellsTwoCopiesApart() {
        val clubs = TestClubs(aClub(current = reading(copy = "uuid1")))
        page(
            clubs,
            TestClubLibrary(
                listOf(
                    Book(id = 1, title = "Stoner: a novel", authors = "Someone", status = ReadingStatus.READ, publisher = "Vintage", publishedYear = 2012),
                    Book(id = 2, title = "Stoner: a novel", authors = "Someone", publishedYear = 2003),
                ),
            ),
        )
        text("Your copy: Stoner: a novel").assertExists()
        text("Use another copy").performClick()
        text("Read · Vintage · 2012").assertExists()
        text("To read · 2003").performClick()
        compose.waitForIdle()
        assertEquals("openBook 5 uuid2", clubs.calls.last())
    }

    @Test
    fun showsAPrivateBookOnlyWhenISaySo() {
        val clubs = TestClubs(aClub(current = reading(excluded = true)))
        page(clubs)
        text(PRIVATE_BOOK).assertExists()
        clubs.club = aClub(current = reading(excluded = true, shown = true))
        text("Show my progress").performClick()
        text(PROGRESS_SEEN).assertExists()
        text("Hide my progress").performClick()
        assertEquals(listOf("showProgress 5 true", "showProgress 5 false"), clubs.calls)
    }

    @Test
    fun asksBeforeAnotherBookReplacesThisOne() {
        page(TestClubs(aClub(current = reading()).copy(suggestions = suggestions)))
        named("Start reading Emma").performClick()
        text("Stoner moves to Earlier books. Start Emma?").assertExists()
        text("Start another book").assertExists()
    }

    @Test
    fun finishesTheReadingAfterAsking() {
        val clubs = TestClubs(aClub(current = reading()))
        page(clubs)
        text("Finish reading").performClick()
        text("Stoner moves to Earlier books. The club will have no book until you start one.").assertExists()
        assertEquals(emptyList<String>(), clubs.calls)
        answer("Finish reading").performClick()
        assertEquals(listOf("finishBook 5"), clubs.calls)
    }

    @Test
    fun changesAndClearsTheFinishDate() {
        // The server takes dates the picker's usual years leave out.
        val clubs = TestClubs(aClub(current = reading(finishBy = LocalDate(2150, 1, 31))))
        page(clubs)
        text("Change finish date").performClick()
        answer("Change").performClick()
        answer("OK").performClick()
        answer("Save").performClick()
        assertEquals("setFinish 5 2150-01-31", clubs.calls.last())
        text("Change finish date").performClick()
        answer("Remove date").performClick()
        assertEquals("setFinish 5 null", clubs.calls.last())
    }

    // ---- members ----

    @Test
    fun invitesFriendsWhoAreNotHereYet() {
        val clubs = TestClubs()
        page(clubs, TestClubLibrary(), ana, rui)
        text("Invite friends").performClick()
        answer("Send invitations").assertIsNotEnabled()
        // Ana is a member: she is only on the page behind.
        compose.onAllNodesWithText("Ana").assertCountEquals(1)
        text("Rui").performClick()
        answer("Send invitations").performClick()
        text("Invitation sent").assertExists()
        assertEquals(listOf("invite [rui]"), clubs.calls)
    }

    @Test
    fun invitesNoMoreThanFit() {
        val here = List(14) { ClubMember(Person("p$it", "p$it", "Person $it", null), true, false, null) }
        page(TestClubs(aClub(members = here)), TestClubLibrary(), ana, rui)
        text("Invite friends").performClick()
        text("Ana").performClick()
        text("Rui").performClick().assertIsOff()
        text("A club has at most 15 people, open invitations included.").assertExists()
    }

    @Test
    fun takesBackAnInvitationAndRemovesAMember() {
        val clubs = TestClubs(aClub().let { it.copy(members = it.members + ClubMember(rui, false, false, null)) })
        page(clubs)
        named("Take back the invitation to Rui").performClick()
        assertEquals(listOf("remove rui"), clubs.calls)
        named("Remove Ana").performClick()
        text("Ana stops seeing the club, and members stop seeing their progress.").assertExists()
        answer("Remove").performClick()
        assertEquals(listOf("remove rui", "remove ana"), clubs.calls)
    }

    // A small window: in a tall one a dialog with a text field never gets idle under Robolectric.
    @Test
    @Config(qualifiers = "w320dp-h470dp")
    fun renamesTheClub() {
        val clubs = TestClubs()
        page(clubs)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Rename"))
        text("Rename").performClick()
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
        text("Leave club").performClick()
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
        text("Close club").performClick()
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
        named("Remove Emma").performClick()
        text(CLUB_CHANGED).assertExists()
        text("Tuesday").assertExists()
        clubs.fails["page"] = Kind.NOT_AVAILABLE
        named("Remove Emma").performClick()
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
