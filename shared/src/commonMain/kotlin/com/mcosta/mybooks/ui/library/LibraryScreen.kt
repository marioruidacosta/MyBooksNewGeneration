package com.mcosta.mybooks.ui.library

import com.mcosta.mybooks.ui.components.OwlMascot
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.FilterChip
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.domain.BookFilter
import com.mcosta.mybooks.ui.formatDate
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.DeleteBookDialog
import com.mcosta.mybooks.ui.components.rememberUndoOffer
import com.mcosta.mybooks.ui.components.SyncRefreshBox
import com.mcosta.mybooks.ui.components.RatingStars
import com.mcosta.mybooks.ui.look.DropdownMenu
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.voice.ListeningPanel
import com.mcosta.mybooks.ui.voice.ListeningState
import com.mcosta.mybooks.ui.voice.ListeningStrip
import com.mcosta.mybooks.ui.voice.MicButton
import com.mcosta.mybooks.ui.voice.SpeechProblemText
import com.mcosta.mybooks.ui.voice.VoiceAct
import com.mcosta.mybooks.ui.voice.VoiceCardView
import com.mcosta.mybooks.ui.voice.VoiceDone
import com.mcosta.mybooks.ui.voice.VoiceViewModel
import com.mcosta.mybooks.ui.voice.rememberListening
import com.mcosta.mybooks.ui.voice.voiceCard
import com.mcosta.mybooks.voice.Heard
import com.mcosta.mybooks.voice.commandIn
import com.mcosta.mybooks.voice.withoutStop
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.launch
import com.mcosta.mybooks.ui.components.motionItem
import com.mcosta.mybooks.ui.sharedCover
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.coverShadow
import com.mcosta.mybooks.ui.look.coverShape

fun ReadingStatus?.label() = when (this) {
    null -> "All"
    ReadingStatus.READING -> "Reading"
    ReadingStatus.TO_READ -> "To read"
    ReadingStatus.READ -> "Read"
    ReadingStatus.DID_NOT_FINISH -> "Did not finish"
    ReadingStatus.WISHLIST -> "To buy"
}

