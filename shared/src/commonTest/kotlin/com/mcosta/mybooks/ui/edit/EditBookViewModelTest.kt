package com.mcosta.mybooks.ui.edit

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.Test
import com.mcosta.mybooks.data.lookup.HttpStatusException
import kotlinx.io.IOException

class EditBookViewModelTest : MainDispatcherTest() {
    private val dao = FakeBookDao()
    private var lookupResult: LookupResult = LookupResult.NotFound
    private val repo = BookRepository(dao, object : BookLookupService {
        override suspend fun lookup(isbn: String) = lookupResult
    })

    @Test
    fun aBookReadAgainIsAskedNothing() = runTest {
        val id = (repo.save(Book(title = "Dune", status = ReadingStatus.READ, dateRead = 42)) as SaveResult.Saved).id
        val vm = EditBookViewModel(repo, bookId = id, isbn = null)
        vm.setStatus(ReadingStatus.READING)
        assertEquals(ReadingStatus.READING, vm.state.value.form.status)
    }

    @Test
    fun lookupFoundPrefillsForm() = runTest {
        lookupResult = LookupResult.Found(
            Book(isbn = "9780441013593", title = "Dune", authors = "Frank Herbert", publishedYear = 1990, pageCount = 535)
        )
        val vm = EditBookViewModel(repo, bookId = null, isbn = "9780441013593")
        val s = vm.state.value
        assertFalse(s.loading)
        assertEquals("Dune", s.form.title)
        assertEquals("Frank Herbert", s.form.authors)
        assertEquals("1990", s.form.year)
        assertEquals("535", s.form.pages)
        assertEquals("9780441013593", s.form.isbn)
        assertEquals(ReadingStatus.TO_READ, s.form.status)
        assertNull(s.message)
    }

