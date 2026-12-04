package com.mcosta.mybooks.ui.quotes

import com.mcosta.mybooks.ui.components.OwlMascot
import com.mcosta.mybooks.APP_FILE_PREFIX
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import com.mcosta.mybooks.platform.ImageSharer
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.components.coverColorArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

private val ON_CLOTH = Color(0xFFF7F1E6)

/** Every quote of the library, newest first, each on its book's cloth: to reread, search, and share as a picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuotesScreen(viewModel: QuotesViewModel, onBack: () -> Unit, onOpenBook: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val sharer = LocalPlatformServices.current.imageSharer
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf<QuoteItem?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(state?.total?.takeIf { it > 0 }?.let { "Quotes · $it" } ?: "Quotes") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        val s = state
        when {
            s == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            s.total == 0 -> Column(
                Modifier.padding(padding).padding(16.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OwlMascot()
                Text(
                    "No quotes yet. Add one from a book's page, or highlight a passage while reading.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            else -> Column(Modifier.padding(padding).fillMaxSize()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::setQuery,
                    label = { Text("Search words, book or author") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (query.isNotBlank()) {
                    Text(
                        if (s.shown.isEmpty()) "No quotes match." else "${s.shown.size} of ${s.total}",
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(s.shown, key = { it.quote.id }) { item ->
                        QuoteCard(item, onOpenBook, onShare = if (sharer == null) null else ({ sharing = item }))
                    }
                }
            }
        }
    }

    val item = sharing
    if (item != null && sharer != null) {
        QuoteShareSheet(item, sharer, onClose = { sharing = null }, onFailed = { message ->
            scope.launch { snackbar.showSnackbar("Couldn't share: $message") }
        })
    }
}

/** What the picture says, for a screen reader: the quote, shortened past 200 letters. */
private fun described(text: String) = if (text.length > 200) text.take(200) + "…" else text

@Composable
private fun QuoteCard(item: QuoteItem, onOpenBook: (Long) -> Unit, onShare: (() -> Unit)?) {
    val (quote, book) = item
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(coverColorArgb(book.title)))
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp),
    ) {
        Text(quote.text, color = ON_CLOTH, fontFamily = FontFamily.Serif, fontSize = 19.sp, lineHeight = 28.sp)
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            TextButton(onClick = { onOpenBook(book.id) }, contentPadding = PaddingValues(0.dp)) {
                Text(
                    book.title,
                    color = ON_CLOTH,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline,
                )
            }
            val credit = listOfNotNull(book.authors.ifBlank { null }, quote.page?.let { "p. $it" }).joinToString(" · ")
            if (credit.isNotEmpty()) {
                Text(credit, color = ON_CLOTH.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
        if (onShare != null) {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onShare,
                    border = BorderStroke(1.dp, ON_CLOTH.copy(alpha = 0.6f)),
                    modifier = Modifier.semantics { contentDescription = "Share, ${book.title}" },
                ) { Text("Share", color = ON_CLOTH) }
            }
        }
    }
}

/** The picture a friend will get, made before Send, then handed to the share sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuoteShareSheet(item: QuoteItem, sharer: ImageSharer, onClose: () -> Unit, onFailed: (String) -> Unit) {
    val layer = rememberGraphicsLayer()
    val fonts = LocalFontFamilyResolver.current
    val context = LocalPlatformContext.current
    val covers = LocalCoverStore.current
    val scope = rememberCoroutineScope()
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(item) {
        try {
            val measurer = pictureMeasurer(fonts)
            // A long quote takes thousands of measurements: not while the sheet slides up.
            val layout = withContext(Dispatchers.Default) { layoutFor(item, measurer) }
            val cover = loadPictureCover(context, covers.imageModel(item.book.coverUrl))
            drawQuotePicture(layer, item, layout, cover, measurer)
            picture = layer.toImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailed(e.message ?: "unknown error")
            onClose()
        }
    }

    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Share quote", style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth().semantics { heading() })
            val p = picture
            if (p == null) {
                Text("Making the picture…", Modifier.padding(vertical = 32.dp))
            } else {
                Image(p, described(item.quote.text), Modifier.padding(vertical = 12.dp).heightIn(max = 440.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClose) { Text("Close") }
                Spacer(Modifier.padding(4.dp))
                Button(
                    enabled = p != null && !sending,
                    onClick = {
                        val bitmap = p ?: return@Button
                        sending = true
                        scope.launch {
                            try {
                                sharer.share(bitmap, "$APP_FILE_PREFIX-quote")
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                onFailed(e.message ?: "unknown error")
                            } finally {
                                sending = false
                            }
                        }
                    },
                ) { Text("Send") }
            }
        }
    }
}
