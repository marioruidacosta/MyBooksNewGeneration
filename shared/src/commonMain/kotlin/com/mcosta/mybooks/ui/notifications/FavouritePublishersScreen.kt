package com.mcosta.mybooks.ui.notifications

import androidx.compose.runtime.Composable
import com.mcosta.mybooks.data.FavouritePublishers
import com.mcosta.mybooks.data.releases.NOT_STATED
import com.mcosta.mybooks.data.releases.statedPublisher
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.publisherMatchKey
import com.mcosta.mybooks.domain.searchKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

private val WORDS = FavouriteWords(
    title = "Favourite publishers",
    intro = "The bell tells you when New in Portugal has new books from one of them that aren't in your library.",
    field = "Publisher",
    none = "No favourite publishers yet. Type a name above.",
    inputTag = "favourite-publisher-input",
)

/** The publishers whose new books the bell tells about; [known] are offered while typing. */
@Composable
fun FavouritePublishersScreen(favourites: FavouritePublishers, known: Flow<List<String>>, onBack: () -> Unit) =
    FavouriteNamesScreen(favourites, known, WORDS, onBack)

/** The publishers offered: the [library]'s at once, then also the [listed] ones (none when they can't be loaded). */
fun knownPublishers(library: Flow<List<Book>>, listed: suspend () -> List<String?>): Flow<List<String>> {
    val more = flow {
        emit(emptyList())
        emit(try { listed() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() })
    }
    return combine(library, more) { books, others -> publisherNames(books.map { it.publisher } + others) }.flowOn(Dispatchers.Default)
}

/** Each publisher once (as first written, without the cataloguers' brackets), sorted; those not stated left out. */
fun publisherNames(names: List<String?>): List<String> =
    names.map(::statedPublisher).filter { it != NOT_STATED }.distinctBy(::publisherMatchKey).sortedBy(::searchKey)
