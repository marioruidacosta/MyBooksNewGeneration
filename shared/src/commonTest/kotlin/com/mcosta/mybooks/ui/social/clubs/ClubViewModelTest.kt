package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.FakeClubs
import com.mcosta.mybooks.social.FakeSocial
import com.mcosta.mybooks.social.SocialException.Kind
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.CurrentBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.social.socialFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ClubViewModelTest : MainDispatcherTest() {
    private val stoner = FeedBook("club:5", null, "Stoner", "John Williams", null, pages = 288)
    private fun current(opened: Boolean = true, copy: String? = null) =
        CurrentBook(5, stoner, null, opened, copy, excluded = false, shown = false, mine = ClubProgress(ProgressKind.NOT_STARTED))
    private fun club(current: CurrentBook? = null, name: String = "Tuesday") = Club(1, name, false, emptyList(), current)
    private val mine = Book(id = 7, title = "Stoner", authors = "John Williams", status = ReadingStatus.READING)

    private lateinit var clubs: FakeClubs

    /** The library, noting what it does among the server's calls. */
    private inner class Library(vararg books: Book, val sync: suspend () -> Unit = {}) : ClubLibrary {
        val books = books.toMutableList()
        var addFails = false
        var noUuids = false

        override suspend fun sync() {
            clubs.calls += "sync"
            sync.invoke()
        }

        override suspend fun books() = books
        override suspend fun uuidOf(id: Long) = if (noUuids) null else "uuid-$id"
        override suspend fun titleOf(uuid: String) = books.find { "uuid-${it.id}" == uuid }?.title
        override suspend fun add(book: FeedBook): Long? {
            if (addFails) return null
            clubs.calls += "add ${book.title}"
            books += Book(id = 8, title = book.title, authors = book.authors, status = ReadingStatus.TO_READ)
            return 8
        }
    }

    private fun vm(library: ClubLibrary = Library()) = ClubViewModel(clubs, FakeSocial().services.friends, library, { emptyList() }, "me", 1)
    private fun opened(library: ClubLibrary = Library()) = vm(library).also { it.load() }
    private fun ClubViewModel.now() = state.value

    // ---- opening ----

    @Test
    fun savesMyLatestProgressFirst() = runTest {
        clubs = FakeClubs(club())
        assertEquals(club(), opened().now().club)
        assertEquals(listOf("sync", "page"), clubs.calls)
    }

    @Test
    fun doesNotWaitMoreThan5SecondsForThat() = runTest(mainDispatcher) {
        clubs = FakeClubs(club())
        val vm = opened(Library { awaitCancellation() })
        advanceTimeBy(4999)
        assertEquals(listOf("sync"), clubs.calls)
        assertTrue(vm.now().loading)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(club(), vm.now().club)
    }

    @Test
    fun opensAlsoWhenSavingFails() = runTest {
        clubs = FakeClubs(club())
        assertEquals(club(), opened(Library { error("no") }).now().club)
    }

    @Test
    fun linksMyCopyTheFirstTimeAndShowsThePageAfterIt() = runTest {
        val after = club(current(copy = "uuid-7"))
        clubs = FakeClubs(club(current(opened = false)), after)
        assertEquals(after, opened(Library(mine)).now().club)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "page"), clubs.calls)
    }

    /** The club's title may be another edition's, or in another language. */
    @Test
    fun findsMyCopyByItsIsbnWhateverItsTitle() = runTest {
        val current = current(opened = false).let { it.copy(book = it.book.copy(isbn = "9780099561545")) }
        clubs = FakeClubs(club(current))
        opened(Library(Book(id = 3, isbn = "9780099561545", title = "Um homem bom", authors = "J. Williams")))
        assertTrue("openBook 5 uuid-3" in clubs.calls)
    }

    /** Members see the progress of what is linked, so it is never another volume. */
    @Test
    fun findsTheRightCopyOfABookInVolumes() {
        fun found(title: String, vararg mine: String): Int? {
            val books = mine.mapIndexed { i, t -> Book(id = i.toLong(), title = t, authors = "John Williams") }
            return books.clubCopy(stoner.copy(title = title))?.id?.toInt()
        }
        assertNull(found("Dune: Part Two", "Dune: Part One"))
        assertEquals(1, found("Dune: Part Two", "Dune: Part One", "DUNE: part two"))
        assertEquals(0, found("Dune: a novel", "Dune"))
        assertEquals(0, found("Dune", "Dune: a novel"))
        assertEquals(1, found("Dune", "Dune: Part One", "Dune"))
        assertNull(found("Dune", "Dune: Part One", "Dune: Part Two"))
        // The website keeps an ISBN as it was typed.
        val typed = Book(id = 3, isbn = "1590171993", title = "Um homem bom")
        assertEquals(typed, listOf(mine, typed).clubCopy(stoner.copy(isbn = "9781590171998")))
    }

    @Test
    fun namesTheCopyThatIsLinked() = runTest {
        clubs = FakeClubs(club(current(copy = "uuid-7")), club(current(copy = "other")))
        val vm = opened(Library(mine.copy(title = "Stoner: a novel")))
        assertEquals("Stoner: a novel", vm.now().copyTitle)
        vm.load()
        assertNull(vm.now().copyTitle)
    }

    @Test
    fun opensTheBookWithoutACopyWhenMyLibraryHasNone() = runTest {
        clubs = FakeClubs(club(current(opened = false)), club(current()))
        assertNull(opened().now().club?.current?.copy)
        assertEquals(listOf("sync", "page", "openBook 5 null", "page"), clubs.calls)
    }

    @Test
    fun asksNothingMoreWhenItWasOpenedBeforeAndThereIsStillNoCopy() = runTest {
        clubs = FakeClubs(club(current()))
        opened()
        assertEquals(listOf("sync", "page"), clubs.calls)
    }

    @Test
    fun leavesALinkedCopyAloneAlsoOneThisDeviceDoesNotHaveYet() = runTest {
        clubs = FakeClubs(club(current(copy = "other")))
        opened(Library(mine))
        assertEquals(listOf("sync", "page"), clubs.calls)
    }

    @Test
    fun linksACopyThatTurnedUpLater() = runTest {
        clubs = FakeClubs(club(current()), club(current(copy = "uuid-7")))
        assertEquals("uuid-7", opened(Library(mine)).now().club?.current?.copy)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "page"), clubs.calls)
    }

    /** Also what happens when this device shows another library than the account's: the server doesn't know its books. */
    @Test
    fun opensWithoutTheCopyWhenTheServerDoesNotHaveItYet() = runTest {
        clubs = FakeClubs(club(current(opened = false)), club(current()))
        clubs.on["openBook"] = { if (!it.endsWith("null")) socialFailure(Kind.REJECTED) }
        assertEquals(true, opened(Library(mine)).now().club?.current?.opened)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "openBook 5 null", "page"), clubs.calls)
    }

    @Test
    fun saysAnyOtherFailureAndTriesAgain() = runTest {
        clubs = FakeClubs(club())
        clubs.on["page"] = { socialFailure(Kind.OFFLINE) }
        val vm = opened()
        assertEquals("You're offline", vm.now().error)
        assertFalse(vm.now().gone)
        clubs.on.clear()
        vm.load()
        assertEquals(club(), vm.now().club)
        assertNull(vm.now().error)
    }

    // ---- my copy ----

    @Test
    fun addsTheBookSavesItThenLinksIt() = runTest {
        clubs = FakeClubs(club(current()))
        val vm = opened()
        clubs.calls.clear()
        vm.addToLibrary()
        assertEquals(listOf("add Stoner", "sync", "openBook 5 uuid-8"), clubs.calls.take(3))
        assertNull(vm.now().copyProblem)
    }

    @Test
    fun linksAChosenCopyAfterSaving() = runTest {
        clubs = FakeClubs(club(current(copy = "uuid-7")))
        val vm = opened()
        clubs.calls.clear()
        vm.open(ClubSheet.ChooseCopy)
        vm.useCopy(3)
        assertEquals(listOf("sync", "openBook 5 uuid-3"), clubs.calls.take(2))
        assertNull(vm.now().sheet)
    }

    @Test
    fun saysWhenTheServerDoesNotHaveTheCopyYet() = runTest {
        clubs = FakeClubs(club(current()))
        val vm = opened()
        clubs.on["openBook"] = { socialFailure(Kind.REJECTED) }
        vm.addToLibrary()
        assertEquals("Your library isn't saved online yet. Try again in a moment.", vm.now().copyProblem)
        assertFalse(vm.now().gone)
        assertFalse(vm.now().busy)
    }

    @Test
    fun saysWhenTheBookCannotBeSaved() = runTest {
        clubs = FakeClubs(club(current()))
        val library = Library().apply { addFails = true }
        val vm = opened(library)
        vm.addToLibrary()
        assertEquals("Couldn't add the book. Try again.", vm.now().copyProblem)
    }

    @Test
    fun aCopyDeletedMeanwhileIsNotLinked() = runTest {
        clubs = FakeClubs(club(current(copy = "uuid-7")))
        val vm = opened(Library().apply { noUuids = true })
        clubs.calls.clear()
        vm.useCopy(3)
        assertEquals("Your library isn't saved online yet. Try again in a moment.", vm.now().copyProblem)
        assertTrue(clubs.calls.isEmpty())
    }

    // ---- actions ----

    @Test
    fun anActionShowsTheClubAfterItAndClosesItsSheet() = runTest {
        clubs = FakeClubs(club(), club(name = "Wednesday"))
        val vm = opened()
        vm.open(ClubSheet.Rename)
        vm.rename("Wednesday")
        assertEquals("Wednesday", vm.now().club?.name)
        assertNull(vm.now().sheet)
        assertTrue("rename Wednesday" in clubs.calls)
    }

    @Test
    fun aSecondTapWhileBusyDoesNothing() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        val gate = CompletableDeferred<Unit>()
        clubs.on["startBook"] = { gate.await() }
        vm.startBook(ClubPick.Suggested(6), LocalDate(2027, 1, 31))
        vm.startBook(ClubPick.Suggested(6), null)
        vm.rename("x")
        vm.load()
        assertTrue(vm.now().busy)
        gate.complete(Unit)
        assertFalse(vm.now().busy)
        assertEquals(listOf("startBook 6 2027-01-31"), clubs.calls.filter { it.startsWith("startBook") || it.startsWith("rename") })
    }

    @Test
    fun aFailureStaysInTheOpenSheet() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        vm.open(ClubSheet.Invite)
        clubs.on["invite"] = { socialFailure(Kind.TOO_MANY) }
        vm.invite(listOf("ana"))
        assertEquals("A club has at most 15 people, open invitations included.", vm.now().sheetProblem)
        assertEquals(ClubSheet.Invite, vm.now().sheet)
        clubs.on.clear()
        vm.invite(listOf("ana"))
        assertEquals("Invitation sent", vm.now().message)
        assertNull(vm.now().sheet)
    }

    @Test
    fun aFailureWithoutASheetIsSaidOnce() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        clubs.on["removeSuggestion"] = { socialFailure(Kind.OFFLINE) }
        vm.removeSuggestion(6)
        assertEquals("You're offline", vm.now().message)
        vm.dismissMessage()
        assertNull(vm.now().message)
    }

    @Test
    fun saysWhenASuggestionIsAlreadyThere() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        vm.open(ClubSheet.Suggest)
        clubs.suggested = false
        vm.suggest(stoner)
        assertEquals("It's already on the list", vm.now().sheetProblem)
        assertEquals(ClubSheet.Suggest, vm.now().sheet)
    }

    @Test
    fun showsTheListWithTheBookThatIsAlreadyThere() = runTest {
        clubs = FakeClubs(club(), club(name = "Wednesday"))
        val vm = opened()
        vm.open(ClubSheet.Suggest)
        clubs.suggested = false
        vm.suggest(stoner)
        assertEquals("Wednesday", vm.now().club?.name)
        assertEquals("It's already on the list", vm.now().sheetProblem)
    }

    @Test
    fun leavesTheClub() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        clubs.calls.clear()
        vm.leave()
        assertTrue(vm.now().left)
        // There is no page to ask for any more.
        assertEquals(listOf("leave"), clubs.calls)
    }

    // ---- changed by someone else ----

    @Test
    fun showsTheClubAsItIsNow() = runTest {
        clubs = FakeClubs(club(), club(name = "Wednesday"))
        val vm = opened()
        clubs.on["removeSuggestion"] = { socialFailure(Kind.NOT_AVAILABLE) }
        vm.removeSuggestion(7)
        assertEquals("Wednesday", vm.now().club?.name)
        assertEquals("The club changed. Here is how it is now.", vm.now().message)
        assertFalse(vm.now().gone)
    }

    @Test
    fun saysTheClubIsGoneOnlyWhenItIs() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        vm.open(ClubSheet.Finish)
        clubs.on["removeSuggestion"] = { socialFailure(Kind.NOT_AVAILABLE) }
        clubs.on["page"] = { socialFailure(Kind.NOT_AVAILABLE) }
        vm.removeSuggestion(7)
        assertTrue(vm.now().gone)
        assertEquals("This club isn't available.", vm.now().error)
        assertNull(vm.now().message)
        assertNull(vm.now().club)
        assertNull(vm.now().sheet)
    }
}
