package com.mcosta.mybooks

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.ui.library.LibraryScreen
import com.mcosta.mybooks.ui.library.LibraryViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Swiping a book away in the list asks what the book page asks before an ebook, bookmarks or highlights go with it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class SwipeDeleteUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "swipe-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val repo = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })
    private val vm = LibraryViewModel(repo)

    @After
    fun tearDown() {
        compose.endWork(vm)
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun settle(ready: () -> Boolean = { true }) {
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); ready() }
        compose.waitForIdle()
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun asked() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()

    private fun show(book: Book): Long {
        val id = runBlocking { (repo.save(book) as SaveResult.Saved).id }
        compose.setContent { MyBooksTheme { LibraryScreen(vm, title = "Books", onOpenBook = {}) } }
        settle { shown(book.title) }
        return id
    }

    private fun swipeAway(title: String) = compose.onNodeWithText(title).performTouchInput { swipeLeft() }

    @Test
    fun aBookWithAnEbookAsksFirst() {
        val id = show(Book(title = "Emma", authors = "Jane Austen", medium = BookMedium.EBOOK))
        swipeAway("Emma")
        settle(::asked)
        compose.onNodeWithText("Delete this book?").assertExists()
        compose.onNodeWithText("Its ebook, bookmarks and highlights will be deleted too.").assertExists()
        assertTrue(shown("Emma"))
        compose.onNodeWithText("Cancel").performClick()
        settle { !asked() }
        assertTrue(shown("Emma"))
        assertNotNull(runBlocking { repo.getBook(id) })

        // Agreed to: gone from the list, with the Undo every deletion has.
        swipeAway("Emma")
        settle(::asked)
        compose.onNodeWithText("Delete").performClick()
        settle { shown("Deleted “Emma”") }
        assertEquals(false, shown("Emma"))
        compose.onNodeWithText("Undo").performClick()
        settle { shown("Emma") }
    }

    @Test
    fun aBookWithoutOneGoesAtOnce() {
        show(Book(title = "Emma", authors = "Jane Austen"))
        swipeAway("Emma")
        settle { shown("Deleted “Emma”") }
        assertEquals(false, asked())
    }
}
