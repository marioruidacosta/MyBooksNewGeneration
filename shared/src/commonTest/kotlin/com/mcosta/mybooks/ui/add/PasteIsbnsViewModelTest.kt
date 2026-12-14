package com.mcosta.mybooks.ui.add

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.components.addToChoices
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PasteIsbnsViewModelTest : MainDispatcherTest() {
    private val emma = "9780141439587"
    private val stoner = "9781590171998"
    private val unknown = "9780441172719"
    private val down = "9780679731726"

    private val dao = FakeBookDao()
    private val repo = BookRepository(dao, object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = when (isbn) {
            unknown -> LookupResult.NotFound
            down -> LookupResult.Error(RuntimeException("offline"))
            else -> LookupResult.Found(Book(title = "Title $isbn", authors = "Author"))
        }
    })

    @Test
    fun eachLineSaysWhatItCameTo() = runTest {
        repo.save(Book(isbn = stoner, title = "Stoner"))
        val vm = PasteIsbnsViewModel(repo)
        // The ISBN-10 of Emma is the same book as its ISBN-13: one line.
        vm.textChanged("$emma\n0141439580\n $stoner \n\n$unknown\n$down\n12345")
        vm.lookUp()
        advanceUntilIdle()
        assertEquals(
            listOf(
                emma to PasteState.FOUND,
                stoner to PasteState.IN_LIBRARY,
                unknown to PasteState.NOT_FOUND,
                down to PasteState.UNREACHED,
                "12345" to PasteState.INVALID,
            ),
            vm.state.value.lines.map { it.raw to it.state },
        )
        assertEquals(1, vm.state.value.toAdd.size)
    }

    /** Added as Read: the books found and new, with no read date; one already in the library is left alone. */
    @Test
    fun addingPutsTheBooksFoundOnTheShelfChosen() = runTest {
        repo.save(Book(isbn = stoner, title = "Stoner", status = ReadingStatus.TO_READ))
        val vm = PasteIsbnsViewModel(repo)
        vm.textChanged("$emma\n$stoner\n$unknown")
        vm.lookUp()
        advanceUntilIdle()
        vm.addAll(ReadingStatus.READ)
        advanceUntilIdle()
        val emmaBook = repo.findByIsbn(emma)!!
        assertEquals(ReadingStatus.READ, emmaBook.status)
        assertNull(emmaBook.dateRead)
        assertEquals(ReadingStatus.TO_READ, repo.findByIsbn(stoner)!!.status)
        assertEquals(2, dao.getAll().size)
        assertEquals("Added 1 book", vm.state.value.message)
        assertEquals(PasteState.ADDED, vm.state.value.lines.first().state)
        // Nothing is left to add: a second tap adds nothing.
        vm.addAll(ReadingStatus.TO_READ)
        advanceUntilIdle()
        assertEquals(2, dao.getAll().size)
    }

    @Test
    fun onAShelfThereIsNoToBuy() {
        assertEquals(listOf(ReadingStatus.TO_READ, ReadingStatus.WISHLIST, ReadingStatus.READ), addToChoices(onShelf = false))
        assertEquals(listOf(ReadingStatus.TO_READ, ReadingStatus.READ), addToChoices(onShelf = true))
    }
}
