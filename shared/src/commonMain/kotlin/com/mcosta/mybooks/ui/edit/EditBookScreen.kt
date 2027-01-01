package com.mcosta.mybooks.ui.edit

import com.mcosta.mybooks.ui.voice.SpokenField
import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Dialpad
import com.mcosta.mybooks.ui.look.AlertDialog
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.scan.IsbnKeypadSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.mcosta.mybooks.data.MAX_REVIEW_LENGTH
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.ui.components.rememberCoverPhotoChooser
import com.mcosta.mybooks.ui.components.rememberCoverPhotoTaker
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.ui.components.AddToChoices
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.RatingStars
import com.mcosta.mybooks.ui.components.StatusSelector
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.flushEnd
import com.mcosta.mybooks.ui.look.flushStart
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun EditBookScreen(
    viewModel: EditBookViewModel,
    isNew: Boolean,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    /** Signed in to the community with a profile: the public Review field is shown. */
    showReview: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var typingIsbn by rememberSaveable { mutableStateOf(false) }
    val f = state.form
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val takePhoto = rememberCoverPhotoTaker(
        onPhoto = { ref -> viewModel.update { it.copy(coverUrl = ref) } },
        onError = { scope.launch { snackbar.showSnackbar(it) } },
    )
    val choosePhoto = rememberCoverPhotoChooser(
        onPhoto = { ref -> viewModel.update { it.copy(coverUrl = ref) } },
        onError = { scope.launch { snackbar.showSnackbar(it) } },
    )

    // Cancel, the back gesture and the back button ask first when something typed would be lost.
    var leaving by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = state.changed && !leaving) { leaving = true }
    if (leaving) LeaveQuestion(onLeave = { leaving = false; onBack() }, onStay = { leaving = false })

    // The buttons stay in place while the form scrolls: what is wrong is said at its field, which comes into view.
    val spots = remember { EditField.entries.associateWith { FieldSpot() } }
    // Kept when the phone turns, so that the form goes to the field once per refusal.
    var shownRefusals by rememberSaveable { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val form = remember { Spot() }
    // Room above the field, whose label sits on its edge.
    val above = with(LocalDensity.current) { 16.dp.toPx() }
    LaunchedEffect(state.refusals) {
        if (state.refusals == shownRefusals) return@LaunchedEffect
        shownRefusals = state.refusals
        val spot = spots[state.errorAt] ?: return@LaunchedEffect
        val top = spot.place.at?.let { form.at?.localPositionOf(it, Offset.Zero)?.y }
        if (top != null) scroll.animateScrollTo((top - above).roundToInt())
        // After the scroll: the field taking the focus would otherwise scroll only until its text is in sight.
        spot.focus.requestFocus()
    }
    fun errorAt(field: EditField) = state.error.takeIf { state.errorAt == field }

    LaunchedEffect(state.savedId) { state.savedId?.let(onSaved) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "Add book" else "Edit book") },
                navigationIcon = {
                    TextButton(onClick = { if (state.changed) leaving = true else onBack() }) { Text("Cancel") }
                },
                actions = {
                    // A new book is added with one of the choices at the bottom instead.
                    if (!isNew) TextButton(
                        onClick = viewModel::save,
                        enabled = !state.loading && !state.saving && state.savedId == null,
                    ) { Text("Save") }
                },
            )
        },
        bottomBar = {
            val classic = LocalLookStyle.current == null
            if (isNew) Surface(
                color = MaterialTheme.colorScheme.run { if (classic) surface else surfaceContainerLow },
                tonalElevation = if (classic) 3.dp else 0.dp,
            ) {
                if (!classic) HorizontalDivider()
                FlowRow(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Add to:", style = MaterialTheme.typography.labelLarge)
                    AddToChoices(viewModel.onShelf, enabled = !state.loading && !state.saving && state.savedId == null, onAdd = viewModel::add)
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(scroll)
                .onPlaced { form.at = it }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loading) {
                Text("Looking up book…")
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            state.message?.let {
                Text(it, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyMedium)
            }
            state.error?.takeIf { state.errorAt == null }?.let {
                Text(it, color = MaterialTheme.colorScheme.error, textDecoration = errorLine, style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BookCover(f.coverUrl, Modifier.width(80.dp).height(120.dp), title = f.title.ifBlank { null }, authors = f.authors)
                    CoverPhotoButton("Take photo", takePhoto)
                    choosePhoto?.let { CoverPhotoButton("Choose photo", it) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Title *", f.title, modifier = Modifier.fillMaxWidth().spot(spots.getValue(EditField.TITLE)), error = errorAt(EditField.TITLE)) { v -> viewModel.update { it.copy(title = v) } }
                    Field("Authors", f.authors) { v -> viewModel.update { it.copy(authors = v) } }
                }
            }
            if (!isNew) StatusSelector(f.status, viewModel::setStatus, Modifier.fillMaxWidth())
            RatingStars(f.rating, onRate = { r -> viewModel.update { it.copy(rating = r) } }, modifier = Modifier.flushStart(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(
                    "ISBN", f.isbn, modifier = Modifier.weight(1f).spot(spots.getValue(EditField.ISBN)),
                    keyboardOptions = isbnKeyboardOptions, error = errorAt(EditField.ISBN),
                ) { v -> viewModel.isbnChanged(v) }
                IconButton(onClick = { typingIsbn = true }) { Icon(Icons.Filled.Dialpad, "Enter ISBN with the keypad") }
                TextButton(onClick = viewModel::lookUp, modifier = Modifier.flushEnd(), enabled = state.canLookUp) { Text("Look up") }
            }
            if (typingIsbn) IsbnKeypadSheet(onLookUp = viewModel::useIsbn, onDismiss = { typingIsbn = false })
            Field("Publisher", f.publisher) { v -> viewModel.update { it.copy(publisher = v) } }
            Field("Edition", f.edition) { v -> viewModel.update { it.copy(edition = v) } }
            Field("Translator", f.translator) { v -> viewModel.update { it.copy(translator = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Series", f.series, modifier = Modifier.weight(1f)) { v -> viewModel.update { it.copy(series = v) } }
                Field("#", f.seriesNumber, modifier = Modifier.width(88.dp)) { v -> viewModel.update { it.copy(seriesNumber = v) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("Year", f.year, KeyboardType.Number, Modifier.weight(1f)) { v -> viewModel.update { it.copy(year = v) } }
                Field("Pages", f.pages, KeyboardType.Number, Modifier.weight(1f)) { v -> viewModel.update { it.copy(pages = v) } }
            }
            if (f.coverUrl.startsWith(CoverStore.PREFIX)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cover photo", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.update { it.copy(coverUrl = "") } }, modifier = Modifier.flushEnd()) { Text("Remove") }
                }
            } else {
                Field("Cover URL", f.coverUrl, KeyboardType.Uri) { v -> viewModel.update { it.copy(coverUrl = v) } }
            }
            Field("Description", f.description, singleLine = false) { v -> viewModel.update { it.copy(description = v) } }
            SpokenField("Speak your notes", f.notes, { v -> viewModel.update { it.copy(notes = v) } }) { trailing ->
                Field("Notes (private)", f.notes, singleLine = false, trailing = trailing) { v -> viewModel.update { it.copy(notes = v) } }
            }
            if (showReview) {
                Field("Review (shared with friends)", f.review, singleLine = false) { v ->
                    viewModel.update { it.copy(review = v.take(MAX_REVIEW_LENGTH)) }
                }
            }
        }
    }
}

/** Where a field is, to bring it into view and put the cursor in it. */
private class Spot {
    var at: LayoutCoordinates? = null
}

private class FieldSpot {
    val focus = FocusRequester()
    val place = Spot()
}

private fun Modifier.spot(spot: FieldSpot) = onPlaced { spot.place.at = it }.focusRequester(spot.focus)

@Composable
private fun Field(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier.fillMaxWidth(),
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    /** What is wrong with it, said under it. */
    error: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        trailingIcon = trailing,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = keyboardOptions,
        modifier = modifier,
        isError = error != null,
        supportingText = error?.let { { Text(it, textDecoration = errorLine) } },
    )
}

/** Not numeric: ISBN-10s can end in "X". */
internal val isbnKeyboardOptions = KeyboardOptions(
    keyboardType = KeyboardType.Ascii,
    capitalization = KeyboardCapitalization.Characters,
)

/** A compact text button under the cover: "Take photo" and "Choose photo" sit close together, not 48 dp apart. */
@Composable
private fun CoverPhotoButton(label: String, onClick: () -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        TextButton(onClick = onClick, modifier = Modifier.height(28.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
            Text(label)
        }
    }
}

@Composable
private fun LeaveQuestion(onLeave: () -> Unit, onStay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text("Leave without saving?") },
        text = { Text("What was typed will be lost.") },
        confirmButton = { TextButton(onClick = onStay) { Text("Keep editing") } },
        dismissButton = { TextButton(onClick = onLeave) { Text("Leave") } },
    )
}
