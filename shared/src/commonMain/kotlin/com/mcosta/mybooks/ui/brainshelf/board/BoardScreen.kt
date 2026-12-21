package com.mcosta.mybooks.ui.brainshelf.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.compositeOver
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.BoardRow
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.social.PersonAvatar

/** The hint shown to a player without a community profile, who plays but has no row on the board. */
const val PROFILE_HINT = "Make a community profile to appear on the board"

/**
 * Today's or the all-time board. [hasProfile] false shows [PROFILE_HINT], which calls [onOpenAccount];
 * null (not known yet) shows nothing.
 */
@Composable
fun BoardScreen(viewModel: BoardViewModel, hasProfile: Boolean?, onOpenAccount: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The view model outlives a visit to a puzzle, so the board is fetched again whenever the player comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    BoardContent(state, hasProfile, onOpenAccount, viewModel::selectTab, viewModel::refresh, modifier)
}

@Composable
fun BoardContent(
    state: BoardUiState,
    hasProfile: Boolean?,
    onOpenAccount: () -> Unit,
    onSelectTab: (BoardTab) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = state.tab.ordinal) {
            Tab(selected = state.tab == BoardTab.TODAY, onClick = { onSelectTab(BoardTab.TODAY) }, text = { Text("Today") })
            Tab(selected = state.tab == BoardTab.ALL_TIME, onClick = { onSelectTab(BoardTab.ALL_TIME) }, text = { Text("All time") })
        }
        if (hasProfile == false) {
            TextButton(onClick = onOpenAccount, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(PROFILE_HINT, fontWeight = FontWeight.SemiBold)
            }
        }
        val error = state.error
        when {
            error != null -> ErrorBanner(error, onRetry = onRetry, modifier = Modifier.padding(16.dp))
            state.loading && state.rows.isEmpty() ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.rows.isEmpty() -> Text("Nobody is on the board yet.", Modifier.padding(16.dp))
            else -> BoardList(state.rows, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BoardList(rows: List<BoardRow>, modifier: Modifier = Modifier) {
    val split = remember(rows) { splitPodium(rows) }
    val listState = rememberLazyListState()
    val pinned by remember(rows) {
        derivedStateOf { pinnedOwnRow(rows, listState.layoutInfo.visibleItemsInfo.map { it.key }) }
    }
    var barHeightPx by remember { mutableIntStateOf(0) }
    val bottomPadding = if (pinned != null) with(LocalDensity.current) { barHeightPx.toDp() } else 0.dp
    Box(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = bottomPadding)) {
            item(key = PODIUM_KEY) { Podium(split.podium) }
            split.rest.forEachIndexed { i, row ->
                // The server appends the own row after a gap when it is outside the top N.
                if (gapBefore(rows, i + 3)) {
                    item(key = gapKey(row)) {
                        Text(
                            "⋮",
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics {},
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item(key = row.userId) { BoardRowItem(row) }
            }
        }
        pinned?.let { row ->
            Surface(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { barHeightPx = it.height },
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
            ) { BoardRowItem(row) }
        }
    }
}

/** Step height for first, second and third place. */
private val PODIUM_STEPS = listOf(64.dp, 48.dp, 36.dp)

/** Avatar size for each podium column, left to right in visual order. */
private val PODIUM_SIZES = listOf(88.dp, 76.dp, 64.dp)

@Composable
private fun Podium(podium: List<BoardRow>) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val p = LocalBrainshelfPalette.current
        for ((index, row) in podiumVisualOrder(podium).withIndex()) {
            val place = placeText(row.rank)
            val background = if (row.isMe) p.accent.copy(alpha = 0.2f) else Color.Transparent
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(background).padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RingedAvatar(row, size = PODIUM_SIZES[index], description = if (row.isMe) "$place, you" else place)
                Text(
                    "@${row.username}",
                    Modifier.padding(top = 8.dp),
                    fontWeight = if (row.isMe) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("${row.score} pts", color = p.ink, style = MaterialTheme.typography.titleMedium)
                if (row.streak > 0) Text("🔥 ${row.streak}", style = MaterialTheme.typography.bodySmall)
                // The step: tallest for first place, tinted gold, silver or bronze.
                Box(
                    Modifier.padding(top = 8.dp).fillMaxWidth().height(PODIUM_STEPS[(row.rank - 1).coerceIn(0, 2)])
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .background(positionRing(row).copy(alpha = 0.35f).compositeOver(p.surface)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${row.rank}", Modifier.clearAndSetSemantics {}, color = p.ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

private fun placeText(rank: Int): String = when (rank) {
    1 -> "1st place"
    2 -> "2nd place"
    else -> "3rd place"
}

/** Keyed on rank, not position, so tied players share a colour: gold, silver and bronze as on the website. */
@Composable
private fun positionRing(row: BoardRow): Color = when {
    row.rank == 1 -> Color(0xFFC9A227)
    row.rank == 2 -> Color(0xFF9AA0A6)
    row.rank == 3 -> Color(0xFFB06A3B)
    row.isMe -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outlineVariant
}

@Composable
private fun RingedAvatar(row: BoardRow, size: Dp, description: String) {
    Box(
        Modifier.border(3.dp, positionRing(row), CircleShape).padding(3.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        PersonAvatar(row.avatarUrl, size = size, initials = boardInitials(row))
    }
}

/** Up to two initials of the display name, else the username's first letter. */
private fun boardInitials(row: BoardRow): String {
    val words = row.displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val letters = when {
        words.size > 1 -> "${words.first()[0]}${words.last()[0]}"
        words.size == 1 -> words[0].take(1)
        else -> row.username.take(1).ifEmpty { "?" }
    }
    return letters.uppercase()
}

@Composable
private fun BoardRowItem(row: BoardRow) {
    val p = LocalBrainshelfPalette.current
    val background = if (row.isMe) p.accent.copy(alpha = 0.2f).compositeOver(p.surface) else p.surface
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(14.dp))
            .background(background).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("${row.rank}", Modifier.width(36.dp).padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
        RingedAvatar(row, size = 40.dp, description = "${row.displayName}'s picture")
        Column(Modifier.weight(1f)) {
            Text("@${row.username}", fontWeight = if (row.isMe) FontWeight.Bold else FontWeight.Normal)
            if (row.streak > 0) Text("🔥 ${row.streak}", style = MaterialTheme.typography.bodySmall)
        }
        Text("${row.score} pts", Modifier.padding(end = 12.dp), color = p.ink, style = MaterialTheme.typography.titleMedium)
    }
}
