@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.mcosta.mybooks.ui.detail

import com.mcosta.mybooks.data.FakeBookmarkDao
import com.mcosta.mybooks.data.FakeEbookDao
import com.mcosta.mybooks.data.covers.CoverSuggestion
import com.mcosta.mybooks.data.covers.CoverSuggestions
import com.mcosta.mybooks.data.db.BookmarkEntity
import com.mcosta.mybooks.data.db.EbookEntity
import com.mcosta.mybooks.data.ebooks.EbookFiles
import com.mcosta.mybooks.data.ebooks.EbookRepository
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.EbookFormat
import kotlinx.coroutines.test.runCurrent
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.FakeShareStateDao
import com.mcosta.mybooks.share.ShareTracker
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.UpNext
import com.mcosta.mybooks.data.authors.AuthorInfo
import com.mcosta.mybooks.data.books.BookFacts
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.reflect.KClass

class BookDetailViewModelTest : MainDispatcherTest() {
    private val dao = FakeBookDao()
    private val repo = BookRepository(dao, object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    }, clock = { 5000L })

    private suspend fun newBook(notes: String = "") =
        (repo.save(Book(title = "Dune", notes = notes)) as SaveResult.Saved).id

    /** Creates the ViewModel inside a store so the test can clear it like navigation does. */
    private fun TestScope.inStore(id: Long, saveScope: CoroutineScope = backgroundScope): Pair<BookDetailViewModel, ViewModelStore> {
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T =
                BookDetailViewModel(repo, id, saveScope) as T
        }
        return ViewModelProvider.create(store, factory)[BookDetailViewModel::class] to store
    }

    @Test
    fun loadsBookAndNotesDraft() = runTest {
        val id = newBook(notes = "first thoughts")
        val (vm, _) = inStore(id)
        assertEquals("Dune", vm.book.value?.title)
        assertEquals("first thoughts", vm.notesDraft.value)
    }

    @Test
    fun aStatusChangeOffersItsUndoAndTheSameStatusNone() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READING, dateStarted = 100, currentPage = 40, progressPercent = 20)) as SaveResult.Saved).id
        val before = repo.getBook(id)
        val (vm, _) = inStore(id)
        var undo: (() -> Unit)? = null
        vm.setStatus(ReadingStatus.READING) { undo = it }
        assertNull(undo)
        vm.editNotes("The worms.")
        vm.setStatus(ReadingStatus.TO_READ) { undo = it }
        assertNull(repo.getBook(id)!!.currentPage)
        assertNotNull(undo)()
        assertEquals(before!!.copy(notes = "The worms."), repo.getBook(id))
    }

    @Test
    fun setStatusReadSetsDateRead() = runTest {
        val id = newBook()
        val (vm, _) = inStore(id)
        vm.setStatus(ReadingStatus.READ)
        assertEquals(ReadingStatus.READ, vm.book.value?.status)
        assertEquals(5000L, vm.book.value?.dateRead)
    }

    @Test
    fun aBookInToReadJoinsUpNextAndLeavesIt() = runTest {
        val upNext = UpNext(null, dao.observeToRead().map { all -> all.associate { it.uuid to it.id } })
        val id = (repo.save(Book(title = "Emma", status = ReadingStatus.TO_READ)) as SaveResult.Saved).id
        val vm = BookDetailViewModel(repo, id, backgroundScope, upNext = upNext)
        backgroundScope.launch(mainDispatcher) { vm.inUpNext.collect {} }
        assertEquals(false, vm.inUpNext.value)
        vm.changeUpNext { error("not full") }
        assertEquals(listOf(id), upNext.chosen.first())
        assertEquals(true, vm.inUpNext.value)
        vm.changeUpNext { error("not full") }
        assertEquals(false, vm.inUpNext.value)
        // Only books in To read are offered it.
        vm.setStatus(ReadingStatus.READING)
        assertNull(vm.inUpNext.value)
    }

    @Test
    fun aSixthBookIsToldThereIsNoPlace() = runTest {
        val upNext = UpNext(null, dao.observeToRead().map { all -> all.associate { it.uuid to it.id } })
        val ids = (1..6).map { (repo.save(Book(title = "Book $it", status = ReadingStatus.TO_READ)) as SaveResult.Saved).id }
        ids.take(5).forEach { upNext.add(it) }
        val vm = BookDetailViewModel(repo, ids.last(), backgroundScope, upNext = upNext)
        backgroundScope.launch(mainDispatcher) { vm.inUpNext.collect {} }
        var full = 0
        vm.changeUpNext { full++ }
        assertEquals(1, full)
        assertEquals(false, vm.inUpNext.value)
    }

    @Test
    fun rateAndClear() = runTest {
        val id = newBook()
        val (vm, _) = inStore(id)
        vm.rate(4)
        assertEquals(4, vm.book.value?.rating)
        vm.rate(null)
        assertNull(vm.book.value?.rating)
    }

    @Test
    fun saveNotesPersists() = runTest {
        val id = newBook()
        val (vm, _) = inStore(id, saveScope = this)
        vm.editNotes("brilliant")
        vm.saveNotes()
        advanceUntilIdle()
        assertEquals("brilliant", dao.getById(id)?.notes)
    }

    @Test
    fun notesSavedOnCleared() = runTest {
        val id = newBook()
        val (vm, store) = inStore(id, saveScope = this)
        vm.editNotes("typed then pressed back")
        store.clear()
        advanceUntilIdle()
        assertEquals("typed then pressed back", dao.getById(id)?.notes)
    }

    @Test
    fun notesChangedElsewhereRefreshDraftAndAreNotOverwritten() = runTest {
        val id = newBook(notes = "a")
        val (vm, store) = inStore(id, saveScope = this)
        repo.setNotes(id, "b") // e.g. edited on the Edit screen
        assertEquals("b", vm.notesDraft.value)
        store.clear()
        advanceUntilIdle()
        assertEquals("b", dao.getById(id)?.notes)
    }

    @Test
    fun aBookReadAgainStartsAtOnce() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READ, dateRead = 42, progressPercent = 100)) as SaveResult.Saved).id
        val (vm, _) = inStore(id)
        vm.setStatus(ReadingStatus.READING)
        assertEquals(listOf<Any?>(ReadingStatus.READING, null, 0), dao.getById(id)!!.let { listOf(it.status, it.dateRead, it.progressPercent) })
    }

    /** Notes still being typed when the book is finished are saved first, so what is remembered goes below them. */
    @Test
    fun finishingSavesTheNotesBeingTyped() = runTest {
        val id = newBook(notes = "a")
        val (vm, store) = inStore(id, saveScope = this)
        vm.editNotes("a and b")
        vm.setStatus(ReadingStatus.READ)
        advanceUntilIdle()
        repo.addToNotes(id, "The worms.")
        store.clear()
        advanceUntilIdle()
        assertEquals("a and b\n\nThe worms.", dao.getById(id)?.notes)
    }

    @Test
    fun unsavedDraftIsKeptWhenBookChangesElsewhere() = runTest {
        val id = newBook(notes = "a")
        val (vm, _) = inStore(id, saveScope = this)
        vm.editNotes("typing…")
        vm.rate(3)
        assertEquals("typing…", vm.notesDraft.value)
    }

    @Test
    fun updateProgressByPages() = runTest {
        val id = (repo.save(Book(title = "Dune", pageCount = 200, status = ReadingStatus.READING)) as SaveResult.Saved).id
        val (vm, _) = inStore(id)
        vm.updateProgress(" 50 ", byPages = true)
        assertEquals(50, vm.book.value?.currentPage)
        assertEquals(25, vm.book.value?.progressPercent)
        assertNull(vm.progressError.value)
    }

    @Test
    fun updateProgressByPercent() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READING)) as SaveResult.Saved).id
        val (vm, _) = inStore(id)
        vm.updateProgress("45", byPages = false)
        assertEquals(45, vm.book.value?.progressPercent)
    }

    @Test
    fun invalidProgressShowsErrorAndChangesNothing() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READING)) as SaveResult.Saved).id
        val (vm, _) = inStore(id)
        vm.updateProgress("half", byPages = false)
        assertEquals("Enter a percentage", vm.progressError.value)
        vm.updateProgress("abc", byPages = true)
        assertEquals("Enter a page number", vm.progressError.value)
        assertNull(vm.book.value?.progressPercent)
        vm.updateProgress("10", byPages = true)
        assertNull(vm.progressError.value)
    }

    @Test
    fun reachingTheLastPageAsksIfFinished() = runTest {
        val id = (repo.save(Book(title = "Dune", pageCount = 200, status = ReadingStatus.READING)) as SaveResult.Saved).id
        val (vm, _) = inStore(id)
        vm.updateProgress("120", byPages = true)
        assertEquals(false, vm.finishPrompt.value)
        vm.updateProgress("200", byPages = true)
        assertEquals(true, vm.finishPrompt.value)
        vm.markFinished()
        assertEquals(false, vm.finishPrompt.value)
        assertEquals(ReadingStatus.READ, repo.getBook(id)!!.status)
    }

    @Test
    fun overAHundredPercentAsksAndNotYetKeepsReading() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READING)) as SaveResult.Saved).id
        val (vm, _) = inStore(id)
        vm.updateProgress("110", byPages = false)
        assertEquals(100, vm.book.value?.progressPercent)
        assertEquals(true, vm.finishPrompt.value)
        vm.dismissFinish()
        assertEquals(false, vm.finishPrompt.value)
        assertEquals(ReadingStatus.READING, repo.getBook(id)!!.status)
    }

    @Test
    fun setCoverFromPhoto() = runTest {
        val id = newBook()
        val (vm, _) = inStore(id)
        vm.setCover("cover:abc.jpg")
        assertEquals("cover:abc.jpg", vm.book.value?.coverUrl)
    }

    @Test
    fun setDateStarted() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READING)) as SaveResult.Saved).id
        val (vm, _) = inStore(id)
        vm.setDateStarted(123L)
        assertEquals(123L, vm.book.value?.dateStarted)
    }

    @Test
    fun deleteClosesThePageAndHidesTheBookUntilUndoIsOver() = runTest {
        val id = newBook()
        val (vm, _) = inStore(id)
        assertEquals(true, vm.delete())
        assertEquals(false, vm.delete(), "a second tap offers no second Undo")
        advanceUntilIdle()
        assertTrue(vm.deleted.value)
        assertEquals(emptyList(), repo.observeBooks(null, "").first())
        // Undo: back as it was.
        repo.unhide(id)
        assertEquals(listOf(id), repo.observeBooks(null, "").first().map { it.id })
        // Undo over: gone.
        repo.hide(id)
        repo.delete(id)
        assertNull(dao.getById(id))
    }

    @Test
    fun onlyABookWithAnEbookOrBookmarksAsksBeforeItGoes() = runTest {
        val books = BookRepository(dao, object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        }, ebooks = ebookDao, bookmarks = marks)
        val plain = newBook()
        assertEquals(false, books.hasReadingData(plain))
        marks.insert(BookmarkEntity(bookId = plain, position = "1", label = "p. 1", dateAdded = 1))
        assertEquals(true, books.hasReadingData(plain))
        val ebook = (books.save(Book(title = "Maias", medium = BookMedium.EBOOK)) as SaveResult.Saved).id
        assertEquals(true, books.hasReadingData(ebook))
    }

    @Test
    fun clearingAfterDeleteDoesNotRecreateBook() = runTest {
        val id = newBook()
        val (vm, store) = inStore(id, saveScope = this)
        vm.editNotes("x")
        vm.delete()
        repo.delete(id)
        store.clear()
        advanceUntilIdle()
        assertNull(dao.getById(id))
        assertNotNull(vm)
    }

    @Test
    fun reviewDraftSavedOnLeave() = runTest {
        val id = newBook()
        val (vm, store) = inStore(id, saveScope = this)
        vm.editReview("Loved it")
        store.clear()
        advanceUntilIdle()
        assertEquals("Loved it", repo.getBook(id)?.review)
    }

    @Test
    fun reviewCappedAt2000() = runTest {
        val id = newBook()
        val (vm, _) = inStore(id)
        vm.editReview("x".repeat(2500))
        assertEquals(2000, vm.reviewDraft.value.length)
    }

    @Test
    fun excludeTogglesTracker() = runTest {
        val sharingRepo = BookRepository(
            dao, object : BookLookupService { override suspend fun lookup(isbn: String) = LookupResult.NotFound },
            shareTracker = ShareTracker(FakeShareStateDao(), activeOwner = { "ana" }, onPending = {}),
        )
        val id = (sharingRepo.save(Book(title = "Emma")) as SaveResult.Saved).id
        val vm = BookDetailViewModel(sharingRepo, id, backgroundScope)
        assertEquals(false, vm.shareExcluded.value)
        vm.setShareExcluded(true)
        assertEquals(true, vm.shareExcluded.value)
        vm.setShareExcluded(false)
        assertEquals(false, vm.shareExcluded.value)
    }

    @Test
    fun authorPanelShowsTheBiographyAndTheirOtherBooks() = runTest {
        val id = (repo.save(Book(title = "Ensaio sobre a Cegueira", authors = "José Saramago, Tradutor X", status = ReadingStatus.READ)) as SaveResult.Saved).id
        repo.save(Book(title = "Memorial do Convento", authors = "Jose Saramago", status = ReadingStatus.TO_READ))
        repo.save(Book(title = "Caim", authors = "José Saramago", status = ReadingStatus.READ))
        repo.save(Book(title = "Other", authors = "Someone Else"))
        val asked = mutableListOf<String>()
        val bio = AuthorInfo("José Saramago", "escritor português", "Foi um escritor.", null, null)
        val vm = BookDetailViewModel(repo, id, backgroundScope, authors = { name -> asked += name; bio })
        assertNull(vm.author.value)
        vm.loadAuthor()
        advanceUntilIdle()
        val panel = vm.author.value!!
        assertEquals("José Saramago", panel.name)
        assertEquals(bio, panel.info)
        assertEquals(listOf("Caim", "Memorial do Convento"), panel.otherBooks.map { it.title })   // read first, then A–Z
        assertEquals(false, panel.loading)
        vm.loadAuthor()
        advanceUntilIdle()
        assertEquals(listOf("José Saramago"), asked)                                              // loaded once
    }

    @Test
    fun theWorksFactsAreLoadedOnceWhenTheDetailsAreShown() = runTest {
        val id = (repo.save(Book(title = "Blindness", authors = "José Saramago")) as SaveResult.Saved).id
        val asked = mutableListOf<Pair<String, String>>()
        val found = BookFacts("1995", null, null, emptyList(), listOf("Some Prize"), null, "Seeing", "https://www.wikidata.org/wiki/Q1")
        val vm = BookDetailViewModel(repo, id, backgroundScope, bookFacts = { title, authors -> asked += title to authors; found })
        assertNull(vm.facts.value)
        vm.loadFacts()
        advanceUntilIdle()
        assertEquals(found, vm.facts.value)
        vm.loadFacts()
        advanceUntilIdle()
        assertEquals(listOf("Blindness" to "José Saramago"), asked)
    }

    @Test
    fun authorPanelWithoutBiography() = runTest {
        val id = (repo.save(Book(title = "Anon", authors = "Jade Khoo")) as SaveResult.Saved).id
        val vm = BookDetailViewModel(repo, id, backgroundScope, authors = { null })
        vm.loadAuthor()
        advanceUntilIdle()
        assertEquals(AuthorPanel("Jade Khoo", info = null, otherBooks = emptyList(), loading = false), vm.author.value)
    }

    /** Undo after deleting a highlight puts it back where it was in the ebook, with its date. */
    @Test
    fun undoingAHighlightDeleteKeepsItsPlace() = runTest {
        val quotes = com.mcosta.mybooks.data.QuoteRepository(com.mcosta.mybooks.data.FakeQuoteDao(), clock = { 5L })
        val id = (repo.save(Book(title = "Emma")) as SaveResult.Saved).id
        quotes.addHighlight(id, "Badly done, Emma!", "{\"p\":3}")
        val vm = BookDetailViewModel(repo, id, backgroundScope, quoteRepo = quotes)
        val quote = quotes.observe(id).first().single()
        vm.deleteQuote(quote)
        vm.restoreQuote(quote)
        advanceUntilIdle()
        val back = quotes.observe(id).first().single()
        assertEquals(quote.copy(id = back.id), back)
    }

    @Test
    fun aBookWithoutACoverIsSuggestedOneAndCanUseIt() = runTest {
        val id = (repo.save(Book(title = "Dune", isbn = "9780441013593")) as SaveResult.Saved).id
        val url = "https://covers.openlibrary.org/b/id/7-L.jpg"
        val suggestions = CoverSuggestions({ null }, { url }, { null }, { "cover:x.jpg" })
        val vm = BookDetailViewModel(repo, id, backgroundScope, coverSuggestions = suggestions)
        vm.loadCoverSuggestion()
        assertEquals(CoverSuggestion(CoverSuggestion.Kind.CATALOGUE, url), vm.coverSuggestion.value)
        vm.useSuggestedCover()
        assertEquals(url, repo.getBook(id)!!.coverUrl)
        assertNull(vm.coverSuggestion.value)
    }

    @Test
    fun aBookWithACoverIsSuggestedNothing() = runTest {
        val id = (repo.save(Book(title = "Dune", isbn = "9780441013593", coverUrl = "https://covers.openlibrary.org/b/id/1-L.jpg")) as SaveResult.Saved).id
        var asked = false
        val vm = BookDetailViewModel(repo, id, backgroundScope, coverSuggestions = CoverSuggestions({ asked = true; null }, { asked = true; null }, { null }, { "" }))
        vm.loadCoverSuggestion()
        assertNull(vm.coverSuggestion.value)
        assertEquals(false, asked)
    }

    private val ebookDao = FakeEbookDao()
    private val marks = FakeBookmarkDao()

    private fun TestScope.withEbooks(id: Long): BookDetailViewModel {
        val files = EbookFiles(FakeFileSystem(), "/ebooks".toPath(), io = kotlinx.coroutines.Dispatchers.Unconfined)
        return BookDetailViewModel(repo, id, backgroundScope, ebookRepo = EbookRepository(ebookDao, FakeBookmarkDao(), files, repo))
    }

    @Test
    fun whetherItIsAnEbookFollowsTheChoiceAndTheRecord() = runTest {
        val id = newBook()
        val vm = withEbooks(id)
        assertEquals(false, vm.isEbook.first { it != null })
        ebookDao.upsert(EbookEntity(id, EbookFormat.EPUB, "dune.epub", 3, 1))
        assertEquals(true, vm.isEbook.first { it == true })
        repo.setMedium(id, BookMedium.PAPER)
        assertEquals(false, vm.isEbook.first { it == false })
        assertTrue(vm.canChoose)
        assertEquals(false, inStore(id).first.canChoose)
    }

    @Test
    fun choosingEbookOffersUndoOnlyForABookThatWasOnAShelf() = runTest {
        val id = newBook()
        val vm = withEbooks(id)
        var undo: (() -> Unit)? = null
        vm.chooseEbook { undo = it }
        advanceUntilIdle()
        assertEquals(BookMedium.EBOOK, repo.getBook(id)!!.medium)
        assertNull(undo)

        vm.choosePaper()
        runCurrent()
        assertEquals(BookMedium.PAPER, repo.getBook(id)!!.medium)
        repo.setPlace(id, "s1", 2.0)
        vm.chooseEbook { undo = it }
        advanceUntilIdle()
        assertNull(repo.getBook(id)!!.shelfId)
        assertNotNull(undo).invoke()
        runCurrent()
        assertEquals(BookMedium.PAPER to "s1", repo.getBook(id)!!.let { it.medium to it.shelfId })
    }
}
