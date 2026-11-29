package com.mcosta.mybooks.ui.scan

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import com.mcosta.mybooks.domain.isBookBarcode
import com.mcosta.mybooks.domain.findIsbn
import com.mcosta.mybooks.domain.Isbn
import com.mcosta.mybooks.platform.ScanFrame
import com.mcosta.mybooks.platform.CameraRead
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.library.label
import kotlinx.coroutines.launch

/**
 * Scan books in a row with the live camera and its wide frame: a book's barcode is added at once, a printed ISBN waits
 * for Add. Where the camera isn't available (none, or not allowed), Google's scanner opens again after each book until
 * it is closed (Back). The list shows what happened to each book, with Undo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchScanScreen(
    viewModel: BatchScanViewModel,
    onBack: () -> Unit,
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
    var typing by rememberSaveable { mutableStateOf(false) }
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
                    tell("Couldn't open the scanner: ${outcome.message}")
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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.scanningOntoShelf) "Scan onto this shelf" else "Scan books") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
        val camera = services.liveScanner
        if (live && camera != null) {
            Box(Modifier.fillMaxWidth().height(260.dp)) {
                camera.Camera(
                    Modifier.fillMaxSize(),
                    ScanFrame.Isbn,
                    onRead = { read ->
                        when (read) {
                            // Price codes and other barcodes are ignored without a word; a book in view is read once.
                            is CameraRead.Barcode -> if (isBookBarcode(read.raw) && recent.fresh(read.raw)) viewModel.scanned(read.raw)
                            is CameraRead.Text -> findIsbn(read.text)?.let(Isbn::normalize)?.let { if (recent.fresh(it)) viewModel.printed(it) }
                        }
                    },
                    onUnavailable = { why ->
                        tell("$why: using the barcode scanner instead")
                        live = false
                        scanning = true
                    },
                )
                Text(
                    "Point at the barcode or the printed ISBN",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (viewModel.scanningOntoShelf) {
                        Text("Scan the books from left to right.", style = MaterialTheme.typography.bodyLarge)
                    } else {
                        Text("Add the books to", style = MaterialTheme.typography.labelLarge)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            val shelves = listOf(ReadingStatus.TO_READ, ReadingStatus.WISHLIST)
                            for ((i, shelf) in shelves.withIndex()) {
                                SegmentedButton(
                                    selected = state.status == shelf,
                                    onClick = { viewModel.setStatus(shelf) },
                                    shape = SegmentedButtonDefaults.itemShape(i, shelves.size),
                                    label = { Text(shelf.label()) },
                                )
                            }
                        }
                    }
                    if (!live) {
                        Button(onClick = { scanning = true }, enabled = !scanning, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(18.dp))
                            Text(if (state.items.isEmpty()) "Start scanning" else "Scan more", Modifier.padding(start = 8.dp))
                        }
                    }
                    OutlinedButton(onClick = { scanning = false; typing = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Enter ISBN manually")
                    }
                    Text(
                        when {
                            state.items.isEmpty() && live -> "Books are added as they're read. A printed ISBN waits for Add."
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
                    onConfirm = { viewModel.confirm(item.isbn) },
                    onAddManually = { onAddManually(item.isbn) },
                    onOpenBook = onOpenBook,
                )
                HorizontalDivider()
            }
        }
        }
    }
}

@Composable
private fun ScanRow(
    item: ScanItem,
    onUndo: () -> Unit,
    onRetry: () -> Unit,
    onAddManually: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onConfirm: () -> Unit = {},
) {
    val result = item.result
    val book = when (result) {
        is ScanResult.Added -> result.book
        is ScanResult.CoverAdded -> result.book
        is ScanResult.AlreadyHave -> result.book
        is ScanResult.Undone -> result.book
        is ScanResult.Placed -> result.book
        is ScanResult.AlreadyOnShelf -> result.book
        else -> null
    }
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = result is ScanResult.Added || result is ScanResult.CoverAdded || result is ScanResult.AlreadyHave || result is ScanResult.Placed || result is ScanResult.AlreadyOnShelf) { book?.let { onOpenBook(it.id) } }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book?.coverUrl, Modifier.width(40.dp).height(60.dp), title = book?.title ?: item.isbn, authors = book?.authors.orEmpty())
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
                    is ScanResult.AlreadyHave -> "Already in ${result.book.status.label()}"
                    ScanResult.NotFound -> "Not found in the book databases"
                    is ScanResult.Failed -> "Couldn't look it up (${result.reason})"
                    is ScanResult.Undone -> "Undone"
                    is ScanResult.Placed -> "On this shelf"
                    is ScanResult.AlreadyOnShelf -> "Already on this shelf"
                    ScanResult.Printed -> "Read from the printed ISBN"
                },
                style = MaterialTheme.typography.labelMedium,
                color = when (result) {
                    is ScanResult.Added, is ScanResult.CoverAdded, is ScanResult.Placed -> MaterialTheme.colorScheme.primary
                    ScanResult.NotFound, is ScanResult.Failed -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        when (result) {
            ScanResult.Looking -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            is ScanResult.Added, is ScanResult.CoverAdded, is ScanResult.Placed -> TextButton(onClick = onUndo) { Text("Undo") }
            ScanResult.NotFound -> TextButton(onClick = onAddManually) { Text("Add by hand") }
            is ScanResult.Failed -> TextButton(onClick = onRetry) { Text("Retry") }
            ScanResult.Printed -> TextButton(onClick = onConfirm) { Text("Add") }
            else -> Unit
        }
    }
}
