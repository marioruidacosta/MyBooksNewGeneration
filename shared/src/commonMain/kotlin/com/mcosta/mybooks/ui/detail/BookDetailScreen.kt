package com.mcosta.mybooks.ui.detail

import androidx.compose.ui.platform.LocalDensity
import com.mcosta.mybooks.ui.voice.SpokenField
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import com.mcosta.mybooks.physical.findShelf
import com.mcosta.mybooks.ui.formatDate
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.Card
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.physical.ShelfPlaceOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.mcosta.mybooks.ui.components.rememberCoverPhotoChooser
import com.mcosta.mybooks.ui.components.rememberCoverPhotoTaker
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.data.MAX_REVIEW_LENGTH
import com.mcosta.mybooks.data.UP_NEXT_FULL
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.releases.storeLinksFor
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.share.SharingState
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.DeleteBookDialog
import com.mcosta.mybooks.ui.components.rememberUndoOffer
import com.mcosta.mybooks.ui.library.label
import com.mcosta.mybooks.ui.components.RatingStars
import com.mcosta.mybooks.ui.components.StatusSelector
import com.mcosta.mybooks.ui.ebooks.EbookOptions
import com.mcosta.mybooks.ui.physical.PhysicalLibraryViewModel
import com.mcosta.mybooks.ui.physical.PhysicalMessages
import com.mcosta.mybooks.ui.physical.WhereItIsCard
import com.mcosta.mybooks.ui.social.toSuggestedBook
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.SectionName
import com.mcosta.mybooks.ui.look.flushStart
import com.mcosta.mybooks.ui.look.sectionsAreCards
import com.mcosta.mybooks.ui.look.underTabShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    viewModel: BookDetailViewModel,
    onBack: () -> Unit,
    /** Where [onBack] goes, as the webapp says it: "Back to the library", "Back to the shelf"... */
    backLabel: String = "Back to the library",
    onEdit: () -> Unit,
    /** Community sharing: the Review field needs a profile, "Don't share this book" needs sharing on. */
    sharing: SharingState = SharingState(),
    /** Another book (from the author panel and "More by"). */
    onOpenBook: (Long) -> Unit = {},
    /** Description, community reviews and more books by the author; null shows none of them. */
    extras: BookExtrasViewModel? = null,
    /** Sign in to the community (from the reviews' "Join"). */
    onJoin: () -> Unit = {},
    /** A book from "More by …" that isn't in the library, on its own page. */
    onOpenCatalogBook: (AuthorBook) -> Unit = {},
    onOpenPerson: (String) -> Unit = {},
    /** All the books with a tag, or of a series. */
    onOpenTag: (String) -> Unit = {},
    onOpenSeries: (String) -> Unit = {},
    /** Search, with this already in its box (a series' missing books). */
    onSearch: (String) -> Unit = {},
    /** Opens the reader; null where there is no reader (an ebook's options are then hidden). */
    onRead: (() -> Unit)? = null,
    onAddEbookFile: (() -> Unit)? = null,
    /** The library syncs: an ebook whose file isn't here shows as "Ebook on another device". */
    ebookElsewhere: Boolean = false,
    /** Where "Suggest to a friend" sends from; null hides it (it also needs a community profile). */
    suggestServices: com.mcosta.mybooks.social.SocialServices? = null,
    /** The physical library: where this book is; null hides it. */
    physical: PhysicalLibraryViewModel? = null,
    onOpenShelf: (String) -> Unit = {},
    onAddBookcase: () -> Unit = {},
    /** The book was just deleted and this page closes: offers Undo, then deletes it for good. */
    onDeleted: (Book) -> Unit = {},
) {
    var suggesting by remember { mutableStateOf(false) }
    val community by (extras?.community ?: remember { MutableStateFlow<CommunityState>(CommunityState.Hidden) }).collectAsStateWithLifecycle()
    val moreBy by (extras?.moreBy ?: remember { MutableStateFlow<MoreByState?>(null) }).collectAsStateWithLifecycle()
    val friends by (extras?.friends ?: remember { MutableStateFlow(emptyList<com.mcosta.mybooks.social.model.FriendWithBook>()) })
        .collectAsStateWithLifecycle()
    val book by viewModel.book.collectAsStateWithLifecycle()
    val notes by viewModel.notesDraft.collectAsStateWithLifecycle()
    val review by viewModel.reviewDraft.collectAsStateWithLifecycle()
    val shareExcluded by viewModel.shareExcluded.collectAsStateWithLifecycle()
    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val seriesBooks by viewModel.seriesBooks.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val ebook by viewModel.ebook.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val earlier by viewModel.earlierReadings.collectAsStateWithLifecycle()
    var readingSheet by remember { mutableStateOf<ReadingSheet?>(null) }

    LaunchedEffect(deleted) { if (deleted) onBack() }
    val snackbar = remember { SnackbarHostState() }
    val offerUndo = rememberUndoOffer(snackbar)
    val physicalState = physical?.state?.collectAsStateWithLifecycle()?.value
    if (physical != null && physicalState != null) PhysicalMessages(physicalState, physical, snackbar)
    val scope = rememberCoroutineScope()
    val takePhoto = rememberCoverPhotoTaker(
        onPhoto = viewModel::setCover,
        onError = { scope.launch { snackbar.showSnackbar(it) } },
    )
    val choosePhoto = rememberCoverPhotoChooser(
        onPhoto = viewModel::setCover,
        onError = { scope.launch { snackbar.showSnackbar(it) } },
    )
    val delete = { gone: Book -> if (viewModel.delete()) onDeleted(gone) }
    // Save the drafts if the app goes to the background.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.saveNotes(); viewModel.saveReview() }

    val cloth = rememberHeaderCloth()
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                block = false,
                behind = { cloth.behind(book?.title) },
                title = {},
                navigationIcon = {
                    TextButton(onClick = onBack) { Text(backLabel) }
                },
                actions = {
                    IconButton(onClick = { viewModel.saveNotes(); viewModel.saveReview(); onEdit() }) { Icon(Icons.Filled.Edit, "Edit") }
                    IconButton(
                        onClick = { scope.launch { if (viewModel.hasReadingData()) confirmDelete = true else book?.let(delete) } },
                        enabled = book != null,
                    ) { Icon(Icons.Filled.Delete, "Delete") }
                },
            )
        },
    ) { padding ->
        val b = book
        if (b == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (!deleted) CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(cloth.scroll),
        ) {
            val author by viewModel.author.collectAsStateWithLifecycle()
            val facts by viewModel.facts.collectAsStateWithLifecycle()
            BookHeader(
                b.coverUrl, b.title, b.authors, bookDetails(b), author, onAuthorShown = viewModel::loadAuthor, onOpenBook = onOpenBook,
                onAddPhoto = takePhoto, onChoosePhoto = choosePhoto, shareKey = "book-${b.id}",
                facts = facts?.let { factRows(it, b.title) }.orEmpty(), factsUrl = facts?.pageUrl, onDetailsShown = viewModel::loadFacts, cloth = cloth,
            )
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (b.coverUrl.isNullOrBlank()) {
                    LaunchedEffect(b.id) { viewModel.loadCoverSuggestion() }
                    val suggestion by viewModel.coverSuggestion.collectAsStateWithLifecycle()
                    val suggestionError by viewModel.coverSuggestionError.collectAsStateWithLifecycle()
                    suggestion?.let { SuggestedCoverCard(it, b.title, b.authors, suggestionError, viewModel::useSuggestedCover) }
                }
                fun setStatus(status: ReadingStatus, message: String) =
                    viewModel.setStatus(status) { undo -> scope.launch { if (offerUndo(message)) undo() } }
                StatusSelector(b.status, { setStatus(it, "Status changed to ${it.label()}.") }, Modifier.fillMaxWidth())
                if (b.status == ReadingStatus.READ) Button(
                    onClick = { setStatus(ReadingStatus.READING, "Reading it again") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Read again") }
                val inUpNext by viewModel.inUpNext.collectAsStateWithLifecycle()
                inUpNext?.let { chosen ->
                    OutlinedButton(
                        onClick = {
                            viewModel.changeUpNext {
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar(UP_NEXT_FULL)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (chosen) "Remove from Up next" else "Add to Up next") }
                }
                val isEbook by viewModel.isEbook.collectAsStateWithLifecycle()
                isEbook?.let { asEbook ->
                    WhereItIsCard(
                        b, asEbook, fileHere = ebook?.fileOnPhone == true,
                        shelf = if (physical == null || physicalState == null) null else ({
                            ShelfPlaceOf(
                                b, physicalState.bookcases, physical::booksOn,
                                onChoose = { physical.place(listOf(b.id), it) },
                                onTakeOff = { physical.takeOff(b.id) },
                                onOpenShelf = onOpenShelf,
                                onAddBookcase = onAddBookcase,
                            )
                        }),
                        ebookOptions = onAddEbookFile?.let { add ->
                            { EbookOptions(ebook, onRead, onAdd = add, onRemove = viewModel::removeEbook, elsewhere = ebookElsewhere) }
                        },
                        onPaper = if (viewModel.canChoose) viewModel::choosePaper else null,
                        onEbook = if (!viewModel.canChoose) null else ({
                            val onAShelf = physicalState?.bookcases?.findShelf(b.shelfId) != null
                            viewModel.chooseEbook { undo ->
                                if (onAShelf) scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    val result = snackbar.showSnackbar("Taken off the shelf", actionLabel = "Undo", duration = SnackbarDuration.Short)
                                    if (result == SnackbarResult.ActionPerformed) undo()
                                }
                            }
                        }),
                    )
                }
                if (suggestServices != null && sharing.hasProfile) {
                    OutlinedButton(onClick = { suggesting = true }, modifier = Modifier.fillMaxWidth()) { Text("Suggest to a friend") }
                }
                SectionCard("Your score") { RatingStars(b.rating, onRate = viewModel::rate, modifier = Modifier.flushStart(10.dp), size = 32.dp) }
                val progress = b.status == ReadingStatus.READING || b.status == ReadingStatus.DID_NOT_FINISH
                if (progress || b.status == ReadingStatus.READ || earlier.isNotEmpty()) SectionCard(if (b.status == ReadingStatus.DID_NOT_FINISH) "Where you stopped" else "Reading") {
                    if (progress) ReadingSection(b, viewModel)
                    Readings(b, earlier) { readingSheet = it }
                }
                if (b.status == ReadingStatus.WISHLIST) {
                    val stores = remember(b.isbn, b.title, b.authors) { storeLinksFor(b.isbn, b.title, b.authors) }
                    WhereToBuy(stores, byIsbn = b.isbn != null, onCantOpen = { scope.launch { snackbar.showSnackbar("No app can open this link") } })
                }
                SeriesSection(b, seriesBooks, onOpenBook, onOpenSeries, onSearch)
                TagsSection(b, allTags, onAdd = viewModel::addTag, onRemove = viewModel::removeTag, onOpen = onOpenTag)
                if (b.status != ReadingStatus.WISHLIST || b.lentTo != null) LoanSection(b, onLend = viewModel::lend, onReturned = viewModel::returned)
                b.description?.takeIf { it.isNotBlank() }?.let { SectionCard("Description") { Description(it) } }
                if (community != CommunityState.Hidden && extras != null) {
                    SectionCard("Community reviews") {
                        CommunityReviews(community, extras::retryCommunity, extras::moreReviews, onJoin, onOpenPerson)
                    }
                }
                if (friends.isNotEmpty()) {
                    SectionCard("Friends who have this book") { FriendsWithBookSection(friends, onOpenPerson) }
                }
                QuotesSection(
                    b, quotes,
                    onAdd = viewModel::addQuote,
                    onUpdate = viewModel::updateQuote,
                    onDelete = { quote ->
                        viewModel.deleteQuote(quote)
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            if (snackbar.showSnackbar("Quote deleted", actionLabel = "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                viewModel.restoreQuote(quote)
                            }
                        }
                    },
                    onMessage = { scope.launch { snackbar.showSnackbar(it) } },
                )
                SectionCard("Notes") {
                    SpokenField("Speak your notes", notes, viewModel::editNotes, onDone = viewModel::saveNotes) { trailing ->
                        OutlinedTextField(
                            value = notes,
                            onValueChange = viewModel::editNotes,
                            placeholder = { Text("Private: only you see them") },
                            trailingIcon = trailing,
                            minLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { if (!it.isFocused) viewModel.saveNotes() },
                        )
                    }
                }
                if (sharing.hasProfile || sharing.activeOwner != null) SectionCard("Sharing") {
                    if (sharing.hasProfile) {
                        SpokenField(
                            "Speak your review", review, viewModel::editReview, MAX_REVIEW_LENGTH, onDone = viewModel::saveReview,
                            below = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() } + 4.dp,
                        ) { trailing ->
                            OutlinedTextField(
                                value = review,
                                onValueChange = viewModel::editReview,
                                label = { Text("Review (shared with friends)") },
                                supportingText = { Text("${review.length} / $MAX_REVIEW_LENGTH") },
                                trailingIcon = trailing,
                                minLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { if (!it.isFocused) viewModel.saveReview() },
                            )
                        }
                    }
                    if (sharing.activeOwner != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Don't share this book", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Switch(checked = shareExcluded, onCheckedChange = viewModel::setShareExcluded)
                        }
                    }
                }
                moreBy?.let { MoreByRow(it, onOpenBook, onShow = onOpenCatalogBook, edgePadding = 0.dp) }
                Text(
                    "Added ${formatDate(b.dateAdded)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
        }
    }

    val suggestedBook = book
    if (suggesting && suggestServices != null && suggestedBook != null) {
        com.mcosta.mybooks.ui.social.SuggestBookSheet(
            suggestedBook.toSuggestedBook(),
            suggestServices,
            onDone = { message -> suggesting = false; scope.launch { snackbar.showSnackbar(message) } },
            onDismiss = { suggesting = false },
        )
    }
    readingSheet?.let { open ->
        val close = { readingSheet = null }
        ReadingDaysSheet(
            open.reading,
            // A Read book has been read at least once.
            canDelete = earlier.isNotEmpty(),
            onSave = { viewModel.saveReading(open.reading, it); close() },
            onDelete = {
                val gone = open.reading
                close()
                if (gone != null) {
                    viewModel.deleteReading(gone)
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar("Reading deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                        if (result == SnackbarResult.ActionPerformed) viewModel.saveReading(null, gone)
                    }
                }
            },
            onDismiss = close,
        )
    }
    if (confirmDelete) DeleteBookDialog(onDelete = { confirmDelete = false; book?.let(delete) }, onDismiss = { confirmDelete = false })
}

/** A titled card holding one part of the book page. */
@Composable
internal fun SectionCard(title: String, content: @Composable () -> Unit) {
    val cards = sectionsAreCards
    Column {
        if (cards) SectionName(title, MaterialTheme.typography.titleMedium)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = underTabShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!cards) Text(title, style = MaterialTheme.typography.titleMedium)
                content()
            }
        }
    }
}

@Composable
internal fun Description(text: String) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.clickable { expanded = !expanded }) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (!expanded) Text("More", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
    }
}
