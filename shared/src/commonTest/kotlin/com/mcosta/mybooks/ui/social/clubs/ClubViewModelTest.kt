package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.share.ClubGone
import com.mcosta.mybooks.social.FakeClubs
import com.mcosta.mybooks.social.FakeSocial
import com.mcosta.mybooks.social.SocialException.Kind
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.Reading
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
import kotlin.time.Instant

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ClubViewModelTest : MainDispatcherTest() {
    private val stoner = FeedBook("club:5", null, "Stoner", "John Williams", null, pages = 288)
    private fun reading(opened: Boolean = true, copy: String? = null, id: Long = 5, book: FeedBook = stoner) =
        Reading(id, book, null, Instant.parse("2026-12-01T00:00:00Z"), opened, copy, excluded = false, shown = false, progress = emptyMap())
    private fun club(vararg readings: Reading, name: String = "Tuesday") = Club(1, name, false, emptyList(), readings.toList())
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

        override suspend fun books() = books.toList()
        override suspend fun uuidOf(id: Long) = if (noUuids) null else "uuid-$id"
        override suspend fun copyOf(uuid: String) = books.find { "uuid-${it.id}" == uuid }
        override suspend fun add(book: FeedBook, status: ReadingStatus): Long? {
            if (addFails) return null
            clubs.calls += "add ${book.title} $status"
            books += Book(id = 8, title = book.title, authors = book.authors, status = status)
            return 8
        }

        override suspend fun coverCopy(id: Long): String? {
            clubs.calls += "copy $id"
            return null
        }

        /** The books marked "Don't share" with a cover photo. */
        var heldBack = emptySet<Long>()
        var tidied: Pair<String, ClubGone>? = null
        override suspend fun holdsCoverBack(id: Long) = id in heldBack
        override suspend fun privateCoverCopy(id: Long, club: Long): String {
            clubs.calls += "private copy $id for $club"
            return "shared-covers/me/uuid-$id.jpg"
        }
        override suspend fun tidyCovers(account: String, gone: ClubGone) {
            tidied = account to gone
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
        val after = club(reading(copy = "uuid-7"))
        clubs = FakeClubs(club(reading(opened = false)), after)
        assertEquals(after, opened(Library(mine)).now().club)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "page"), clubs.calls)
    }

    /** The club's title may be another edition's, or in another language. */
    @Test
    fun findsMyCopyByItsIsbnWhateverItsTitle() = runTest {
        val current = reading(opened = false).let { it.copy(book = it.book.copy(isbn = "9780099561545")) }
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
        clubs = FakeClubs(club(reading(copy = "uuid-7")), club(reading(copy = "other")))
        val vm = opened(Library(mine.copy(title = "Stoner: a novel")))
        assertEquals("Stoner: a novel", vm.now().copies[5]?.title)
        vm.load()
        assertNull(vm.now().copies[5])
    }

    @Test
    fun opensTheBookWithoutACopyWhenMyLibraryHasNone() = runTest {
        clubs = FakeClubs(club(reading(opened = false)), club(reading()))
        assertNull(opened().now().club?.readings?.single()?.copy)
        assertEquals(listOf("sync", "page", "openBook 5 null", "page"), clubs.calls)
    }

    @Test
    fun asksNothingMoreWhenItWasOpenedBeforeAndThereIsStillNoCopy() = runTest {
        clubs = FakeClubs(club(reading()))
        opened()
        assertEquals(listOf("sync", "page"), clubs.calls)
    }

    @Test
    fun leavesALinkedCopyAloneAlsoOneThisDeviceDoesNotHaveYet() = runTest {
        clubs = FakeClubs(club(reading(copy = "other")))
        opened(Library(mine))
        assertEquals(listOf("sync", "page"), clubs.calls)
    }

    @Test
    fun linksACopyThatTurnedUpLater() = runTest {
        clubs = FakeClubs(club(reading()), club(reading(copy = "uuid-7")))
        assertEquals("uuid-7", opened(Library(mine)).now().club?.readings?.single()?.copy)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "page"), clubs.calls)
    }

    /** Also what happens when this device shows another library than the account's: the server doesn't know its books. */
    @Test
    fun opensWithoutTheCopyWhenTheServerDoesNotHaveItYet() = runTest {
        clubs = FakeClubs(club(reading(opened = false)), club(reading()))
        clubs.on["openBook"] = { if (!it.endsWith("null")) socialFailure(Kind.REJECTED) }
        assertEquals(true, opened(Library(mine)).now().club?.readings?.single()?.opened)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "openBook 5 null", "page"), clubs.calls)
    }

    @Test
    fun opensEveryBookThatNeedsItAndAsksForThePageOnceMore() = runTest {
        val emma = stoner.copy(title = "Emma")
        val dune = stoner.copy(title = "Dune")
        val after = club(reading(copy = "uuid-7"), reading(id = 6, book = emma))
        clubs = FakeClubs(
            club(
                reading(opened = false), reading(opened = false, id = 6, book = emma), reading(copy = "uuid-9", id = 7, book = dune), reading(id = 8, book = dune),
            ),
            after,
        )
        val vm = opened(Library(mine.copy(title = "Stoner"), Book(id = 9, title = "Dune: Part One", authors = "John Williams"), Book(id = 10, title = "Dune: Part Two", authors = "John Williams")))
        assertEquals(after, vm.now().club)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "openBook 6 null", "page"), clubs.calls)
    }

    /** The club is still there: only the book is not. */
    @Test
    fun asksForThePageAgainWhenABookWasPutOffJustNow() = runTest {
        clubs = FakeClubs(club(reading(opened = false)), club())
        clubs.on["openBook"] = { socialFailure(Kind.NOT_AVAILABLE) }
        val vm = opened(Library(mine))
        assertEquals(club(), vm.now().club)
        assertFalse(vm.now().gone)
        assertEquals(listOf("sync", "page", "openBook 5 uuid-7", "page"), clubs.calls)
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
        clubs = FakeClubs(club(reading()))
        val vm = opened()
        clubs.calls.clear()
        vm.addToLibrary(vm.now().club!!.readings.first())
        assertEquals(listOf("add Stoner TO_READ", "sync", "openBook 5 uuid-8"), clubs.calls.take(3))
        assertNull(vm.now().copyProblem?.text)
    }

    @Test
    fun linksAChosenCopyAfterSaving() = runTest {
        clubs = FakeClubs(club(reading(copy = "uuid-7")))
        val vm = opened()
        clubs.calls.clear()
        vm.open(ClubSheet.ChooseCopy(vm.now().club!!.readings.first()))
        vm.useCopy(vm.now().club!!.readings.first(), 3)
        assertEquals(listOf("sync", "openBook 5 uuid-3"), clubs.calls.take(2))
        assertNull(vm.now().sheet)
    }

    @Test
    fun saysWhenTheServerDoesNotHaveTheCopyYet() = runTest {
        clubs = FakeClubs(club(reading()))
        val vm = opened()
        clubs.on["openBook"] = { socialFailure(Kind.REJECTED) }
        vm.addToLibrary(vm.now().club!!.readings.first())
        assertEquals("Your library isn't saved online yet. Try again in a moment.", vm.now().copyProblem?.text)
        assertFalse(vm.now().gone)
        assertFalse(vm.now().busy)
    }

    @Test
    fun noLongerSaysSoOnceThePageShowsTheClubAgain() = runTest {
        clubs = FakeClubs(club(reading()))
        val vm = opened()
        clubs.on["openBook"] = { socialFailure(Kind.REJECTED) }
        vm.addToLibrary(vm.now().club!!.readings.first())
        clubs.on.clear()
        vm.load()
        assertNull(vm.now().copyProblem)
    }

    /** With several books, the problem belongs to one of them. */
    @Test
    fun saysWhichBookCouldNotBeLinked() = runTest {
        clubs = FakeClubs(club(reading(copy = "uuid-7"), reading(id = 6, book = stoner.copy(title = "Emma"))))
        val vm = opened()
        clubs.on["openBook"] = { socialFailure(Kind.REJECTED) }
        vm.addToLibrary(vm.now().club!!.readings[1])
        assertEquals(6, vm.now().copyProblem?.reading)
        assertEquals("openBook 6 uuid-8", clubs.calls.last())
    }

    @Test
    fun saysWhenTheBookCannotBeSaved() = runTest {
        clubs = FakeClubs(club(reading()))
        val library = Library().apply { addFails = true }
        val vm = opened(library)
        vm.addToLibrary(vm.now().club!!.readings.first())
        assertEquals("Couldn't add the book. Try again.", vm.now().copyProblem?.text)
    }

    @Test
    fun aCopyDeletedMeanwhileIsNotLinked() = runTest {
        clubs = FakeClubs(club(reading(copy = "uuid-7")))
        val vm = opened(Library().apply { noUuids = true })
        clubs.calls.clear()
        vm.useCopy(vm.now().club!!.readings.first(), 3)
        assertEquals("Your library isn't saved online yet. Try again in a moment.", vm.now().copyProblem?.text)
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
    fun editsTheReadingItIsAskedTo() = runTest {
        clubs = FakeClubs(club(reading(), reading(id = 6)))
        val vm = opened()
        clubs.calls.clear()
        vm.setFinish(6, LocalDate(2027, 1, 31))
        vm.showProgress(6, true)
        vm.readLater(6)
        vm.finishBook(5)
        assertEquals(listOf("setFinish 6 2027-01-31", "showProgress 6 true", "readLater 6", "finishBook 5"), clubs.calls.filter { ' ' in it && !it.startsWith("openBook") })
    }

    /** Another phone may have started the fifth book just now. */
    @Test
    fun saysWhyASixthBookCannotStart() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        vm.open(ClubSheet.Start(stoner, ClubPick.Suggested(6)))
        clubs.on["startBook"] = { socialFailure(Kind.TOO_MANY) }
        vm.startBook(ClubPick.Suggested(6), null)
        assertEquals("The club is reading five books, the most at a time. Finish one before starting another.", vm.now().sheetProblem)
    }

    /** The server leaves that reading as it is, its date too. */
    @Test
    fun saysWhenTheBookToStartIsAlreadyBeingRead() = runTest {
        clubs = FakeClubs(club(reading(copy = "uuid-7")))
        val vm = opened()
        val sheet = ClubSheet.Start(stoner, ClubPick.Other(stoner))
        vm.open(sheet)
        clubs.started = 5
        vm.startBook(sheet.pick, LocalDate(2027, 1, 31))
        assertEquals("The club is already reading this book. To change its date, use \"Edit reading\".", vm.now().sheetProblem)
        assertEquals(sheet, vm.now().sheet)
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
        vm.suggest(stoner, null)
        assertEquals("It's already on the list", vm.now().sheetProblem)
        assertEquals(ClubSheet.Suggest, vm.now().sheet)
    }

    /** Making a copy may wait for other uploads: only a photo is worth it. */
    @Test
    fun asksForASharedCopyOnlyOfAPhoto() = runTest {
        clubs = FakeClubs(club())
        val vm = opened()
        for (cover in listOf(null, "https://covers.example/s.jpg", "cover:s.jpg")) {
            vm.open(ClubSheet.Suggest)
            vm.suggest(stoner.copy(coverUrl = cover), 7)
        }
        assertEquals(1, clubs.calls.count { it == "copy 7" })
    }

    @Test
    fun showsTheListWithTheBookThatIsAlreadyThere() = runTest {
        clubs = FakeClubs(club(), club(name = "Wednesday"))
        val vm = opened()
        vm.open(ClubSheet.Suggest)
        clubs.suggested = false
        vm.suggest(stoner, null)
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

    /** A book opened while an earlier action was under way: neither its end nor its failure is about that sheet. */
    @Test
    fun leavesASheetOpenedMeanwhileAlone() = runTest {
        clubs = FakeClubs(voting())
        val vm = opened()
        for (fails in listOf(false, true)) {
            val gate = CompletableDeferred<Unit>()
            clubs.on["rename"] = { gate.await(); if (fails) socialFailure(Kind.OFFLINE) }
            vm.closeSheet()
            vm.rename("Wednesday")
            vm.open(ClubSheet.Details(6))
            gate.complete(Unit)
            assertEquals(ClubSheet.Details(6), vm.now().sheet)
            assertNull(vm.now().sheetProblem)
            assertEquals(if (fails) "You're offline" else null, vm.now().message)
        }
    }

    // ---- votes ----

    private val solaris = ClubSuggestion(6, stoner.copy(title = "Solaris"), null, likes = 3, dislikes = 1)
    private fun voting(suggestion: ClubSuggestion = solaris) = club().copy(suggestions = listOf(suggestion))
    private fun ClubViewModel.solaris() = now().club!!.suggestions.single()

    /** At once, without asking for the page again. */
    @Test
    fun takesMyVoteChangesItAndTakesItBack() = runTest {
        clubs = FakeClubs(voting())
        val vm = opened()
        clubs.calls.clear()
        vm.vote(vm.solaris(), true)
        assertEquals(solaris.copy(likes = 4, myVote = true), vm.solaris())
        vm.vote(vm.solaris(), false)
        assertEquals(solaris.copy(dislikes = 2, myVote = false), vm.solaris())
        vm.vote(vm.solaris(), null)
        assertEquals(solaris, vm.solaris())
        assertEquals(listOf("vote 6 true", "vote 6 false", "vote 6 null"), clubs.calls)
    }

    /** Each shows at once; they are sent one after the other. */
    @Test
    fun sendsTheLastOfSeveralQuickTapsOnEachBook() = runTest {
        val walden = solaris.copy(id = 7, book = stoner.copy(title = "Walden"))
        clubs = FakeClubs(club().copy(suggestions = listOf(solaris, walden)))
        val vm = opened()
        clubs.calls.clear()
        val gate = CompletableDeferred<Unit>()
        clubs.on["vote"] = { gate.await() }
        fun shown() = vm.now().club!!.suggestions
        vm.vote(shown()[0], true)
        vm.vote(shown()[0], false)
        vm.vote(shown()[1], true)
        assertEquals(listOf(solaris.withVote(false), walden.withVote(true)), shown())
        assertEquals(listOf("vote 6 true"), clubs.calls)
        gate.complete(Unit)
        assertEquals(listOf("vote 6 true", "vote 6 false", "vote 7 true"), clubs.calls)
        assertEquals(listOf(solaris.withVote(false), walden.withVote(true)), shown())
    }

    /** The server has the first of the two taps: that is what shows when the second can't be sent. */
    @Test
    fun goesBackToTheVoteTheServerHas() = runTest {
        clubs = FakeClubs(voting())
        val vm = opened()
        val gate = CompletableDeferred<Unit>()
        clubs.on["vote"] = { if (it == "vote 6 true") gate.await() else socialFailure(Kind.OFFLINE) }
        vm.vote(vm.solaris(), true)
        vm.vote(vm.solaris(), false)
        gate.complete(Unit)
        assertEquals(solaris.withVote(true), vm.solaris())
        assertEquals("You're offline", vm.now().message)
    }

    @Test
    fun putsMyVoteBackWhenItCouldNotBeSent() = runTest {
        clubs = FakeClubs(voting(solaris.copy(myVote = false)))
        val vm = opened()
        clubs.on["vote"] = { socialFailure(Kind.OFFLINE) }
        vm.vote(vm.solaris(), true)
        assertEquals(solaris.copy(myVote = false), vm.solaris())
        assertEquals("You're offline", vm.now().message)
        // Under an open sheet nobody would see it.
        vm.dismissMessage()
        vm.open(ClubSheet.Details(6))
        vm.vote(vm.solaris(), true)
        assertEquals("You're offline", vm.now().sheetProblem)
        assertNull(vm.now().message)
        clubs.on.clear()
        vm.vote(vm.solaris(), true)
        assertNull(vm.now().sheetProblem)
    }

    @Test
    fun showsTheClubAsItIsWhenTheBookVotedOnIsGone() = runTest {
        clubs = FakeClubs(voting(), club(name = "Wednesday"))
        val vm = opened()
        vm.open(ClubSheet.Details(6))
        clubs.on["vote"] = { socialFailure(Kind.NOT_AVAILABLE) }
        vm.vote(vm.solaris(), true)
        assertEquals("Wednesday", vm.now().club?.name)
        assertEquals("The club changed. Here is how it is now.", vm.now().message)
        assertNull(vm.now().sheet)
    }

    /** A page asked for before my vote would show the club without it. */
    @Test
    fun aPageAskedForBeforeMyVoteIsAskedForAgain() = runTest {
        clubs = FakeClubs(voting(), voting(solaris.withVote(true)))
        val vm = opened()
        val gate = CompletableDeferred<Unit>()
        clubs.on["page"] = { gate.await() }
        vm.load()
        clubs.on.clear()
        vm.vote(vm.solaris(), true)
        gate.complete(Unit)
        assertEquals(true, vm.solaris().myVote)
        assertEquals(listOf("page", "vote 6 true", "sync", "page"), clubs.calls.takeLast(4))
        assertFalse(vm.now().loading)
    }

    // ---- a book's details ----

    @Test
    fun addsASuggestedBookToMyLibraryAndStaysOnItsDetails() = runTest {
        clubs = FakeClubs(voting())
        val vm = opened()
        assertNull(vm.now().copyOf(6))
        vm.open(ClubSheet.Details(6))
        vm.addBook(6, ReadingStatus.WISHLIST)
        assertTrue("add Solaris WISHLIST" in clubs.calls)
        assertEquals(ReadingStatus.WISHLIST, vm.now().copyOf(6)?.status)
        assertEquals(ClubSheet.Details(6), vm.now().sheet)
        assertFalse(vm.now().busy)
    }

    @Test
    fun linksABookBeingReadThatIAddFromItsDetails() = runTest {
        clubs = FakeClubs(club(reading()), club(reading()), club(reading(copy = "uuid-8")))
        val vm = opened()
        clubs.calls.clear()
        vm.open(ClubSheet.Details(5))
        vm.addBook(5, ReadingStatus.TO_READ)
        assertEquals(listOf("add Stoner TO_READ", "sync", "page", "openBook 5 uuid-8", "page"), clubs.calls)
        assertEquals(8, vm.now().copyOf(5)?.id)
    }

    @Test
    fun saysInTheDetailsWhenTheBookCannotBeSaved() = runTest {
        clubs = FakeClubs(voting())
        val vm = opened(Library().apply { addFails = true })
        vm.open(ClubSheet.Details(6))
        vm.addBook(6, ReadingStatus.TO_READ)
        assertEquals("Couldn't add the book. Try again.", vm.now().sheetProblem)
        assertEquals(ClubSheet.Details(6), vm.now().sheet)
    }

    /** The copy the club reads my progress from may have another title; the others are found by theirs. */
    @Test
    fun knowsWhichOfItsBooksAreInMyLibrary() = runTest {
        val earlier = EarlierBook(9, stoner.copy(title = "Emma"), Instant.parse("2026-11-01T00:00:00Z"))
        clubs = FakeClubs(voting().copy(readings = listOf(reading(copy = "uuid-7")), earlier = listOf(earlier)))
        val vm = opened(Library(mine.copy(title = "Um homem bom"), Book(id = 4, title = "Emma", authors = "John Williams", status = ReadingStatus.READ)))
        assertEquals(7, vm.now().copyOf(5)?.id)
        assertEquals(4, vm.now().copyOf(9)?.id)
        assertNull(vm.now().copyOf(6))
        assertNull(vm.now().copyOf(99))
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
        vm.open(ClubSheet.Finish(reading()))
        clubs.on["removeSuggestion"] = { socialFailure(Kind.NOT_AVAILABLE) }
        clubs.on["page"] = { socialFailure(Kind.NOT_AVAILABLE) }
        vm.removeSuggestion(7)
        assertTrue(vm.now().gone)
        assertEquals("This club isn't available.", vm.now().error)
        assertNull(vm.now().message)
        assertNull(vm.now().club)
        assertNull(vm.now().sheet)
    }

    // ---- the cover of a "Don't share" book ----

    private val photo = stoner.copy(coverUrl = "file:photo")
    private fun held(what: ClubSheet): ClubViewModel {
        clubs = FakeClubs(club())
        return opened(Library(mine).apply { heldBack = setOf(7) }).also { it.open(what) }
    }

    @Test
    fun suggestingABookNotSharedAsksAboutItsCoverFirst() = runTest {
        val vm = held(ClubSheet.Suggest)
        vm.pickToSuggest(photo, 7)
        assertEquals(ClubSheet.SuggestPrivate(photo, 7), vm.now().sheet)
        assertTrue(clubs.calls.none { "suggest" in it })
        vm.suggest(photo, 7, showCover = true)
        assertTrue("private copy 7 for 1" in clubs.calls)
        assertNull(vm.now().sheet)
    }

    @Test
    fun itGoesWithoutItsCoverWhenISaySo() = runTest {
        val vm = held(ClubSheet.Suggest)
        vm.suggest(photo, 7, showCover = false)
        assertTrue(clubs.calls.none { "copy" in it })
    }

    @Test
    fun anyOtherBookIsSuggestedAtOnce() = runTest {
        val vm = held(ClubSheet.Suggest)
        vm.pickToSuggest(photo, 9)
        assertTrue("copy 9" in clubs.calls)
        assertNull(vm.now().sheet)
    }

    @Test
    fun startingABookNotSharedAsksToo() = runTest {
        val vm = held(ClubSheet.ChooseBook)
        vm.pickToStart(photo, 7)
        val pick = ClubPick.Other(photo)
        assertEquals(ClubSheet.Start(photo, pick, 7, asksCover = true), vm.now().sheet)
        vm.startBook(pick, null, 7, showCover = true)
        assertTrue("private copy 7 for 1" in clubs.calls)
        vm.open(ClubSheet.ChooseBook)
        vm.pickToStart(photo, 9)
        assertEquals(ClubSheet.Start(photo, pick, 9), vm.now().sheet)
    }

    @Test
    fun thePageSaysWhichCoversTheClubNoLongerHas() = runTest {
        val cover = "https://x.example/storage/v1/object/public/shared-covers/me/uuid-7.jpg"
        clubs = FakeClubs(club(reading(book = stoner.copy(coverUrl = cover))))
        val library = Library(mine)
        opened(library)
        val (account, gone) = library.tidied!!
        assertEquals("me", account)
        assertTrue(!gone(1, "uuid-7"))
        assertTrue(gone(1, "uuid-8"))
        // What another club has isn't known here.
        assertTrue(!gone(2, "uuid-8"))
    }
}