/** One shelf's books (the view model's section), with search and that shelf's own sort. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    title: String,
    /** Null when opened from the bottom bar: no back arrow. */
    onOpenBook: (Long) -> Unit,
    /** Opened from the home screen's search: the search box takes the keyboard. */
    focusSearch: Boolean = false,
    /** The Search tab: New in Portugal and public sources are searched too, each source in its own group. */
    outside: OutsideSearchViewModel? = null,
    onOpenRelease: (month: String, id: String) -> Unit = { _, _ -> },
    onOpenCatalogBook: (AuthorBook) -> Unit = {},
    onAddYourself: (isbn: String?) -> Unit = {},
    /** The Search tab: what is said can also be a command; null has no microphone. */
    voice: VoiceViewModel? = null,
    onOpenShelf: (String) -> Unit = {},
    /** Pull-to-refresh: syncs the library now; null while sync is off (no pull-to-refresh). */
    onRefresh: (suspend () -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(state.query) }
    /** The words were spoken: they can ask for something, also once corrected. Typed ones are always a search. */
    var spoken by rememberSaveable { mutableStateOf(false) }
    val voiceLibrary = voice?.library?.collectAsStateWithLifecycle()?.value
    var listening: ListeningState? = null
    if (voice != null) listening = rememberListening { text, final ->
        query = if (final) withoutStop(text) else text
        if (final) {
            spoken = true
            viewModel.setQuery(query)
            // What is said while it asks to confirm is no answer.
            if (voiceLibrary != null && commandIn(query, voiceLibrary.books) != null) listening?.pause()
        }
    }
    // Another language starts again: a phrase half said is dropped.
    LaunchedEffect(listening?.language) { if (listening?.on == true) query = state.query }
    val command = remember(spoken, listening?.on, query, voiceLibrary?.books) {
        if (spoken && listening?.on == false && voiceLibrary != null) commandIn(query, voiceLibrary.books) else null
    }
    if (outside != null) {
        val searched = when {
            command != null -> (command as? Heard.Add)?.title.orEmpty()
            else -> state.query
        }
        LaunchedEffect(searched) { outside.onQuery(searched) }
    }
    /** Searches for these words, as if they had been typed. */
    val searchFor = { words: String ->
        spoken = false
        query = words
        viewModel.setQuery(words)
    }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var searchFocused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (focusSearch && !searchFocused) {
            searchFocused = true
            searchFocus.requestFocus()
        }
    }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val offerUndo = rememberUndoOffer(snackbar)
    /** Swipes: right marks Read (or To read), left deletes; both offer Undo. */
    val onSwipeRight = { book: Book ->
        viewModel.swipeStatus(book)
        scope.launch {
            val moved = if (swipeTarget(book) == ReadingStatus.READ) "Marked as Read" else "Moved to To read"
            if (offerUndo(moved)) viewModel.undoStatus(book)
        }
        Unit
    }
    /** A spoken command was done: the search starts afresh, and it can be taken back. */
    val onSpokenDone = { done: VoiceDone, listensOn: Boolean ->
        searchFor("")
        if (listensOn) listening?.resume()
        scope.launch {
            val undo = done.undo
            if (undo == null) snackbar.showSnackbar(done.message)
            else if (offerUndo(done.message)) undo()?.let { snackbar.showSnackbar(it) }
        }
        Unit
    }
    var confirmDelete by remember { mutableStateOf<Book?>(null) }
    val delete = { book: Book ->
        viewModel.hide(book.id)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar("Deleted “${book.title}”", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(book.id) else viewModel.delete(book.id)
        }
        Unit
    }
    val onSwipeLeft = { book: Book ->
        scope.launch { if (viewModel.hasReadingData(book.id)) confirmDelete = book else delete(book) }
        Unit
    }
    confirmDelete?.let { book -> DeleteBookDialog(onDelete = { confirmDelete = null; delete(book) }, onDismiss = { confirmDelete = null }) }
    // A new order or tab starts at the top. Otherwise the list keeps the book that was on top in view, and a
    // reversed order moves it to the end, so the list seemed not to change. Saved so coming back from a book
    // keeps the place.
    val shown = "${state.tab}/${state.sort.encode()}"
    var lastShown by rememberSaveable { mutableStateOf(shown) }
    LaunchedEffect(shown) {
        if (shown != lastShown) {
            lastShown = shown
            listState.scrollToItem(0)
            gridState.scrollToItem(0)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(title) },
                actions = {
                    if (state.filter is BookFilter.Tag) {
                        IconButton(onClick = {
                            // Decided before the change: by the time the message shows, the state has already flipped.
                            val pin = !state.pinned
                            viewModel.setPinned(pin)
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                snackbar.showSnackbar(if (pin) "Shown on Home" else "Removed from Home")
                            }
                        }) {
                            if (state.pinned) Icon(Icons.Filled.PushPin, "Remove from Home") else Icon(Icons.Outlined.PushPin, "Show on Home")
                        }
                    }
                    IconButton(onClick = { viewModel.setGrid(!state.grid) }) {
                        if (state.grid) Icon(Icons.AutoMirrored.Filled.ViewList, "Show as list") else Icon(Icons.Filled.GridView, "Show as grid")
                    }
                    if (state.sortable) Box {
                        IconButton(onClick = { sortMenuOpen = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            for (order in state.sorts) {
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    leadingIcon = { if (order == state.sort.order) Icon(Icons.Filled.Check, "Selected") },
                                    onClick = { sortMenuOpen = false; viewModel.setSort(order) },
                                )
                            }
                            HorizontalDivider()
                            for (descending in listOf(false, true)) {
                                val order = state.sort.order
                                DropdownMenuItem(
                                    text = { Text(if (descending) order.descending else order.ascending) },
                                    leadingIcon = { if (descending == state.sort.descending) Icon(Icons.Filled.Check, "Selected") },
                                    onClick = { sortMenuOpen = false; viewModel.setDescending(descending) },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    listening?.cancel()
                    if (it.isEmpty()) spoken = false
                    query = it
                    viewModel.setQuery(it)
                },
                placeholder = { Text(if (listening?.on == true) "Listening…" else "Search title, author or ISBN") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = listening?.let {
                    {
                        MicButton(it.on, "Speak") {
                            if (it.on) it.stop() else {
                                searchFor("")
                                // Speaking needs no keyboard.
                                focus.clearFocus()
                                it.start()
                            }
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp).focusRequester(searchFocus),
            )
            SpeechProblemText(listening?.problem, Modifier.padding(horizontal = 16.dp))
            if (listening?.on == true) {
                if (state.query.isBlank()) {
                    ListeningPanel(listening)
                    return@Column
                }
                ListeningStrip(listening, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            }
            if (command != null && voice != null && voiceLibrary != null) {
                var chosen by rememberSaveable(query) { mutableStateOf<Long?>(null) }
                val found = outside?.state?.collectAsStateWithLifecycle()?.value ?: OutsideSearchState()
                VoiceCardView(voiceCard(command, voiceLibrary, chosen, found), onChoose = { chosen = it }, onAct = { act ->
                    when (act) {
                        is VoiceAct.Search -> {
                            searchFor(act.words)
                            listening?.resume()
                        }
                        is VoiceAct.Open -> onOpenBook(act.id)
                        is VoiceAct.OpenShelf -> onOpenShelf(act.shelfId)
                        is VoiceAct.Update -> voice.update(act) { onSpokenDone(it, true) }
                        // "Finished!" opens over the search.
                        is VoiceAct.Finish -> voice.finish(act) { onSpokenDone(it, false) }
                        is VoiceAct.Add -> voice.add(act) { onSpokenDone(it, true) }
                        is VoiceAct.Retry -> outside?.retry(act.section)
                    }
                })
                return@Column
            }
            if (state.tags.isNotEmpty()) TagChips(state.tags, state.tag, viewModel::chooseTag)
            if (outside != null && query.isNotBlank()) {
                val outsideState by outside.state.collectAsStateWithLifecycle()
                // A new query shows the first few library matches again.
                var libraryExpanded by rememberSaveable(state.query) { mutableStateOf(false) }
                OutsideResults(
                    outsideState,
                    library = state.books,
                    libraryExpanded = libraryExpanded,
                    onShowAllLibrary = { libraryExpanded = true },
                    libraryRow = { book ->
                        SwipeRow(book, onSwipeRight = { onSwipeRight(book) }, onSwipeLeft = { onSwipeLeft(book) }) {
                            BookRow(book, onClick = { onOpenBook(book.id) })
                        }
                    },
                    onRetry = outside::retry,
                    onOpenRelease = onOpenRelease,
                    onOpenCatalogBook = onOpenCatalogBook,
                    onAddYourself = onAddYourself,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (state.books.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (query.isBlank()) OwlMascot()
                        Text(if (query.isBlank()) "No books here yet. Add one on Home, with the + button." else "No books match", Modifier.padding(horizontal = 16.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            } else SyncRefreshBox(onRefresh, Modifier.fillMaxSize()) {
                if (state.grid) {
                    LazyVerticalGrid(
                        GridCells.Fixed(3),
                        state = gridState,
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.books, key = { it.id }) { book -> GridCell(book, onClick = { onOpenBook(book.id) }, modifier = motionItem()) }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        items(state.books, key = { it.id }) { book ->
                            SwipeRow(book, modifier = motionItem(), onSwipeRight = { onSwipeRight(book) }, onSwipeLeft = { onSwipeLeft(book) }) {
                                BookRow(book, onClick = { onOpenBook(book.id) }, showSeriesNumber = state.filter is BookFilter.Series)
                            }
                            HorizontalDivider()
                        }
                        item { Spacer(Modifier.height(88.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookRow(book: Book, onClick: () -> Unit, showSeriesNumber: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book.coverUrl, Modifier.width(48.dp).height(72.dp), title = book.title, authors = book.authors, shareKey = "book-${book.id}")
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (showSeriesNumber && book.seriesNumber != null) {
                Text("#${book.seriesNumber}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            book.lentTo?.let {
                Text(
                    lentText(it, book.lentOn),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (book.authors.isNotBlank()) {
                Text(
                    book.authors,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            book.publisher?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (book.rating != null) RatingStars(book.rating, onRate = null, size = 16.dp)
            if (book.status == ReadingStatus.READING && book.progressPercent != null) {
                LinearProgressIndicator(
                    progress = { book.progressPercent / 100f },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
    }
}

/** "Lent to Ana since 4 Nov 2026". */
fun lentText(person: String, since: Long?): String = "Lent to $person" + (since?.let { " since ${formatDate(it)}" } ?: "")

/** A shelf's tags as chips; choosing one shows only its books, choosing it again shows them all. */
@Composable
private fun TagChips(tags: List<String>, chosen: String?, onChoose: (String?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(tags, key = { it.lowercase() }) { tag ->
            val selected = tag.equals(chosen, ignoreCase = true)
            FilterChip(
                selected = selected,
                onClick = { onChoose(if (selected) null else tag) },
                label = { Text(tag) },
                leadingIcon = if (selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

/** A list row that swipes: right for [onSwipeRight] (Read, or To read), left for [onSwipeLeft] (delete). */
@Composable
private fun SwipeRow(book: Book, onSwipeRight: () -> Unit, onSwipeLeft: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val swipe = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = swipe,
        modifier = modifier,
        backgroundContent = {
            val right = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val left = swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val color = when {
                right -> MaterialTheme.colorScheme.primaryContainer
                left -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surface
            }
            Row(
                Modifier.fillMaxSize().background(color).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (left) Arrangement.End else Arrangement.Start,
            ) {
                when {
                    right -> {
                        val toRead = swipeTarget(book) == ReadingStatus.TO_READ
                        Icon(if (toRead) Icons.Filled.Bookmark else Icons.Filled.Done, null)
                        Text(if (toRead) "  To read" else "  Read", style = MaterialTheme.typography.labelLarge)
                    }
                    left -> {
                        Text("Delete  ", style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.Filled.Delete, null)
                    }
                }
            }
        },
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> onSwipeRight()
                SwipeToDismissBoxValue.EndToStart -> onSwipeLeft()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            // The row slides back: a status change keeps it (or moves it to another shelf); a deletion hides it.
            scope.launch { swipe.reset() }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) { content() }
    }
}

/** A cover in the grid, with its title below. */
@Composable
private fun GridCell(book: Book, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The whole card (cover and shadow) moves into the book page.
        Surface(shape = coverShape(), modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).sharedCover("book-${book.id}").coverShadow(3.dp)) {
            BookCover(book.coverUrl, Modifier.fillMaxSize(), title = book.title, authors = book.authors)
        }
        Text(book.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (book.rating != null) RatingStars(book.rating, onRate = null, size = 12.dp)
    }
}
