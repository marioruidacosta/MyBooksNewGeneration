package com.mcosta.mybooks.ui.brainshelf.shelf

import androidx.compose.ui.graphics.isSpecified
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.mcosta.mybooks.ui.brainshelf.arcade.Button3D
import com.mcosta.mybooks.ui.brainshelf.arcade.DarkInk
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.RightColor
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import com.mcosta.mybooks.ui.brainshelf.arcade.livesFor
import com.mcosta.mybooks.ui.brainshelf.arcade.potFor
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.ShelfCard
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.brainshelf.common.PuzzleChrome
import com.mcosta.mybooks.ui.brainshelf.common.politeLive

private val CARD_GAP = 8.dp

@Composable
fun ShelfScreen(viewModel: ShelfViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val puzzle = state.puzzle
    if (puzzle == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val error = state.error
            if (error != null) ErrorBanner(error, onRetry = viewModel::retry) else CircularProgressIndicator()
        }
        return
    }
    PuzzleChrome(
        attempt = puzzle.attempt,
        kind = Kind.SHELF_ORDER,
        revealAt = Days.revealAt(viewModel.date),
        onHint = viewModel::hint,
        onGiveUp = viewModel::giveUp,
        modifier = modifier.fillMaxSize(),
        busy = state.busy,
        solvedPulse = state.solvedPulse,
        wrongPulse = state.wrongPulse,
        onReload = viewModel::load,
        lives = livesFor(puzzle),
        pot = potFor(puzzle),
    ) {
        state.error?.let { ErrorBanner(it, onRetry = viewModel::retry) }
        if (state.playing) {
            Text(
                "${state.triesLeft} of ${MAX_SHELF_TRIES} left",
                Modifier.politeLive(),
                style = MaterialTheme.typography.titleMedium,
            )
            Text("Press and hold a book, then drag it to move it", style = MaterialTheme.typography.bodyMedium)
        }
        Shelf(state, puzzle.public.books, viewModel::move)
        if (state.playing) {
            val p = LocalBrainshelfPalette.current
            Button3D("Check order", viewModel::submit, p.accent, p.onAccent, Modifier.fillMaxWidth(), enabled = state.canSubmit)
        }
    }
}

@Composable
private fun Shelf(state: ShelfUiState, books: List<ShelfCard>, onMove: (Int, Int) -> Unit) {
    val byId = books.associateBy { it.id }
    var dragging by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    // Each card's own height in px, by book id: wrapped titles make cards differ.
    val heights = remember { mutableStateMapOf<String, Int>() }
    val move by rememberUpdatedState(onMove)
    val draft by rememberUpdatedState(state.draft)
    val count = state.draft.order.size
    val gapPx = with(LocalDensity.current) { CARD_GAP.toPx() }
    val p = LocalBrainshelfPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
        Text("Oldest", style = MaterialTheme.typography.labelLarge)
        state.draft.order.forEachIndexed { index, id ->
            val book = byId[id] ?: return@forEachIndexed
            val locked = index in state.draft.locked
            val movable = state.canMove && !locked
            val right = state.lastPositions?.getOrNull(index) == true
            val description = "${book.title} by ${book.author}, position ${index + 1} of ${count}" +
                (if (right) ", " + "in the right place" else "") +
                (if (locked) ", " + "locked by the hint" else "")
            val up = "Move up"
            val down = "Move down"
            key(id) {
                val lifted = dragging == index
                Card(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { heights[id] = it.height }
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (lifted) dragOffset else 0f
                            rotationZ = if (lifted) -2f else 0f
                            scaleX = if (lifted) 1.03f else 1f
                            scaleY = scaleX
                        }
                        .pointerInput(id, index, movable) {
                            if (!movable) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragging = index
                                    dragOffset = 0f
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                },
                                onDragEnd = {
                                    val sizes = draft.order.map { heights[it]?.toFloat() ?: 0f }
                                    val target = draft.dropTarget(index, dragOffset, sizes, gapPx)
                                    dragging = -1
                                    dragOffset = 0f
                                    if (target != index) move(index, target)
                                },
                                onDragCancel = {
                                    dragging = -1
                                    dragOffset = 0f
                                },
                            )
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = description
                            if (movable) {
                                customActions = buildList {
                                    state.draft.moveUpTarget(index)?.let { to -> add(CustomAccessibilityAction(up) { move(index, to); true }) }
                                    state.draft.moveDownTarget(index)?.let { to -> add(CustomAccessibilityAction(down) { move(index, to); true }) }
                                }
                            }
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (right) RightColor else if (locked) p.surfaceStrong else p.surface,
                        contentColor = if (right) DarkInk else p.ink,
                    ),
                    border = if (p.panelLine.isSpecified) BorderStroke(if (p.edge.isSpecified) 2.dp else 1.dp, p.panelLine) else null,
                ) {
                    // A spine: a 10 dp band of the game colour down the left edge.
                    Row(
                        Modifier.fillMaxWidth()
                            .drawBehind { drawRect(Kind.SHELF_ORDER.game, size = Size(10.dp.toPx(), size.height)) }
                            .padding(start = 26.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(book.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(book.author, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (right) Text("✓", Modifier.clearAndSetSemantics {}, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        if (locked) Text("🔒", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        Text("Newest", style = MaterialTheme.typography.labelLarge)
    }
}
