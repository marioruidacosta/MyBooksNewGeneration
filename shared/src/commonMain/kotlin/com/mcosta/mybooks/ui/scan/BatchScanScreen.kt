package com.mcosta.mybooks.ui.scan

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.mcosta.mybooks.domain.isBookBarcode
import com.mcosta.mybooks.domain.findIsbn
import com.mcosta.mybooks.domain.Isbn
import com.mcosta.mybooks.physical.IS_EBOOK
import com.mcosta.mybooks.platform.ScanFrame
import com.mcosta.mybooks.platform.CameraRead
import com.mcosta.mybooks.platform.CameraHandle
import com.mcosta.mybooks.data.covers.guessTitleAuthor
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.AddToChoices
import com.mcosta.mybooks.ui.components.addToChoices
import com.mcosta.mybooks.ui.social.clubs.dashed
import com.mcosta.mybooks.ui.library.label
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.look.segmentShape
import kotlinx.coroutines.launch
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.flushEnd
import com.mcosta.mybooks.ui.look.flushIfFirst

/**
 * Scan books in a row with the live camera and its wide frame: a book read (barcode or printed ISBN) that isn't in the
 * library waits on its row for the reader's choice, and opens its details from there; for a pile of books one choice under
 * the camera adds each new one by itself. Where the camera isn't available
 * (none, or not allowed), Google's scanner opens again after each book until it is closed (Back). The list shows what
 * happened to each book, with Undo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchScanScreen(
    viewModel: BatchScanViewModel,
    /** A barcode no book database knows, to type the book in. */
    onAddManually: (isbn: String) -> Unit,
    onOpenBook: (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val services = LocalPlatformServices.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // The live camera, unless it isn't there or can't run: then Google's scanner, opened again after each book.
    var live by rememberSaveable { mutableStateOf(services.liveScanner != null) }
    var scanning by rememberSaveable { mutableStateOf(services.liveScanner == null) }
    val recent = remember { RecentReads() }
    val readings = remember { TwoReadings() }
    var typing by rememberSaveable { mutableStateOf(false) }
    // The new book whose details are open; nothing is read behind them.
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    fun shown() = state.items.firstOrNull { it.isbn == details }?.result as? ScanResult.Found
    // Cover mode: one photo of the front cover, for books with no barcode and no printed ISBN.
    var coverMode by rememberSaveable { mutableStateOf(false) }
    var handle by remember { mutableStateOf<CameraHandle?>(null) }
    var shooting by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<CoverReview?>(null) }
    val tell = { text: String ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
        Unit
    }

    LaunchedEffect(scanning) {
        while (scanning && !live) {
            when (val outcome = services.scanner.scan()) {
                is ScanOutcome.Isbn -> if (!viewModel.scanned(outcome.isbn)) tell("Already scanned")
                ScanOutcome.NotAnIsbn -> tell("That barcode isn't a book's ISBN")
                ScanOutcome.Cancelled -> scanning = false
                is ScanOutcome.Failed -> {
                    tell("Couldn't open the scanner. Try again, or type the ISBN.")
                    scanning = false
                }
            }
        }
    }

    if (typing) {
        IsbnKeypadSheet(
            onLookUp = { isbn -> if (!viewModel.scanned(isbn)) tell("Already scanned") },
            onDismiss = { typing = false },
        )
    }

    shown()?.let { found ->
        FoundBookSheet(
            found.book,
            onShelf = viewModel.scanningOntoShelf,
            onAdd = { status -> details?.let { viewModel.confirm(it, status) }; details = null },
            onSkip = { details?.let(viewModel::skip); details = null },
            onDismiss = { details = null },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.scanningOntoShelf) "Scan onto this shelf" else "Scan books") },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
        val camera = services.liveScanner
        if (live && camera != null) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                listOf(false to "ISBN", true to "Cover").forEachIndexed { i, (cover, label) ->
                    SegmentedButton(
                        selected = coverMode == cover,
                        onClick = { coverMode = cover; review = null },
                        shape = segmentShape(i, 2),
                        label = { Text(label) },
                    )
                }
            }
        }
        if (live && camera != null && review == null) {
            Box(Modifier.fillMaxWidth().height(if (coverMode) 440.dp else 260.dp)) {
                camera.Camera(
                    Modifier.fillMaxSize(),
                    if (coverMode) ScanFrame.Cover else ScanFrame.Isbn,
                    onReady = { handle = it },
                    onRead = { read ->
                        if (!coverMode && shown() == null) when (read) {
                            // Price codes and other barcodes are ignored without a word; a book in view is read once.
                            is CameraRead.Barcode -> if (isBookBarcode(read.raw) && recent.fresh(read.raw)) viewModel.scanned(read.raw)
                            is CameraRead.Text -> findIsbn(read.text)?.let(Isbn::normalize)?.let { if (readings.agreed(it) && recent.fresh(it)) viewModel.scanned(it) }
                        }
                    },
                    onUnavailable = { why ->
                        tell("$why: using the barcode scanner instead")
                        live = false
                        scanning = true
                    },
                )
                if (coverMode) {
                    Button(
                        onClick = {
                            val h = handle ?: return@Button
                            shooting = true
                            scope.launch {
                                val shot = h.capture()
                                shooting = false
                                if (shot == null) tell("Couldn't take the photo. Try again.")
                                else guessTitleAuthor(shot.lines).let { (title, author) -> review = CoverReview(shot.jpeg, title, author) }
                            }
                        },
                        enabled = handle != null && !shooting,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    ) { Text(if (shooting) "Reading the cover…" else "Take photo") }
                } else {
                    Text(
                        "Point at the barcode or the printed ISBN",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    )
                }
            }
        }
        review?.let { r ->
            CoverReviewCard(
                r,
                onShelf = viewModel.scanningOntoShelf,
                onChange = { review = it },
                onAdd = { status ->
                    viewModel.addFromCover(r.title, r.author, r.jpeg, status)
                    review = null
                },
                onRetake = { review = null },
            )
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (viewModel.scanningOntoShelf) {
                        Text("Scan the books from left to right.", style = MaterialTheme.typography.bodyLarge)
                    }
                    if (!coverMode) PileChoice(state, viewModel.scanningOntoShelf, viewModel::setPile)
                    if (!live) {
                        Button(onClick = { scanning = true }, enabled = !scanning, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(18.dp))
                            Text(if (state.items.isEmpty()) "Start scanning" else "Scan more", Modifier.padding(start = 8.dp))
                        }
                    }
                    OutlinedButton(onClick = { scanning = false; typing = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Enter ISBN manually")
                    }
                    if (state.pile == null) Text(
                        when {
                            state.items.isEmpty() && live -> if (viewModel.scanningOntoShelf) "Choose To read, Read or Skip for each book." else "Choose To read, To buy, Read or Skip for each book."
                            state.items.isEmpty() -> "The scanner opens again after each book. Press Back in the scanner to stop."
                            viewModel.scanningOntoShelf && state.placed == 1 -> "1 book placed"
                            viewModel.scanningOntoShelf -> "${state.placed} books placed"
                            state.added == 1 -> "1 book added"
                            else -> "${state.added} books added"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.items, key = { it.isbn }) { item ->
                ScanRow(
                    item,
                    onUndo = { viewModel.undo(item.isbn) },
                    onRetry = { viewModel.retry(item.isbn) },
                    onShelf = viewModel.scanningOntoShelf,
                    onConfirm = { viewModel.confirm(item.isbn, it) },
                    onSkip = { viewModel.skip(item.isbn) },
                    onAddManually = { onAddManually(item.isbn) },
                    onOpenBook = onOpenBook,
                    onOpenDetails = { details = item.isbn },
                    onUseDetails = { viewModel.useDetails(item.isbn) },
                )
                HorizontalDivider()
            }
        }
        }
    }
}

