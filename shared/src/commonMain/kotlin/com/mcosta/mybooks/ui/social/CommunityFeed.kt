package com.mcosta.mybooks.ui.social

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.FeedScope

/** What the Community list can do; the defaults do nothing (previews and screenshots). */
data class FeedCallbacks(
    val onPerson: (String) -> Unit = {},
    val onBook: (FeedBook) -> Unit = {},
    val onWantToRead: (FeedBook) -> Unit = {},
    val onWantToBuy: (FeedBook) -> Unit = {},
    val onOpenMine: (FeedBook) -> Unit = {},
    val onLike: (Long) -> Unit = {},
    val onLikers: (Long) -> Unit = {},
    val onReport: (FeedEntry) -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onSeeAllReading: () -> Unit = {},
    /** "Suggest to a friend"; null hides it. */
    val onSuggest: ((FeedBook) -> Unit)? = null,
    /** "Play Brainshelf" on a posted Brainshelf day; null hides it. */
    val onOpenBrainshelf: (() -> Unit)? = null,
)

/**
 * The Community list: on the Friends tab "Friends are reading" first, then the cards (books added at once grouped),
 * loading more at the end.
 */
@Composable
fun CommunityFeed(
    state: ActivityState,
    callbacks: FeedCallbacks,
    modifier: Modifier = Modifier,
    /** "Suggested to you", above everything else. */
    header: (@Composable () -> Unit)? = null,
    /** An entry to scroll to (a notification about that day), loading more pages until it is found; then [onFocused]. */
    focusEntry: Long? = null,
    onFocused: () -> Unit = {},
) {
    val items = state.items
    val list = rememberLazyListState()
    if (focusEntry != null) LaunchedEffect(focusEntry, items, state.loading, state.loadingMore, state.next) {
        val at = items.indexOfFirst { it.has(focusEntry) }
        when {
            at >= 0 -> {
                val above = (if (header != null) 1 else 0) + (if (state.scope == FeedScope.FRIENDS && state.reading.isNotEmpty()) 1 else 0) + 1   // "Feed"
                list.scrollToItem(above + at)
                onFocused()
            }
            state.loading || state.loadingMore -> Unit
            state.next == null -> onFocused()     // no longer in the feed: it stays at the top
            else -> callbacks.onLoadMore()
        }
    }
    LazyColumn(modifier.fillMaxSize(), state = list) {
        if (header != null) item(key = "suggestions", contentType = "suggestions") { header() }
        if (state.scope == FeedScope.FRIENDS && state.reading.isNotEmpty()) {
            item(key = "reading", contentType = "reading") {
                FriendsReadingRow(state.reading, onBook = callbacks.onBook, onSeeAll = callbacks.onSeeAllReading)
                HorizontalDivider()
            }
        }
        if (items.isNotEmpty()) item(key = "feed", contentType = "heading") { // On no card, as what it names isn't on one either.
            Text("Feed", Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium) }
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            // Keyed on the number of entries too: a new page can join the last (grouped) card without changing its key.
            if (index == items.lastIndex) LaunchedEffect(item.key, state.entries.size) { callbacks.onLoadMore() }
            when (item) {
                is FeedItem.Single -> {
                    val entry = item.entry
                    val mine = entry.actor.id == state.myId
                    val book = entry.book
                    FeedEntryCard(
                        entry = entry,
                        onPerson = { callbacks.onPerson(entry.actor.id) },
                        onBook = { book?.let(callbacks.onBook) },
                        onLike = if (mine) null else ({ callbacks.onLike(entry.id) }),
                        onLikers = { callbacks.onLikers(entry.id) },
                        onReport = if (mine) null else ({ callbacks.onReport(entry) }),
                        shelf = book?.let { state.shelves[it.shareId] },
                        onWantToRead = if (mine || book == null) null else ({ callbacks.onWantToRead(book) }),
                        onWantToBuy = if (mine || book == null) null else ({ callbacks.onWantToBuy(book) }),
                        onOpenMine = { book?.let(callbacks.onOpenMine) },
                        onSuggest = if (book == null) null else callbacks.onSuggest?.let { suggest -> { suggest(book) } },
                        onOpenBrainshelf = callbacks.onOpenBrainshelf,
                    )
                }
                is FeedItem.Group -> FeedGroupCard(item, onPerson = { callbacks.onPerson(item.actor.id) }, onBook = callbacks.onBook)
            }
            HorizontalDivider()
        }
        if (state.loadingMore) {
            item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }
}

private fun FeedItem.has(entryId: Long): Boolean = when (this) {
    is FeedItem.Single -> entry.id == entryId
    is FeedItem.Group -> entries.any { it.id == entryId }
}
