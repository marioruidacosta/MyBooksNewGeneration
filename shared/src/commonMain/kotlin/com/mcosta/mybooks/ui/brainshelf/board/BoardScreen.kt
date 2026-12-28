package com.mcosta.mybooks.ui.brainshelf.board

import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.data.Look
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.isSpecified
import com.mcosta.mybooks.ui.brainshelf.arcade.panel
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
import androidx.compose.ui.graphics.Color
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
    val listState = rememberLazyListState()
    val pinned by remember(rows) {
        derivedStateOf { pinnedOwnRow(rows, listState.layoutInfo.visibleItemsInfo.map { it.key }) }
    }
    var barHeightPx by remember { mutableIntStateOf(0) }
    val bottomPadding = if (pinned != null) with(LocalDensity.current) { barHeightPx.toDp() } else 0.dp
    Box(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding)) {
            rows.forEachIndexed { i, row ->
                // The server appends the own row after a gap when it is outside the top N.
                if (gapBefore(rows, i)) {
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
                tonalElevation = if (LocalLookStyle.current == null) 6.dp else 0.dp,
                shadowElevation = 6.dp,
            ) { BoardRowItem(row) }
        }
    }
}

/** Keyed on rank, not position, so tied players share a colour: gold, silver and bronze as on the website. */
@Composable
private fun positionRing(row: BoardRow): Color = when {
    row.rank == 1 -> Color(0xFFC9A227)
    row.rank == 2 -> Color(0xFF9AA0A6)
    row.rank == 3 -> Color(0xFFB06A3B)
    row.isMe -> if (LocalBrainshelfPalette.current.panelLine.isSpecified) LocalBrainshelfPalette.current.onMine else MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outlineVariant
}

@Composable
private fun RingedAvatar(row: BoardRow, size: Dp, description: String) {
    Box(
        Modifier.border(3.dp, positionRing(row), if (LocalLookStyle.current?.look == Look.PAPERBACK) RectangleShape else CircleShape).padding(3.dp)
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
    val ink = if (row.isMe) p.onMine else p.ink
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)
            .panel(p, RoundedCornerShape(14.dp), if (row.isMe) p.mine else p.surface).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("${row.rank}", Modifier.width(36.dp).padding(start = 12.dp), color = ink, style = MaterialTheme.typography.titleMedium)
        RingedAvatar(row, size = 40.dp, description = "${row.displayName}'s picture")
        Column(Modifier.weight(1f)) {
            Text("@${row.username}", color = ink, fontWeight = if (row.isMe) FontWeight.Bold else FontWeight.Normal)
            if (row.streak > 0) Text("🔥 ${row.streak}", color = ink, style = MaterialTheme.typography.bodySmall)
        }
        Text("${row.score} pts", Modifier.padding(end = 12.dp), color = ink, style = MaterialTheme.typography.titleMedium)
    }
}
