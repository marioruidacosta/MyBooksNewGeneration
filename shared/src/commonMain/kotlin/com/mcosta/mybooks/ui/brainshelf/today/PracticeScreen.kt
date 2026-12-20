package com.mcosta.mybooks.ui.brainshelf.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.mcosta.mybooks.ui.brainshelf.common.accent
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
        items(days, key = { it }) { date ->
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${Days.weekdayLabel(date)}, ${date}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Kind.entries.forEach { kind ->
                            AssistChip(
                                onClick = { onOpenPuzzle(date, kind) },
                                label = { Text(kind.title) },
                                leadingIcon = {
                                    Icon(kind.icon, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize), tint = kind.accent())
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