    @Test
    fun lookupNotFoundKeepsIsbnAndShowsMessage() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = "9780306406157")
        assertEquals("9780306406157", vm.state.value.form.isbn)
        assertEquals("", vm.state.value.form.title)
        assertEquals("Book not found. Enter the details manually.", vm.state.value.message)
    }

    @Test
    fun lookupErrorShowsReason() = runTest {
        lookupResult = LookupResult.Error(HttpStatusException(503))
        val vm = EditBookViewModel(repo, bookId = null, isbn = "9780306406157")
        assertEquals(
            "Couldn't reach the book databases (the service isn't working right now). Enter the details manually.",
            vm.state.value.message,
        )
    }

    @Test
    fun notFoundWithErrorsSaysWhichPartFailed() = runTest {
        lookupResult = LookupResult.NotFoundWithErrors(HttpStatusException(429))
        val vm = EditBookViewModel(repo, bookId = null, isbn = "9780306406157")
        assertEquals(
            "Book not found, and one book database couldn't be checked (the limit for today is used up). " +
                "Enter the details manually.",
            vm.state.value.message,
        )
        assertEquals("9780306406157", vm.state.value.form.isbn)
    }

    @Test
    fun editLoadsExistingBook() = runTest {
        val id = (repo.save(Book(title = "Emma", rating = 4, notes = "n")) as SaveResult.Saved).id
        val vm = EditBookViewModel(repo, bookId = id, isbn = null)
        assertEquals("Emma", vm.state.value.form.title)
        assertEquals(4, vm.state.value.form.rating)
        vm.update { it.copy(title = "Emma (2nd)") }
        vm.save()
        assertEquals(id, vm.state.value.savedId)
        val saved = repo.observeBook(id).first()!!
        assertEquals("Emma (2nd)", saved.title)
        assertEquals("n", saved.notes)
    }

    @Test
    fun duplicateIsbnShowsError() = runTest {
        repo.save(Book(title = "Dune", isbn = "9780441013593"))
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "Other", isbn = "9780441013593") }
        vm.save()
        assertEquals("This ISBN is already in your library", vm.state.value.error)
        assertEquals(EditField.ISBN, vm.state.value.errorAt)
        assertNull(vm.state.value.savedId)
    }

    @Test
    fun blankTitleShowsError() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.save()
        assertEquals("Title is required", vm.state.value.error)
        assertEquals(EditField.TITLE, vm.state.value.errorAt)
    }

    /** The form goes to the field each time Add is tapped, also when the same thing is still wrong. */
    @Test
    fun eachRefusalIsCounted() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.add(ReadingStatus.TO_READ)
        vm.add(ReadingStatus.TO_READ)
        assertEquals(2, vm.state.value.refusals)
        vm.update { it.copy(title = "Emma") }
        assertNull(vm.state.value.errorAt)
    }

    @Test
    fun invalidIsbnShowsError() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "X", isbn = "123") }
        vm.save()
        assertEquals("Invalid ISBN. Check the digits, or leave it empty.", vm.state.value.error)
        assertEquals(EditField.ISBN, vm.state.value.errorAt)
    }

    /** A new book goes to the choice tapped; as Read, with no read date (read long ago, most likely). */
    @Test
    fun addingToReadSavesItUndated() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "Dune") }
        vm.add(ReadingStatus.READ)
        val saved = repo.observeBook(assertNotNull(vm.state.value.savedId)).first()!!
        assertEquals(ReadingStatus.READ, saved.status)
        assertNull(saved.dateRead)
    }

    @Test
    fun addingToToBuySavesItThere() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "Dune") }
        vm.add(ReadingStatus.WISHLIST)
        assertEquals(ReadingStatus.WISHLIST, repo.observeBook(assertNotNull(vm.state.value.savedId)).first()!!.status)
    }

    @Test
    fun saveSuccessSetsSavedId() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "New", status = ReadingStatus.WISHLIST, rating = 3) }
        vm.save()
        val id = vm.state.value.savedId
        assertNotNull(id)
        val saved = repo.observeBook(id!!).first()!!
        assertEquals(ReadingStatus.WISHLIST, saved.status)
        assertEquals(3, saved.rating)
    }

    @Test
    fun secondSaveWhileSavingOrSavedIsIgnored() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "No ISBN") }
        vm.save()
        vm.save()
        assertEquals(1, dao.getAll().size)
    }

    @Test
    fun nonNumericYearIgnoredAsNull() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "X", year = "abc", pages = " 120 ") }
        vm.save()
        val saved = repo.observeBook(vm.state.value.savedId!!).first()!!
        assertNull(saved.publishedYear)
        assertEquals(120, saved.pageCount)
    }

    @Test
    fun reviewSavedWithBook() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "Dune", review = "A classic") }
        vm.save()
        assertEquals("A classic", dao.getAll().single().review)
    }

    @Test
    fun editingKeepsReview() = runTest {
        val id = (repo.save(Book(title = "Dune", review = "Old")) as SaveResult.Saved).id
        val vm = EditBookViewModel(repo, bookId = id, isbn = null)
        assertEquals("Old", vm.state.value.form.review)
        vm.update { it.copy(review = "New") }
        vm.save()
        assertEquals("New", repo.getBook(id)?.review)
    }

    @Test
    fun staleEditFormKeepsPulledFields() = runTest {
        val id = (repo.save(Book(title = "Emma", rating = 3)) as SaveResult.Saved).id
        val vm = EditBookViewModel(repo, bookId = id, isbn = null)
        assertEquals(3, vm.state.value.form.rating)
        // While the form is open, a pull from another device changes the rating and the notes.
        dao.update(dao.getById(id)!!.copy(rating = 5, notes = "x"))
        vm.update { it.copy(title = "Emma (2nd)") }
        vm.save()
        val saved = repo.getBook(id)!!
        assertEquals("Emma (2nd)", saved.title)
        assertEquals(5, saved.rating)
        assertEquals("x", saved.notes)
    }

    @Test
    fun anIsbnFromTheKeypadOnAnEmptyNewBookFillsItIn() = runTest {
        lookupResult = LookupResult.Found(Book(isbn = "9780441013593", title = "Dune", authors = "Frank Herbert"))
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.useIsbn("9780441013593")
        assertEquals("Dune", vm.state.value.form.title)
        assertEquals("9780441013593", vm.state.value.form.isbn)
    }

    @Test
    fun anIsbnFromTheKeypadFillsOnlyTheEmptyFields() = runTest {
        lookupResult = LookupResult.Found(Book(isbn = "9780441013593", title = "Dune", authors = "Frank Herbert"))
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(title = "My own title") }
        vm.useIsbn("9780441013593")
        assertEquals("My own title", vm.state.value.form.title)
        assertEquals("Frank Herbert", vm.state.value.form.authors)
        assertEquals("9780441013593", vm.state.value.form.isbn)
    }

    @Test
    fun typingACompleteIsbnLooksItUpOnce() = runTest {
        var asked = 0
        val counting = BookRepository(FakeBookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult { asked++; return LookupResult.Found(Book(title = "Dune", authors = "Frank Herbert")) }
        })
        val vm = EditBookViewModel(counting, bookId = null, isbn = null)
        vm.isbnChanged("978044101359")
        assertEquals(0, asked)
        assertEquals("", vm.state.value.form.title)
        vm.isbnChanged("9780441013593")
        assertEquals(1, asked)
        assertEquals("Dune", vm.state.value.form.title)
        assertEquals("9780441013593", vm.state.value.form.isbn)
        // The same ISBN again (a field redrawn) isn't looked up twice.
        vm.isbnChanged("9780441013593")
        assertEquals(1, asked)
    }

    @Test
    fun lookUpAsksAgainForTheIsbnInTheField() = runTest {
        var asked = 0
        val counting = BookRepository(FakeBookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult { asked++; return LookupResult.NotFound }
        })
        val vm = EditBookViewModel(counting, bookId = null, isbn = null)
        assertFalse(vm.state.value.canLookUp)
        vm.isbnChanged("9780441013593")
        assertEquals(1, asked)
        assertTrue(vm.state.value.canLookUp)
        // Look up asks again, even for the ISBN already looked up.
        vm.lookUp()
        assertEquals(2, asked)
        vm.isbnChanged("97804410135")
        assertFalse(vm.state.value.canLookUp)
        vm.lookUp()
        assertEquals(2, asked)
    }

    @Test
    fun aLookupFillsEditionAndTranslatorOnlyWhenEmpty() = runTest {
        lookupResult = LookupResult.Found(Book(isbn = "9789722370769", title = "O olhar mais azul", edition = "1ª ed", translator = "Tânia Ganho"))
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.update { it.copy(translator = "Mine") }
        vm.isbnChanged("9789722370769")
        assertEquals("1ª ed", vm.state.value.form.edition)
        assertEquals("Mine", vm.state.value.form.translator)
        vm.update { it.copy(title = "O olhar mais azul") }
        vm.save()
        val saved = repo.getBook(vm.state.value.savedId!!)!!
        assertEquals("1ª ed", saved.edition)
        assertEquals("Mine", saved.translator)
    }

    /** Leaving asks first only when something would be lost. */
    @Test
    fun typingChangesANewBookAndTakingItBackUndoesIt() = runTest {
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        assertFalse(vm.state.value.changed)
        vm.update { it.copy(title = "Dune") }
        assertTrue(vm.state.value.changed)
        vm.update { it.copy(title = "") }
        assertFalse(vm.state.value.changed)
    }

    @Test
    fun whatALookupFilledInIsNotAChange() = runTest {
        lookupResult = LookupResult.Found(Book(isbn = "9780441013593", title = "Dune"))
        val found = EditBookViewModel(repo, bookId = null, isbn = "9780441013593")
        assertEquals("Dune", found.state.value.form.title)
        assertFalse(found.state.value.changed)
        found.update { it.copy(notes = "From Ana") }
        assertTrue(found.state.value.changed)

        lookupResult = LookupResult.NotFound
        assertFalse(EditBookViewModel(repo, bookId = null, isbn = "9780306406157").state.value.changed)
    }

    @Test
    fun anIsbnTypedInTheFormIsAChange() = runTest {
        lookupResult = LookupResult.Found(Book(isbn = "9780441013593", title = "Dune"))
        val vm = EditBookViewModel(repo, bookId = null, isbn = null)
        vm.useIsbn("9780441013593")
        assertTrue(vm.state.value.changed)
    }

    @Test
    fun anExistingBookChangesOnlyWhenEditedAndNotOnceSaved() = runTest {
        val id = (repo.save(Book(title = "Emma", rating = 4)) as SaveResult.Saved).id
        val vm = EditBookViewModel(repo, bookId = id, isbn = null)
        assertFalse(vm.state.value.changed)
        vm.update { it.copy(rating = 5) }
        assertTrue(vm.state.value.changed)
        vm.save()
        assertEquals(id, vm.state.value.savedId)
        assertFalse(vm.state.value.changed)
    }
}
