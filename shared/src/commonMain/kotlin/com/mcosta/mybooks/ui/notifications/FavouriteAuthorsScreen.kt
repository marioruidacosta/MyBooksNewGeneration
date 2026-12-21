package com.mcosta.mybooks.ui.notifications

import androidx.compose.runtime.Composable
import com.mcosta.mybooks.data.FavouriteAuthors
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.domain.searchKey
import kotlinx.coroutines.flow.Flow

private val WORDS = FavouriteWords(
    title = "Favourite authors",
    intro = "The bell tells you when New in Portugal has a new book by one of them that isn't in your library.",
    field = "Author",
    none = "No favourite authors yet. Type a name above.",
    inputTag = "favourite-author-input",
)

/** The authors whose new books the bell tells about; [libraryAuthors] are offered while typing. */
@Composable
fun FavouriteAuthorsScreen(favourites: FavouriteAuthors, libraryAuthors: Flow<List<String>>, onBack: () -> Unit) =
    FavouriteNamesScreen(favourites, libraryAuthors, WORDS, onBack)

/** The library's authors, each once (as first written), sorted. */
fun authorNames(authorsFields: List<String>): List<String> {
    val known = LinkedHashMap<String, String>()
    for (field in authorsFields) for (name in field.split(',').map { it.trim() }.filter { it.isNotEmpty() }) known.getOrPut(authorKey(name)) { name }
    return known.values.sortedBy { searchKey(it) }
}
