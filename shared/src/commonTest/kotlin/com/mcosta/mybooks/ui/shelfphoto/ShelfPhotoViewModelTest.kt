package com.mcosta.mybooks.ui.shelfphoto

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.shelfphoto.Spine
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.platform.SpineReader
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ShelfPhotoViewModelTest : MainDispatcherTest() {
    private val repo = BookRepository(FakeBookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })

    private fun hit(title: String, authors: String, isbn: String? = null) = AuthorBook(title, authors, 1995, "Caminho", isbn, null, null, 300)

    private val catalogue = listOf(
        hit("Middlemarch", "George Eliot", "9780141439549"),
        hit("Solaris", "Stanisław Lem"),
        // A catalogue ISBN with a wrong check digit: the book is still added, without it.
        hit("Ensaio sobre a Cegueira", "José Saramago", "9789722021571"),
    )
    private val asked = mutableListOf<String>()

    /** A catalogue that finds a book when the query has its title's first word; the matching does the rest. */
    private suspend fun search(query: String): List<AuthorBook> {
        asked += query
        return catalogue.filter { b -> query.contains(b.title.substringBefore(' '), ignoreCase = true) } + hit("Something Else", "Nobody")
    }

    /** Middlemarch, Solaris, a publisher's logo and Blindness, left to right; each read twice (the second upside down). */
    private val shelf = SpineReader {
        listOf(
            Spine("Middlemarch GEORGE ELIOT", 10, 60), Spine("tolia egroeg", 12, 58),
            Spine("SOLARIS LEM", 70, 90),
            Spine("CAMINHO 1995", 100, 120), Spine("ohnimac", 101, 119),
            Spine("Ensaio sobre a Cegueira SARAMAGO", 130, 180),
        )
    }

    private fun vm(reader: SpineReader = shelf, shelfId: String? = null, search: suspend (String) -> List<AuthorBook> = ::search) =
        ShelfPhotoViewModel(repo, search, reader, shelfId)

    @Test
    fun aBookAlreadyInTheLibraryIsYourCopyNotACatalogueEdition() = runTest {
        // The catalogues know other editions (another publisher, a translation); the shelf holds the one in the library.
        repo.save(Book(title = "Solaris", authors = "Stanisław Lem", publisher = "Antígona", status = ReadingStatus.READ))
        val vm = vm()
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()

        val solaris = vm.state.value.rows.first { it.book.title == "Solaris" }
        assertEquals("Antígona", solaris.owned?.publisher)
        assertEquals("Antígona", solaris.book.publisher)
        // Recognised in the library: the catalogues weren't asked about that spine.
        assertEquals(false, asked.any { it.contains("SOLARIS", ignoreCase = true) })
    }

    @Test
    fun ofTheCatalogueEditionsTheOneWhosePublisherIsOnTheSpineIsChosen() = runTest {
        val editions = listOf(
            AuthorBook("Middlemarch", "George Eliot", 2003, "Penguin Classics", "9780141439549", null, null, 880),
            AuthorBook("Middlemarch", "George Eliot", 2019, "Relógio D'Água", null, null, null, 912),
        )
        val vm = vm(reader = { listOf(Spine("MIDDLEMARCH George Eliot RELÓGIO D'ÁGUA", 10, 60)) }, search = { editions })
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        assertEquals("Relógio D'Água", vm.state.value.rows.single().book.publisher)
    }

    @Test
    fun eachSpineIsMatchedAndTheChosenBooksAreAdded() = runTest {
        repo.save(Book(title = "Solaris", authors = "Stanisław Lem", status = ReadingStatus.READ))
        val vm = vm()
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()

        val rows = vm.state.value.rows
        assertEquals(ShelfPhotoStage.Review, vm.state.value.stage)
        assertEquals(listOf("Middlemarch", "Solaris", "Ensaio sobre a Cegueira"), rows.map { it.book.title })
        assertEquals(listOf(true, false, true), rows.map { it.selected })
        assertEquals("Solaris", rows.first { it.book.title == "Solaris" }.owned?.title)
        assertEquals(1, vm.state.value.notRecognised)

        vm.setStatus(ReadingStatus.WISHLIST)
        vm.add()
        advanceUntilIdle()

        assertEquals(ShelfPhotoStage.Done(added = 2, placed = 0), vm.state.value.stage)
        val library = repo.observeBooks(null, "").first()
        assertEquals(3, library.size)
        val middlemarch = library.first { it.title == "Middlemarch" }
        assertEquals(ReadingStatus.WISHLIST, middlemarch.status)
        assertEquals("George Eliot", middlemarch.authors)
        assertEquals("9780141439549", middlemarch.isbn)
        assertEquals(300, middlemarch.pageCount)
    }

    @Test
    fun fromAShelfTheBooksGoOnItLeftToRightWithTheOnesAlreadyOwned() = runTest {
        repo.save(Book(title = "Solaris", authors = "Stanisław Lem", status = ReadingStatus.READ))
        val vm = vm(shelfId = "s1")
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        // An owned book not yet on this shelf is moved onto it, so it starts ticked.
        assertEquals(listOf(true, true, true), vm.state.value.rows.map { it.selected })

        vm.add()
        advanceUntilIdle()

        assertEquals(ShelfPhotoStage.Done(added = 2, placed = 3), vm.state.value.stage)
        val onShelf = repo.observeBooks(null, "").first().filter { it.shelfId == "s1" }.sortedBy { it.shelfPosition }
        assertEquals(listOf("Middlemarch", "Solaris", "Ensaio sobre a Cegueira"), onShelf.map { it.title })
        assertEquals(ReadingStatus.READ, onShelf[1].status)
    }

    @Test
    fun aBookAlreadyOnThisShelfIsLeftAlone() = runTest {
        repo.save(Book(title = "Solaris", authors = "Stanisław Lem", shelfId = "s1", shelfPosition = 1.0))
        val vm = vm(shelfId = "s1")
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        val solaris = vm.state.value.rows.first { it.book.title == "Solaris" }
        assertEquals(false, solaris.selected)
        vm.toggle(vm.state.value.rows.indexOf(solaris))
        assertEquals(false, vm.state.value.rows.first { it.book.title == "Solaris" }.selected)
    }

    @Test
    fun aBookCanBeLeftOut() = runTest {
        val vm = vm()
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        vm.toggle(vm.state.value.rows.indexOfFirst { it.book.title == "Middlemarch" })
        vm.add()
        advanceUntilIdle()
        assertEquals(listOf("Ensaio sobre a Cegueira", "Solaris"), repo.observeBooks(null, "").first().map { it.title }.sorted())
    }

    @Test
    fun theSameBookOnTwoSpinesIsListedOnce() = runTest {
        val vm = vm(reader = { listOf(Spine("Middlemarch George Eliot", 10, 60), Spine("MIDDLEMARCH ELIOT", 70, 120)) })
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        assertEquals(listOf("Middlemarch"), vm.state.value.rows.map { it.book.title })
    }

    @Test
    fun aPhotoWithNoReadableSpinesSaysSo() = runTest {
        val vm = vm(reader = { emptyList() })
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        assertEquals(ShelfPhotoStage.NothingRead, vm.state.value.stage)
    }

    @Test
    fun aPhotoThatCannotBeReadSaysWhatToDo() = runTest {
        val vm = vm(reader = { throw IllegalStateException("MlKitException: 13") })
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        assertEquals("Couldn't read the photo. Take another one.", assertIs<ShelfPhotoStage.Failed>(vm.state.value.stage).message)
    }

    @Test
    fun noConnectionSaysSoInsteadOfFindingNothing() = runTest {
        val vm = vm(search = { throw RuntimeException("offline") })
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        assertIs<ShelfPhotoStage.Failed>(vm.state.value.stage)
        assertEquals(0, repo.observeBooks(null, "").first().size)
    }

    @Test
    fun anEbookOfYoursIsNotPutOnTheShelf() = runTest {
        val id = (repo.save(Book(title = "Solaris", authors = "Stanisław Lem", medium = BookMedium.EBOOK)) as SaveResult.Saved).id
        val vm = vm(shelfId = "s1")
        vm.photo(byteArrayOf(1))
        advanceUntilIdle()
        val row = vm.state.value.rows.first { it.book.title == "Solaris" }
        assertTrue(row.ebook)
        assertFalse(row.canSelect || row.selected)
        vm.add()
        advanceUntilIdle()
        assertEquals(null, repo.getBook(id)!!.shelfId)
    }
}
