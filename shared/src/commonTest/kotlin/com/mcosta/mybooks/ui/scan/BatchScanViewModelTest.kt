package com.mcosta.mybooks.ui.scan

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BatchScanViewModelTest : MainDispatcherTest() {
    private val dune = "9780441013593"
    private val duneAgain = "9780450011849"
    private val emma = "9780141439587"
    private val unknown = "9789720000000"
    private val offline = "9789720046857"
    private var online = false
    private val repo = BookRepository(FakeBookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = when (isbn) {
            dune -> LookupResult.Found(Book(title = "Dune", authors = "Frank Herbert", coverUrl = "https://c/dune.jpg"))
            duneAgain -> LookupResult.Found(Book(title = "Dune", authors = "Frank Herbert"))
            emma -> LookupResult.Found(Book(title = "Emma", authors = "Jane Austen"))
            offline -> if (online) LookupResult.Found(Book(title = "Solaris", authors = "Stanisław Lem")) else LookupResult.Error(RuntimeException("offline"))
            else -> LookupResult.NotFound
        }
    })

    private fun result(vm: BatchScanViewModel, isbn: String) = vm.state.value.items.first { it.isbn == isbn }.result

    @Test
    fun aFoundBookWaitsForAddAndIsNeverAddedByItself() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        assertEquals("Dune", assertIs<ScanResult.Found>(result(vm, dune)).book.title)
        assertNull(repo.findByIsbn(dune))
        assertEquals(0, vm.state.value.added)
        vm.confirm(dune)
        assertIs<ScanResult.Added>(result(vm, dune))
        assertEquals("Dune", repo.findByIsbn(dune)!!.title)
    }

    @Test
    fun confirmPutsTheBookOnTheShelfChosenForIt() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        vm.confirm(dune, ReadingStatus.WISHLIST)
        assertEquals(ReadingStatus.WISHLIST, repo.findByIsbn(dune)!!.status)
        vm.scanned(emma)
        vm.confirm(emma, ReadingStatus.WISHLIST)
        assertEquals(ReadingStatus.WISHLIST, repo.findByIsbn(emma)!!.status)
    }

    @Test
    fun aPileAddsEveryNewBookAtOnceAndUndoTakesItOut() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.setPile(ReadingStatus.READ)
        vm.scanned(dune)
        assertIs<ScanResult.Added>(result(vm, dune))
        assertEquals(ReadingStatus.READ, repo.findByIsbn(dune)!!.status)
        assertNull(repo.findByIsbn(dune)!!.dateRead)
        assertEquals(1, vm.state.value.addedAsPile)
        vm.undo(dune)
        assertNull(repo.findByIsbn(dune))
        assertEquals(0, vm.state.value.addedAsPile)
        // Scanned again after Undo, it is added again.
        assertTrue(vm.scanned(dune))
        assertIs<ScanResult.Added>(result(vm, dune))
        // Another pile counts its own.
        vm.setPile(ReadingStatus.WISHLIST)
        assertEquals(0, vm.state.value.addedAsPile)
    }

    @Test
    fun aPileLeavesTheBooksOfTheLibraryAsTheyAre() = runTest {
        repo.save(Book(title = "Dune", isbn = dune, status = ReadingStatus.WISHLIST))
        val vm = BatchScanViewModel(repo)
        vm.setPile(ReadingStatus.READ)
        vm.scanned(dune)
        assertIs<ScanResult.AlreadyHave>(result(vm, dune))
        assertEquals(ReadingStatus.WISHLIST, repo.observeBooks(null, "").first().single().status)
    }

    @Test
    fun theSameBookInTwoEditionsIsAddedOnceByAPile() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.setPile(ReadingStatus.TO_READ)
        vm.scanned(dune)
        vm.scanned(duneAgain)
        assertIs<ScanResult.Added>(result(vm, dune))
        assertIs<ScanResult.AlreadyHave>(result(vm, duneAgain))
        assertEquals(1, repo.observeBooks(null, "").first().size)
    }

    @Test
    fun aBookAlreadyWaitingKeepsWaitingWhenAPileIsChosen() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        vm.setPile(ReadingStatus.READ)
        assertIs<ScanResult.Found>(result(vm, dune))
        vm.setPile(null)
        vm.scanned(emma)
        assertIs<ScanResult.Found>(result(vm, emma))
        assertEquals(0, repo.observeBooks(null, "").first().size)
    }

    @Test
    fun skipLeavesTheBookOut() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        vm.skip(dune)
        assertEquals(ScanResult.Skipped, result(vm, dune))
        vm.confirm(dune)
        assertNull(repo.findByIsbn(dune))
        vm.scanned(emma)
        vm.skip(emma)
        assertEquals(ScanResult.Skipped, result(vm, emma))
        assertNull(repo.findByIsbn(emma))
    }

    @Test
    fun aBookSkippedOrUndoneIsOfferedAgainWhenScannedAgain() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        vm.skip(dune)
        vm.scanned(emma)
        assertTrue(vm.scanned(dune))
        assertIs<ScanResult.Found>(result(vm, dune))
        // Listed once, as the newest scan.
        assertEquals(listOf(dune, emma), vm.state.value.items.map { it.isbn })
        vm.confirm(dune)
        vm.undo(dune)
        assertIs<ScanResult.Undone>(result(vm, dune))
        assertTrue(vm.scanned(dune))
        assertIs<ScanResult.Found>(result(vm, dune))
        // One still waiting for its answer is not looked up again.
        assertEquals(false, vm.scanned(dune))
    }

    @Test
    fun eachScanIsAddedToTheChosenShelfNewestFirst() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        vm.confirm(dune)
        vm.scanned(emma)
        vm.confirm(emma, ReadingStatus.WISHLIST)
        assertEquals(listOf(emma, dune), vm.state.value.items.map { it.isbn })
        assertEquals(ReadingStatus.TO_READ, repo.findByIsbn(dune)!!.status)
        assertEquals(ReadingStatus.WISHLIST, repo.findByIsbn(emma)!!.status)
        assertEquals("https://c/dune.jpg", repo.findByIsbn(dune)!!.coverUrl)
        assertEquals(2, vm.state.value.added)
    }

    @Test
    fun aBookAlreadyInTheLibraryIsNotAddedAgain() = runTest {
        repo.save(Book(title = "Dune", isbn = dune, status = ReadingStatus.READ))
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        val r = assertIs<ScanResult.AlreadyHave>(result(vm, dune))
        assertEquals(ReadingStatus.READ, r.book.status)
        assertEquals(1, repo.observeBooks(null, "").first().size)
    }

    @Test
    fun scanningTheSameBarcodeTwiceIsIgnored() = runTest {
        val vm = BatchScanViewModel(repo)
        assertTrue(vm.scanned(dune))
        assertFalse(vm.scanned(dune))
        assertEquals(1, vm.state.value.items.size)
    }

    @Test
    fun undoTakesTheBookBackOut() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        vm.confirm(dune)
        vm.undo(dune)
        assertIs<ScanResult.Undone>(result(vm, dune))
        assertNull(repo.findByIsbn(dune))
        assertEquals(0, vm.state.value.added)
    }

    @Test
    fun unknownBooksCanBeAddedByHandAndOfflineOnesRetried() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(unknown)
        vm.scanned(offline)
        assertEquals(ScanResult.NotFound, result(vm, unknown))
        assertIs<ScanResult.Failed>(result(vm, offline))
        assertNull(repo.findByIsbn(offline))
        online = true
        vm.retry(offline)
        assertEquals("Solaris", assertIs<ScanResult.Found>(result(vm, offline)).book.title)
    }

    @Test
    fun anotherEditionOfABookYouOwnSaysSo() = runTest {
        // Another ISBN, a subtitle and other case: the same title by the same first author.
        repo.save(Book(title = "DUNE: a novel", authors = "Frank Herbert, A Translator", isbn = "9780340960196", status = ReadingStatus.READ))
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        assertEquals("9780340960196", assertIs<ScanResult.AlreadyHave>(result(vm, dune)).book.isbn)
        assertEquals(1, repo.observeBooks(null, "").first().size)
    }

    @Test
    fun theSameTitleByAnotherAuthorIsNotYourBook() = runTest {
        repo.save(Book(title = "Dune", authors = "Someone Else"))
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        assertIs<ScanResult.Found>(result(vm, dune))
    }

    @Test
    fun ofTwoEditionsWaitingOnlyTheFirstChosenIsAdded() = runTest {
        val vm = BatchScanViewModel(repo)
        vm.scanned(dune)
        vm.scanned(duneAgain)
        vm.confirm(dune)
        vm.confirm(duneAgain)
        assertIs<ScanResult.Added>(result(vm, dune))
        assertEquals(dune, assertIs<ScanResult.AlreadyHave>(result(vm, duneAgain)).book.isbn)
        assertEquals(1, repo.observeBooks(null, "").first().size)
    }

    private val photo = byteArrayOf(1, 2, 3)
    private val savedPhotos = mutableListOf<ByteArray>()
    private fun withPhotos(shelf: String? = null) =
        BatchScanViewModel(repo, shelf, savePhoto = { savedPhotos += it; "cover:p${savedPhotos.size}.jpg" })

    @Test
    fun addFromCoverSavesWithThePhotoAsCover() = runTest {
        val vm = withPhotos()
        val key = vm.addFromCover("O Primo Basílio", "Eça de Queirós", photo)
        val book = assertIs<ScanResult.CoverAdded>(result(vm, key)).book
        assertEquals("O Primo Basílio", book.title)
        assertEquals("Eça de Queirós", book.authors)
        assertNull(book.isbn)
        assertEquals("cover:p1.jpg", book.coverUrl)
        assertEquals(ReadingStatus.TO_READ, book.status)
        assertTrue(savedPhotos.single().contentEquals(photo))
        // Undo takes it back out, as for a scanned book.
        vm.undo(key)
        assertIs<ScanResult.Undone>(result(vm, key))
        assertNull(repo.getBook(book.id))
    }

    @Test
    fun aBookFromItsCoverGoesToTheShelfChosenForIt() = runTest {
        val vm = withPhotos()
        val key = vm.addFromCover("O Primo Basílio", "Eça de Queirós", photo, ReadingStatus.WISHLIST)
        assertEquals(ReadingStatus.WISHLIST, assertIs<ScanResult.CoverAdded>(result(vm, key)).book.status)
    }

    @Test
    fun addFromCoverOfABookYouOwnSaysSo() = runTest {
        repo.save(Book(title = "O primo Basílio: episódio doméstico", authors = "Eça de Queirós, Outro", status = ReadingStatus.READ))
        val vm = withPhotos()
        val key = vm.addFromCover("O Primo Basilio", "Eça de Queirós", photo)
        assertEquals(ReadingStatus.READ, assertIs<ScanResult.AlreadyHave>(result(vm, key)).book.status)
        assertEquals(1, repo.observeBooks(null, "").first().size)
        assertTrue(savedPhotos.isEmpty())
    }

    private fun catalogue(vararg books: AuthorBook) = BatchScanViewModel(
        repo, savePhoto = { savedPhotos += it; "cover:p${savedPhotos.size}.jpg" }, search = { books.toList() },
    )

    private fun edition(title: String, authors: String) =
        AuthorBook(title, authors, year = 1878, publisher = "Livros do Brasil", isbn = "9780141439587", coverUrl = "https://c/x.jpg", description = null, pageCount = 400)

    @Test
    fun useDetailsFillsPublisherYearAndIsbnKeepingThePhoto() = runTest {
        val vm = catalogue(edition("O Primo Basílio: episódio doméstico", "Eça de Queirós"))
        val key = vm.addFromCover("O Primo Basílio", "Eça de Queirós", photo)
        val offered = assertIs<ScanResult.CoverAdded>(result(vm, key))
        assertEquals("Livros do Brasil", offered.match?.publisher)
        // Ignoring it changes nothing.
        assertNull(repo.getBook(offered.book.id)!!.publisher)
        vm.useDetails(key)
        val book = repo.getBook(offered.book.id)!!
        assertEquals("Livros do Brasil", book.publisher)
        assertEquals(1878, book.publishedYear)
        assertEquals("9780141439587", book.isbn)
        assertEquals("cover:p1.jpg", book.coverUrl)
        assertNull(assertIs<ScanResult.CoverAdded>(result(vm, key)).match)
    }

    @Test
    fun aCatalogueBookByAnotherAuthorIsNotOffered() = runTest {
        val vm = catalogue(edition("O Primo Basílio", "Outra Pessoa"))
        val key = vm.addFromCover("O Primo Basílio", "Eça de Queirós", photo)
        assertNull(assertIs<ScanResult.CoverAdded>(result(vm, key)).match)
    }

    @Test
    fun addFromCoverOntoAShelfPlacesItAtTheEnd() = runTest {
        val vm = withPhotos("s1")
        vm.scanned(dune)
        vm.confirm(dune)
        val key = vm.addFromCover("O Primo Basílio", "Eça de Queirós", photo)
        val book = assertIs<ScanResult.CoverAdded>(result(vm, key)).book
        assertEquals("s1", book.shelfId)
        assertTrue(book.shelfPosition!! > repo.findByIsbn(dune)!!.shelfPosition!!)
    }
}
