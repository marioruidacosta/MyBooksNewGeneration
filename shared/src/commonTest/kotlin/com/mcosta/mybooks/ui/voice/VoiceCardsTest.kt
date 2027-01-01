package com.mcosta.mybooks.ui.voice

import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.physical.newBookcase
import com.mcosta.mybooks.ui.library.OutsideSearchState
import com.mcosta.mybooks.ui.library.OutsideSection
import com.mcosta.mybooks.ui.library.Section
import com.mcosta.mybooks.voice.Heard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class VoiceCardsTest {
    private val emma = Book(id = 1, title = "Emma", authors = "Jane Austen", status = ReadingStatus.READING, pageCount = 248, currentPage = 132, dateStarted = 1)
    private val piranesi = Book(id = 2, title = "Piranesi", authors = "Susanna Clarke", status = ReadingStatus.TO_READ, pageCount = 272)
    private val stoner = Book(id = 3, title = "Stoner", authors = "John Williams", status = ReadingStatus.READING, dateStarted = 2)
    private val solaris = Book(id = 4, title = "Solaris", authors = "Stanisław Lem", status = ReadingStatus.READ)

    private fun ask(command: Heard.Command, vararg books: Book, outside: OutsideSearchState = OutsideSearchState()) =
        assertIs<VoiceCard.Ask>(voiceCard(command, VoiceLibrary(books.toList()), outside = outside))
    private fun VoiceCard.Ask.act(label: String) = buttons.single { it.label == label }.act

    @Test
    fun aPageShowsWhatWouldChange() {
        val card = ask(Heard.Page(150, "Emma"), emma, piranesi)
        assertEquals("Page 132 to 150 of 248", card.line)
        assertEquals(VoiceAct.Update(emma, 150), card.act("Update"))
        assertEquals("To read to Reading, page 10 of 272", ask(Heard.Page(10, "Piranesi"), emma, piranesi).line)
        assertEquals("Page 9", ask(Heard.Page(9, null), stoner).line)
    }

    @Test
    fun withSeveralBooksBeingReadItAsksWhich() {
        val library = VoiceLibrary(listOf(emma, piranesi, stoner))
        val card = assertIs<VoiceCard.Pick>(voiceCard(Heard.Page(150, null), library))
        assertEquals("Which book are you on page 150 of?", card.title)
        assertEquals(listOf(stoner to "Reading", emma to "now 132"), card.books)
        assertEquals(emma, assertIs<VoiceCard.Ask>(voiceCard(Heard.Page(150, null), library, chosen = 1)).book)
    }

    @Test
    fun theBookBeingReadComesBeforeAnotherWithTheTitle() {
        assertEquals(emma, ask(Heard.Finished("Emma"), emma.copy(id = 9, status = ReadingStatus.READ), emma).book)
    }

    @Test
    fun aPageTheBookDoesntHaveIsRefusedAndTheLastOneFinishesIt() {
        val card = ask(Heard.Page(1050, "Emma"), emma)
        assertEquals("It has 248 pages.", card.line)
        assertEquals(listOf("Cancel", "Open the book"), card.buttons.map { it.label })
        assertEquals(VoiceAct.Finish(emma), ask(Heard.Page(248, "Emma"), emma).act("Mark as read"))
    }

    @Test
    fun aBookAlreadyReadHasNothingToChange() {
        assertEquals("Already in Read", ask(Heard.Finished("Solaris"), solaris).line)
    }

    @Test
    fun withNoBookItSaysSo() {
        assertEquals("You aren’t reading a book now", ask(Heard.Page(5, null), piranesi).title)
        val card = ask(Heard.Where("Dune"), emma)
        assertEquals("“Dune” isn’t in your library", card.title)
        assertEquals(VoiceAct.Search("Dune"), card.act("Search for it"))
    }

    @Test
    fun whereABookIs() {
        val case = newBookcase("White bookcase", "Hall", 1, 2)
        val shelf = case.columns[0].shelves[1]
        fun where(book: Book, ebooks: Set<Long> = emptySet()) =
            assertIs<VoiceCard.Ask>(voiceCard(Heard.Where(book.title), VoiceLibrary(listOf(book, stoner.copy(shelfId = shelf, shelfPosition = 1.0)), listOf(case), ebooks)))

        val placed = where(piranesi.copy(shelfId = shelf, shelfPosition = 2.0))
        assertEquals("Hall › White bookcase › Shelf A2", placed.line)
        assertEquals("2nd from the left", placed.more)
        assertEquals(VoiceAct.OpenShelf(shelf), placed.act("Show the shelf"))
        assertNull(where(piranesi.copy(shelfId = shelf)).more)
        assertEquals("No shelf chosen yet", where(piranesi).line)
        assertEquals("Lent to Carla", where(piranesi.copy(shelfId = shelf, lentTo = "Carla")).line)
        assertEquals("It’s an ebook", where(piranesi.copy(medium = BookMedium.EBOOK)).line)
        assertEquals("It’s an ebook", where(piranesi, ebooks = setOf(2)).line)
        assertEquals("You don’t have it yet: it’s in To buy", where(piranesi.copy(status = ReadingStatus.WISHLIST)).line)
    }

    private fun online(title: String, isbn: String? = null) = AuthorBook(title, "Frank Herbert", 1965, "Ace", isbn, null, null, null)
    private val add = Heard.Add("Dune", ReadingStatus.WISHLIST)

    @Test
    fun aBookToAddIsTheOneWithExactlyThatTitle() {
        val found = OutsideSearchState(shown = true, online = Section.Results(listOf(online("Dune Messiah"), online("Dune", "9780441013593"))))
        val card = ask(add, emma, outside = found)
        val act = assertIs<VoiceAct.Add>(card.act("Add"))
        assertEquals("Dune", act.book.title)
        assertEquals(ReadingStatus.WISHLIST, act.book.status)
        assertEquals(true, act.lookUp)
        assertEquals("To buy", card.line)
        assertEquals(VoiceAct.Search("Dune"), card.act("Another edition"))
    }

    @Test
    fun aBookAlreadyHereIsntAddedTwice() {
        val dune = Book(id = 7, title = "Dune", authors = "Frank Herbert", status = ReadingStatus.TO_READ)
        assertEquals("Already in To read", ask(add, dune).line)
        val other = dune.copy(title = "Duna", isbn = "9780441013593")
        val found = OutsideSearchState(shown = true, online = Section.Results(listOf(online("Dune", "9780441013593"))))
        assertEquals(other, ask(add, other, outside = found).book)
    }

    @Test
    fun theLookUpIsWaitedForAndCanFail() {
        assertEquals("Looking for “Dune”…", ask(add).title)
        assertEquals("Looking for “Dune”…", ask(add, outside = OutsideSearchState(shown = true, online = Section.Searching)).title)
        assertEquals(VoiceAct.Retry(OutsideSection.ONLINE), ask(add, outside = OutsideSearchState(shown = true, online = Section.Failed)).act("Try again"))
        assertEquals("No book found for “Dune”", ask(add, outside = OutsideSearchState(shown = true, online = Section.Empty)).title)
        // Too short to be looked for outside.
        assertEquals("No book found for “It”", ask(Heard.Add("It", ReadingStatus.TO_READ)).title)
    }

    @Test
    fun spokenWordsGoAfterWhatIsThere() {
        assertEquals("The end", joined("", "the end"))
        assertEquals("Slow start. The end", joined("Slow start.", "the end"))
        assertEquals("slow start the end", joined("slow start", "the end"))
        assertEquals("One\nThe end", joined("One\n", "the end"))
    }
}
