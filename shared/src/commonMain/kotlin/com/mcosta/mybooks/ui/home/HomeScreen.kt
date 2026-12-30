package com.mcosta.mybooks.ui.home

import com.mcosta.mybooks.ui.look.errorLine
import com.mcosta.mybooks.ui.look.factStyle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import com.mcosta.mybooks.APP_NAME
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import com.mcosta.mybooks.ui.look.AlertDialog
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.DropdownMenu
import com.mcosta.mybooks.ui.look.ElevatedCard
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.OutlinedCard
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.look.segmentShape
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mcosta.mybooks.ui.social.LocalMeButton
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.activity.ActivityFocus
import com.mcosta.mybooks.ui.activity.countText
import com.mcosta.mybooks.ui.activity.focus
import com.mcosta.mybooks.ui.activity.text
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.OwlTitle
import com.mcosta.mybooks.ui.components.wordmarkColor
import com.mcosta.mybooks.ui.theme.LocalLook
import com.mcosta.mybooks.ui.components.SyncRefreshBox
import com.mcosta.mybooks.ui.components.ProgressField
import com.mcosta.mybooks.ui.components.CoverFan
import com.mcosta.mybooks.ui.components.CoverRef
import com.mcosta.mybooks.ui.detail.progressText
import com.mcosta.mybooks.ui.library.label
import com.mcosta.mybooks.ui.components.animatedProgress
import com.mcosta.mybooks.ui.sharedCover
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.style.TextAlign
import com.mcosta.mybooks.ui.components.OwlMascot
import com.mcosta.mybooks.ui.look.FloatingActionButton
import com.mcosta.mybooks.ui.look.SectionName
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.ledge
import com.mcosta.mybooks.ui.look.sectionCard
import com.mcosta.mybooks.ui.look.sectionsAreCards
import com.mcosta.mybooks.ui.look.underName
import com.mcosta.mybooks.ui.theme.LocalLookFonts
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.components.wordmark
import com.mcosta.mybooks.data.Look
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.coverShadow

/** An empty library: how to put the first books in (as the website's library page). */
@Composable
private fun FirstBooks(arriving: Boolean, onScan: () -> Unit, onImport: () -> Unit, onSearch: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OwlMascot()
        if (arriving) {
            Text("Getting your library…", style = MaterialTheme.typography.titleLarge)
            return@Column
        }
        Text("Add your first books", style = MaterialTheme.typography.titleLarge)
        Text(
            "Scan their barcodes, import your library from Goodreads or a backup, or search by title or author.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        // Wraps: with large text the three don't fit side by side on a narrow phone.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Button(onClick = onScan) { Text("Scan") }
            OutlinedButton(onClick = onImport) { Text("Import") }
            if (onSearch != null) OutlinedButton(onClick = onSearch) { Text("Search") }
        }
    }
}

/** The sheet open over the question asked after a break. */
private enum class Answering { PAGE, DAY }

