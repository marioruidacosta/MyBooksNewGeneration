package com.mcosta.mybooks.ui.shelfphoto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.physical.IS_EBOOK
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.library.label
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun books(n: Int) = if (n == 1) "1 book" else "$n books"

/**
 * Add the books on a shelf from one photo of their spines: read on the phone, looked up in the public catalogues, then
 * checked before anything is added. From a physical shelf, the books also go on it, left to right as in the photo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfPhotoScreen(viewModel: ShelfPhotoViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val services = LocalPlatformServices.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val take: (suspend () -> ByteArray?) -> Unit = { source ->
        scope.launch {
            try {
                source()?.let(viewModel::photo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar.showSnackbar(e.message ?: "Couldn't get the photo")
            }
        }
    }
    val camera = { take { services.camera.takePhoto() } }
    val picker = services.photoPicker?.let { p -> { take { p.pickPhoto() } } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.ontoShelf) "Photograph this shelf" else "Photograph a shelf") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        when (val stage = state.stage) {
            ShelfPhotoStage.Review -> Review(state, viewModel, Modifier.padding(padding))
            else -> Column(
                Modifier.padding(padding).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (stage) {
                    ShelfPhotoStage.Ready -> {
                        Text(
                            "Photograph the books on one shelf with their spines facing you, as straight and well lit as you can. " +
                                "The spines are read on this phone: the photo isn't uploaded.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            "Each book found is looked up in the public catalogues, and you choose which ones to add.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PhotoButtons(camera, picker)
                    }
                    ShelfPhotoStage.Reading -> Waiting("Reading the spines…")
                    is ShelfPhotoStage.LookingUp -> {
                        Text("Looking up spine ${stage.done + 1} of ${stage.total}…", style = MaterialTheme.typography.bodyLarge)
                        LinearProgressIndicator(progress = { (stage.done + 1f) / stage.total }, modifier = Modifier.fillMaxWidth())
                    }
                    ShelfPhotoStage.Adding -> Waiting(if (viewModel.ontoShelf) "Putting the books on the shelf…" else "Adding the books…")
                    is ShelfPhotoStage.Done -> {
                        Text(
                            when {
                                viewModel.ontoShelf && stage.added > 0 -> "${books(stage.placed)} placed on this shelf, ${stage.added} of them new to your library."
                                viewModel.ontoShelf -> "${books(stage.placed)} placed on this shelf."
                                else -> "${books(stage.added)} added to your library."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                        OutlinedButton(onClick = viewModel::reset, modifier = Modifier.fillMaxWidth()) { Text("Photograph another shelf") }
                    }
                    ShelfPhotoStage.NothingRead -> {
                        Text(
                            "No spines could be read in that photo. Try again a little closer, with the spines straight and well lit.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        PhotoButtons(camera, picker)
                    }
                    is ShelfPhotoStage.Failed -> {
                        Text(stage.message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                        PhotoButtons(camera, picker)
                    }
                    ShelfPhotoStage.Review -> Unit
                }
            }
        }
    }
}

@Composable
private fun PhotoButtons(onCamera: () -> Unit, onPick: (() -> Unit)?) {
    Button(onClick = onCamera, modifier = Modifier.fillMaxWidth()) { Text("Take photo") }
    if (onPick != null) OutlinedButton(onClick = onPick, modifier = Modifier.fillMaxWidth()) { Text("Choose a photo") }
}

@Composable
private fun Waiting(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator()
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Review(state: ShelfPhotoState, viewModel: ShelfPhotoViewModel, modifier: Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (state.rows.isEmpty()) "No books were recognised." else "${books(state.rows.size)} recognised, left to right.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (state.notRecognised > 0) {
                    Text(
                        "${if (state.notRecognised == 1) "1 spine wasn't" else "${state.notRecognised} spines weren't"} recognised: " +
                            "scan their barcodes or add them by hand.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!viewModel.ontoShelf && state.rows.isNotEmpty()) {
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
            }
        }
        itemsIndexed(state.rows) { i, row ->
            Row(
                Modifier.fillMaxWidth().clickable(enabled = row.canSelect) { viewModel.toggle(i) }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = row.selected, onCheckedChange = { viewModel.toggle(i) }, enabled = row.canSelect)
                BookCover(row.book.coverUrl, Modifier.width(36.dp).height(54.dp), title = row.book.title, authors = row.book.authors)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(row.book.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(row.book.authors, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val note = when {
                        row.owned == null -> null
                        row.ebook -> IS_EBOOK
                        !row.canSelect && viewModel.ontoShelf -> "Already on this shelf"
                        !row.canSelect -> "Already in your library"
                        else -> "In your library: goes on this shelf"
                    }
                    note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                }
            }
            HorizontalDivider()
        }
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.rows.isNotEmpty()) {
                    Button(onClick = viewModel::add, enabled = state.chosen > 0, modifier = Modifier.fillMaxWidth()) {
                        Text(if (viewModel.ontoShelf) "Put ${books(state.chosen)} on this shelf" else "Add ${books(state.chosen)}")
                    }
                }
                TextButton(onClick = viewModel::reset, modifier = Modifier.fillMaxWidth()) { Text("Take another photo") }
            }
        }
    }
}