/**
 * For a pile of books: what each new book is added as, or Ask me (each waits for its own choice, as it is every time the
 * scanner opens). Onto a shelf the books are in your hands, so not To buy.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PileChoice(state: BatchScanState, onShelf: Boolean, onChoose: (ReadingStatus?) -> Unit) {
    val pile = state.pile
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Add everything I scan as", style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val choices = listOf(null) + addToChoices(onShelf)
            choices.forEachIndexed { i, status ->
                SegmentedButton(
                    selected = pile == status,
                    onClick = { onChoose(status) },
                    shape = segmentShape(i, choices.size),
                    icon = {},
                    label = { Text(status?.label() ?: "Ask me") },
                )
            }
        }
        if (pile != null) {
            val how = if (pile == ReadingStatus.READ) "Read, without a finish date" else pile.label()
            val accent = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Text(
                buildAnnotatedString {
                    if (state.addedAsPile == 0) append("New books go straight to $how")
                    else {
                        withStyle(accent) { append("${state.addedAsPile} added") }
                        append(" as $how")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** The place of a cover while there is no book: a dashed outline. */
@Composable
private fun NoBook(mark: String, modifier: Modifier) {
    Box(
        modifier.dashed(MaterialTheme.colorScheme.outline, 3.dp),
        contentAlignment = Alignment.Center,
    ) { Text(mark, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** A cover photo just taken, with the title and author read off it for the reader to correct. */
private class CoverReview(val jpeg: ByteArray, val title: String, val author: String) {
    fun with(title: String = this.title, author: String = this.author) = CoverReview(jpeg, title, author)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverReviewCard(
    review: CoverReview,
    onShelf: Boolean,
    onChange: (CoverReview) -> Unit,
    onAdd: (ReadingStatus) -> Unit,
    onRetake: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AsyncImage(review.jpeg, contentDescription = "The cover photo", contentScale = ContentScale.Crop, modifier = Modifier.width(96.dp).height(144.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(review.title, { onChange(review.with(title = it)) }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(review.author, { onChange(review.with(author = it)) }, label = { Text("Author") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            // Beside the photo the three buttons may not fit on one line: they wrap.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AddToChoices(onShelf, enabled = review.title.isNotBlank(), onAdd = onAdd)
                TextButton(onClick = onRetake, modifier = Modifier.flushIfFirst()) { Text("Retake") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanRow(
    item: ScanItem,
    onUndo: () -> Unit,
    onRetry: () -> Unit,
    onAddManually: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onOpenDetails: () -> Unit,
    onShelf: Boolean = false,
    onConfirm: (ReadingStatus) -> Unit = {},
    onSkip: () -> Unit = {},
    onUseDetails: () -> Unit = {},
) {
    val result = item.result
    val book = when (result) {
        is ScanResult.Added -> result.book
        is ScanResult.CoverAdded -> result.book
        is ScanResult.AlreadyHave -> result.book
        is ScanResult.Undone -> result.book
        is ScanResult.Placed -> result.book
        is ScanResult.AlreadyOnShelf -> result.book
        is ScanResult.IsEbook -> result.book
        is ScanResult.Found -> result.book
        else -> null
    }
    Column(
        Modifier.fillMaxWidth()
            .clickable(enabled = book != null && result !is ScanResult.Undone) { if (result is ScanResult.Found) onOpenDetails() else book?.let { onOpenBook(it.id) } }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (book != null) BookCover(book.coverUrl, Modifier.width(40.dp).height(60.dp), title = book.title, authors = book.authors)
            else NoBook(if (result == ScanResult.NotFound) "?" else "", Modifier.width(40.dp).height(60.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(book?.title ?: if (item.isbn.startsWith("cover-")) "From the cover" else "ISBN ${item.isbn}", style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!book?.authors.isNullOrBlank()) {
                    Text(book!!.authors, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    when (result) {
                        ScanResult.Looking -> "Looking it up…"
                        is ScanResult.Added -> "Added to ${result.book.status.label()}"
                        is ScanResult.CoverAdded -> "Added to ${result.book.status.label()}, with the cover photo"
                        is ScanResult.AlreadyHave -> "Already in ${result.book.status.label()}, left as it is"
                        ScanResult.NotFound -> "Not found"
                        is ScanResult.Failed -> "Couldn't look it up (${result.reason})"
                        is ScanResult.Undone -> "Undone"
                        is ScanResult.Placed -> "On this shelf"
                        is ScanResult.AlreadyOnShelf -> "Already on this shelf"
                        is ScanResult.IsEbook -> IS_EBOOK
                        is ScanResult.Found -> "Not in your library"
                        ScanResult.Skipped -> "Not added"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = when (result) {
                        ScanResult.NotFound, is ScanResult.Failed -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                val match = (result as? ScanResult.CoverAdded)?.match
                if (match != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Found: " + listOfNotNull(match.publisher, match.year?.toString()).ifEmpty { listOf("ISBN ${match.isbn}") }.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        TextButton(onClick = onUseDetails, modifier = Modifier.flushEnd()) { Text("Use details") }
                    }
                }
            }
            when (result) {
                ScanResult.Looking -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                is ScanResult.Added, is ScanResult.CoverAdded, is ScanResult.Placed -> TextButton(onClick = onUndo, modifier = Modifier.flushEnd()) { Text("Undo") }
                ScanResult.NotFound -> TextButton(onClick = onAddManually, modifier = Modifier.flushEnd()) { Text("Add by hand") }
                is ScanResult.Failed -> TextButton(onClick = onRetry, modifier = Modifier.flushEnd()) { Text("Retry") }
                is ScanResult.Found, is ScanResult.AlreadyHave, is ScanResult.AlreadyOnShelf, is ScanResult.IsEbook ->
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Unit
            }
        }
        // A book waiting for the reader: its choices on a line of their own, under its cover.
        if (result is ScanResult.Found) {
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AddToChoices(onShelf, padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), onAdd = onConfirm)
                TextButton(onClick = onSkip, modifier = Modifier.flushIfFirst()) { Text("Skip") }
            }
        }
    }
}