/** A shelf's name on the home screen. */
fun ReadingStatus?.shelfLabel(): String = if (this == null) "All books" else label()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenBook: (Long) -> Unit,
    /** A shelf's list ([ReadingStatus] null is All books). */
    onOpenShelf: (ReadingStatus?) -> Unit,
    /** The reading activity, on a card's challenge (null: today's). */
    onOpenReadingActivity: (ActivityFocus?) -> Unit,
    /** Search, from the top bar; null hides it. */
    onOpenSearch: (() -> Unit)? = null,
    /** The notifications bell, left of Search; null hides it. */
    bell: (@Composable () -> Unit)? = null,
    onAddManually: () -> Unit,
    /** Paste a list of ISBNs; left out, the menu hasn't it. */
    onPasteIsbns: (() -> Unit)? = null,
    /** Scan books, one or several in a row. */
    onScan: () -> Unit,
    /** A pinned tag's books. */
    onOpenTag: (String) -> Unit = {},
    /** The books lent out. */
    onOpenLent: () -> Unit = {},
    /** Add the books on a shelf from a photo of their spines; null where spines can't be read. */
    onPhotographShelf: (() -> Unit)? = null,
    /** Pick an EPUB or PDF from the phone, and Free classics; null where there is no reader. */
    onAddEbook: (() -> Unit)? = null,
    onClassics: (() -> Unit)? = null,
    /** Pull-to-refresh: syncs the library now; null while sync is off (no pull-to-refresh). */
    onRefresh: (suspend () -> Unit)? = null,
    /** Why the phone's library is shown instead of the account's ("Couldn't open your library…"); null when it isn't. */
    openFailure: String? = null,
    /** Settings → Account, from [openFailure]'s banner; null where there is none. */
    onOpenAccount: (() -> Unit)? = null,
    /** The page that imports a Goodreads file or a backup, from an empty library. */
    onImport: () -> Unit = {},
    /** The account's library is on its way: an empty one isn't called empty yet. */
    arriving: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var addMenuOpen by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf<Book?>(null) }
    val progressError by viewModel.progressError.collectAsStateWithLifecycle()
    val finishPrompt by viewModel.finishPrompt.collectAsStateWithLifecycle()
    val asked by viewModel.asking.collectAsStateWithLifecycle()
    var answering by rememberSaveable { mutableStateOf<Answering?>(null) }
    val scope = rememberCoroutineScope()
    /** Says so, with Undo: [before] is the book as it was. */
    fun statusChanged(before: Book, now: ReadingStatus) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar("Status changed to ${now.label()}.", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(before)
        }
    }
    val onStopped = {
        viewModel.stopped()?.let { statusChanged(it, ReadingStatus.DID_NOT_FINISH) }
        Unit
    }
    var nextSheet by rememberSaveable { mutableStateOf<NextSheet?>(null) }
    var nextBook by rememberSaveable { mutableStateOf<Long?>(null) }

    val style = LocalLookStyle.current
    Scaffold(
        topBar = {
            // As the webapp's bar: a 48 high row over a thin line, the name set as its wordmark.
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OwlTitle()
                            Spacer(Modifier.width(8.dp))
                            Text(APP_NAME, style = wordmark(LocalLook.current, LocalLookFonts.current), color = style?.word ?: wordmarkColor(LocalLook.current, MaterialTheme.colorScheme))
                        }
                    },
                    actions = {
                        bell?.invoke()
                        if (onOpenSearch != null) IconButton(onClick = onOpenSearch) { Icon(Icons.Filled.Search, "Search") }
                        LocalMeButton.current?.invoke()
                    },
                    expandedHeight = 48.dp,
                    block = false,
                )
                if (style == null) HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            Box {
                FloatingActionButton(onClick = { addMenuOpen = true }) { Icon(Icons.Filled.Add, "Add book") }
                DropdownMenu(expanded = addMenuOpen, onDismissRequest = { addMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Scan books") },
                        leadingIcon = { Icon(Icons.Filled.QrCodeScanner, null) },
                        onClick = { addMenuOpen = false; onScan() },
                    )
                    onPhotographShelf?.let { photograph ->
                        DropdownMenuItem(
                            text = { Text("Photograph a shelf") },
                            leadingIcon = { Icon(Icons.Filled.PhotoCamera, null) },
                            onClick = { addMenuOpen = false; photograph() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Enter manually") },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        onClick = { addMenuOpen = false; onAddManually() },
                    )
                    onPasteIsbns?.let { paste ->
                        DropdownMenuItem(
                            text = { Text("Paste ISBNs") },
                            leadingIcon = { Icon(Icons.Filled.ContentPaste, null) },
                            onClick = { addMenuOpen = false; paste() },
                        )
                    }
                    if (onAddEbook != null) DropdownMenuItem(
                        text = { Text("Add an ebook") },
                        leadingIcon = { Icon(Icons.Filled.FileOpen, null) },
                        onClick = { addMenuOpen = false; onAddEbook() },
                    )
                    if (onClassics != null) DropdownMenuItem(
                        text = { Text("Free classics") },
                        leadingIcon = { Icon(Icons.Filled.AutoStories, null) },
                        onClick = { addMenuOpen = false; onClassics() },
                    )
                }
            }
        },
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        SyncRefreshBox(onRefresh, Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (openFailure != null) {
                    item(key = "openFailure") { OpenFailureBanner(openFailure, onOpenAccount) }
                }
                item {
                    ActivityCarousel(state.cards, onClick = { onOpenReadingActivity(it.focus(state.year)) }, modifier = if (style?.look == Look.PAPERBACK) Modifier else Modifier.padding(top = 16.dp))
                }
                if (state.empty) item(key = "firstBooks") {
                    FirstBooks(arriving, onScan, onImport, onOpenSearch, Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
                }
                asked?.let {
                    item(key = "welcomeBack") {
                        WelcomeBackCard(it, { answering = Answering.PAGE }, { answering = Answering.DAY }, onStopped, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
                    }
                }
                if (!state.empty) item {
                    if (state.reading.isEmpty()) {
                        SectionTitle("Reading now")
                    } else {
                        SectionTitle("Reading now", onClick = { onOpenShelf(ReadingStatus.READING) })
                    }
                }
                if (!state.empty) item {
                    if (state.reading.isEmpty()) {
                        OutlinedCard(
                            onClick = { onOpenShelf(ReadingStatus.TO_READ) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        ) {
                            Text(
                                "Nothing on the go. Pick your next book from To read.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        ReadingRow {
                            items(state.reading, key = { it.id }) { book -> ReadingCard(book, onClick = { onOpenBook(book.id) }, onUpdate = { updating = book }) }
                        }
                    }
                }
                if (state.upNext.isNotEmpty() || state.canChoose) item(key = "upNext") {
                    UpNextSection(
                        state.upNext, state.canChoose, onBook = { nextBook = it.id; nextSheet = NextSheet.BOOK },
                        onEdit = { nextSheet = NextSheet.EDIT }, onChoose = { nextSheet = NextSheet.CHOOSE },
                    )
                }
                if (state.ideas.isNotEmpty()) item(key = "shelfIdeas") {
                    ShelfIdeas(state.ideas, onOpen = { onOpenBook(it.id) }, onAdd = { viewModel.addToUpNext(it.id) })
                }
                item { SectionTitle("Shelves") }
                val last = state.shelves.size + state.tags.size + (if (state.lent != null) 1 else 0) - 1
                itemsIndexed(state.shelves, key = { _, it -> it.status?.name ?: "ALL" }) { i, shelf ->
                    ShelfRow(shelf, Modifier.shelfCard(i, last), onClick = { onOpenShelf(shelf.status) })
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
                itemsIndexed(state.tags, key = { _, it -> "tag:" + it.name.lowercase() }) { i, tag ->
                    ShelfRow(tag.name, tag.count, tag.covers, Modifier.shelfCard(state.shelves.size + i, last), onClick = { onOpenTag(tag.name) })
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
                state.lent?.let { lent ->
                    item(key = "lent") { ShelfRow(lent.name, lent.count, lent.covers, Modifier.shelfCard(last, last), onClick = onOpenLent) }
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }

    asked?.book?.let { book ->
        val close = { answering = null; viewModel.clearProgressError() }
        when (answering) {
            Answering.PAGE -> PageNowSheet(
                book, progressError, onType = viewModel::clearProgressError,
                onSave = { input, byPages -> if (viewModel.stillReading(input, byPages)) close() },
                onSame = { viewModel.noChange(); close() }, onDismiss = close,
            )
            Answering.DAY -> WhenFinishedSheet(book, viewModel::now, onFinished = { viewModel.finished(it); close() }, onDismiss = close)
            null -> Unit
        }
    }
    nextSheet?.let { sheet ->
        NextSheets(
            sheet, state.upNext.find { it.id == nextBook }, state.upNext, state.canChoose, viewModel, onOpen = { nextSheet = it },
            onStart = { statusChanged(viewModel.startReading(it), ReadingStatus.READING) }, onOpenBook = onOpenBook,
        )
    }
    updating?.let { book ->
        ProgressSheet(
            book,
            error = progressError,
            onSave = { input, byPages -> if (viewModel.updateProgress(book.id, input, byPages)) updating = null },
            onDismiss = { updating = null; viewModel.clearProgressError() },
        )
    }
    finishPrompt?.let { book ->
        AlertDialog(
            onDismissRequest = viewModel::dismissFinish,
            title = { Text("Finished?") },
            text = { Text("You're at the end of “${book.title}”. Mark it as Read, finished today?") },
            confirmButton = { TextButton(onClick = viewModel::markFinished) { Text("Mark as Read") } },
            dismissButton = { TextButton(onClick = viewModel::dismissFinish) { Text("Not yet") } },
        )
    }
}

/** [text] above the library while the account's library can't be opened; tapping it opens [onClick] (Account). */
@Composable
private fun OpenFailureBanner(text: String, onClick: (() -> Unit)?) {
    val modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
    val content: @Composable () -> Unit = {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error, textDecoration = errorLine,
            modifier = Modifier.padding(16.dp),
        )
    }
    if (onClick != null) OutlinedCard(onClick = onClick, modifier = modifier) { content() } else OutlinedCard(modifier) { content() }
}

/** Home's headings, as the webapp's (theme.css h2 on its home page): the serif, semi-bold, 18, in the look's ink. */
internal val SectionHeading = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.01).em)

/** [SectionHeading] in the look's typeface. */
internal val sectionHeading: TextStyle
    @Composable get() = LocalLookFonts.current?.let { SectionHeading.copy(fontFamily = it.head, fontSize = 18.sp * it.scale, letterSpacing = it.spacing) } ?: SectionHeading

/** A section heading; with [onClick] it opens the section's full list. */
@Composable
internal fun SectionTitle(text: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = underName(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionName(text, sectionHeading)
        Spacer(Modifier.weight(1f))
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "See all")
    }
}

private val READING_COVER = 168.dp

/** The books being read, side by side: on an index card in Card Catalogue, on a walnut shelf in Reading Room. */
@Composable
private fun ReadingRow(books: LazyListScope.() -> Unit) {
    val look = LocalLookStyle.current?.look
    val back = when (look) {
        Look.CARD_CATALOGUE -> Modifier.padding(horizontal = 16.dp).sectionCard().padding(vertical = 14.dp)
        Look.READING_ROOM -> Modifier.drawBehind { ledge(Offset(0f, READING_COVER.toPx()), size.width) }
        else -> Modifier
    }
    LazyRow(back.fillMaxWidth(), contentPadding = PaddingValues(horizontal = if (look == Look.CARD_CATALOGUE) 14.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), content = books)
}

/** The shelves are the lines of one index card in Card Catalogue: this is line [at] of [last]. */
@Composable
private fun Modifier.shelfCard(at: Int, last: Int): Modifier {
    if (!sectionsAreCards) return this
    val round = 6.dp
    val shape = RoundedCornerShape(0.dp, if (at == 0) round else 0.dp, if (at == last) round else 0.dp, if (at == last) round else 0.dp)
    return padding(horizontal = 16.dp).background(MaterialTheme.colorScheme.surfaceContainerLow, shape)
}

/** A book being read: a large cover, its title and progress, each at the same height on every card, as on the website. */
@Composable
private fun ReadingCard(book: Book, onClick: () -> Unit, onUpdate: () -> Unit) {
    // A tap opens the book; the pencil, or a long press, updates its progress.
    Column(
        Modifier.width(112.dp).combinedClickable(onClick = onClick, onLongClick = onUpdate, onLongClickLabel = "Update progress"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // The Reading row is the one place on Home whose covers move into the book page (one per book): the whole card.
        Surface(shape = coverShape(6.dp), modifier = Modifier.width(112.dp).height(READING_COVER).sharedCover("book-${book.id}").coverShadow(4.dp, 6.dp)) {
            BookCover(book.coverUrl, Modifier.fillMaxSize(), title = book.title, authors = book.authors)
        }
        // The captions are below the shelf's edge.
        if (LocalLookStyle.current?.look == Look.READING_ROOM) Spacer(Modifier.height(18.dp))
        Text(book.title, style = MaterialTheme.typography.bodyMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val progress = book.progressPercent
        val shown = animatedProgress((progress ?: 0) / 100f)
        // Just started: an empty bar, only to look at; the words under it say so.
        val said = if (progress == null) Modifier.clearAndSetSemantics {} else Modifier
        LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).then(said))
        Row(
            Modifier.widthIn(min = 48.dp).heightIn(min = 40.dp).clickable(role = Role.Button, onClickLabel = "Update progress", onClick = onUpdate),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val quiet = MaterialTheme.colorScheme.onSurfaceVariant
            val fact = factStyle(MaterialTheme.typography.labelSmall)
            // Wide letters (Card Catalogue's typewriter, or a large font size) get smaller, so the pencil keeps its place.
            Text(
                if (progress != null) "$progress%" else "Just started",
                style = fact,
                color = quiet,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = fact.fontSize, stepSize = 0.5.sp),
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Outlined.Edit, contentDescription = null, tint = quiet, modifier = Modifier.size(14.dp))
        }
    }
}

/** Quick progress update: a page or a percentage, as on the book page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgressSheet(book: Book, error: String?, onSave: (input: String, byPages: Boolean) -> Unit, onDismiss: () -> Unit) {
    var byPages by remember(book.id) { mutableStateOf(book.pageCount != null) }
    var input by remember(book.id) { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                progressText(book) ?: "No progress yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressField(input, { input = it }, hint = if (byPages) "Page" else "%", isError = error != null, onDone = { onSave(input, byPages) })
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    SegmentedButton(selected = byPages, onClick = { byPages = true }, shape = segmentShape(0, 2), label = { Text("Pages") })
                    SegmentedButton(selected = !byPages, onClick = { byPages = false }, shape = segmentShape(1, 2), label = { Text("%") })
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = { onSave(input, byPages) }, enabled = input.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Save") }
        }
    }
}

/** A shelf: its name and size, with its newest covers fanned out. */
@Composable
private fun ShelfRow(shelf: Shelf, modifier: Modifier, onClick: () -> Unit) = ShelfRow(shelf.status.shelfLabel(), shelf.count, shelf.covers, modifier, onClick)

@Composable
private fun ShelfRow(name: String, count: Int, covers: List<CoverRef>, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                if (count == 1) "1 book" else "$count books",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CoverFan(covers)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.padding(start = 8.dp))
    }
}
