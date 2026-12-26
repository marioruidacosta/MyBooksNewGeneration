package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.library.label
import com.mcosta.mybooks.ui.social.fitText
import com.mcosta.mybooks.ui.social.toSuggestedBook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val MAX_SHOWN = 30

/** The longest title or list of authors the community takes. */
private const val MAX_TEXT = 300

/** Every word of the search is in the title, the authors or the ISBN (case and accents aside). */
private fun Book.matches(query: String): Boolean {
    val text = searchKey("$title\n$authors\n${isbn.orEmpty()}")
    return searchKey(query).split(Regex("\\s+")).all { it in text }
}

private fun AuthorBook.toFeedBook() =
    FeedBook("", isbn, fitText(title, MAX_TEXT), fitText(authors, MAX_TEXT), coverUrl, description, pageCount)

/** "Read · Vintage · 2012": what tells two copies of a book apart. */
private fun Book.copyDetails() = listOfNotNull(status.label(), publisher?.ifBlank { null }, publishedYear).joinToString(" · ")

private class Found(val query: String, val books: List<FeedBook>)

/**
 * Chooses a book: my own as I type and, with a [search], any other when I ask for it. [onPick] gets it as the community
 * sees it (no private cover photo), with my book's id when it is mine. With [details], my books also say their status,
 * publisher and year.
 */
@Composable
internal fun BookPicker(
    loadBooks: suspend () -> List<Book>,
    onPick: (book: FeedBook, id: Long?) -> Unit,
    search: (suspend (String) -> List<AuthorBook>)? = null,
    details: Boolean = false,
    enabled: Boolean = true,
) {
    val books by produceState<List<Book>?>(null) { value = loadBooks().sortedBy { searchKey(it.title) } }
    var query by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<Found?>(null) }
    var searching by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val text = query.trim()
    val mine = remember(books, text) { books?.filter { it.matches(text) } }

    fun searchOthers(find: suspend (String) -> List<AuthorBook>) {
        searching = true
        problem = null
        scope.launch {
            try {
                found = Found(text, find(text).map { it.toFeedBook() })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                problem = "The book databases couldn't be reached. Try again."
            } finally {
                searching = false
            }
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it.replace("\n", "") },
        label = { Text("Title, author or ISBN") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    LazyColumn(Modifier.fillMaxWidth()) {
        if (mine != null) {
            items(mine.take(MAX_SHOWN), key = { "mine${it.id}" }, contentType = { "book" }) { book ->
                val shared = remember(book) { book.toSuggestedBook() }
                BookRow(shared, enabled, if (details) book.copyDetails() else null) { onPick(shared, book.id) }
            }
            if (mine.isEmpty()) hint("none", if (books.isNullOrEmpty()) "Your library is empty." else "Nothing in your library.")
            if (mine.size > MAX_SHOWN) hint("more", "Type to see the others.")
        }
        if (search != null) {
            val others = found?.takeIf { it.query == text }
            if (text.length > 1 && others == null) {
                item(key = "search", contentType = "button") {
                    OutlinedButton(onClick = { searchOthers(search) }, enabled = !searching, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(if (searching) "Searching…" else "Search for other books")
                    }
                }
            }
            problem?.let { item(key = "problem", contentType = "text") { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (others != null) {
                item(key = "others", contentType = "heading") {
                    Text("Other books", Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                }
                if (others.books.isEmpty()) hint("noOthers", "No other books found.")
                itemsIndexed(others.books, key = { i, _ -> "other$i" }, contentType = { _, _ -> "book" }) { _, book ->
                    BookRow(book, enabled, null) { onPick(book, null) }
                }
            }
        }
    }
}

private fun LazyListScope.hint(key: String, text: String) = item(key = key, contentType = "text") {
    Text(text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun BookRow(book: FeedBook, enabled: Boolean, details: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book.coverUrl, Modifier.width(44.dp).height(66.dp), title = book.title, authors = book.authors)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            listOfNotNull(book.authors.ifBlank { null }, details).forEach {
                Text(
                    it, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
