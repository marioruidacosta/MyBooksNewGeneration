package com.mcosta.mybooks.ui.brainshelf.today

import com.mcosta.mybooks.ui.brainshelf.arcade.panel
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mcosta.mybooks.ui.brainshelf.arcade.DarkInk
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.brainshelf.game.Days
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.ui.brainshelf.common.icon
import com.mcosta.mybooks.ui.brainshelf.common.title
import kotlin.time.Instant

/** Every past day since the first day, newest first; a past day's puzzles score nothing. */
@Composable
fun PracticeScreen(
    clock: () -> Instant,
    onOpenPuzzle: (date: String, kind: Kind) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val days = Days.pastDays(Days.todayUtc(clock()))
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Practice", style = MaterialTheme.typography.headlineMedium)
            }
            Text(
                "Replay any earlier day. Practice scores nothing.",
                Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (days.isEmpty()) {
            item { Text("No earlier days yet. Come back tomorrow.") }
        }
        items(days, key = { it }) { date -> PracticeDay(date, onOpenPuzzle) }
    }
}

/** A past day: its date, and one small square per game in the game's colour. */
@Composable
private fun PracticeDay(date: String, onOpenPuzzle: (date: String, kind: Kind) -> Unit) {
    val p = LocalBrainshelfPalette.current
    Column(
        Modifier.fillMaxWidth().panel(p, RoundedCornerShape(16.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("${Days.weekdayLabel(date)}, $date", color = p.ink, style = MaterialTheme.typography.titleMedium)
        // Six squares share the row: 48 dp each at a 360 dp wide screen.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Kind.entries.forEach { kind ->
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(kind.game)
                        .clickable(role = Role.Button) { onOpenPuzzle(date, kind) }
                        .semantics { contentDescription = kind.title },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(kind.icon, contentDescription = null, tint = DarkInk, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}
