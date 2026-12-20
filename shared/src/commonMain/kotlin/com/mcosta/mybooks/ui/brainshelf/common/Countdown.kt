package com.mcosta.mybooks.ui.brainshelf.common

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.time.Instant
import kotlinx.coroutines.delay

/** "Next puzzles in" with the time left as a large number, ticking once a second until [target]. */
@Composable
fun Countdown(target: Instant, clock: () -> Instant, modifier: Modifier = Modifier) {
    var remaining by remember(target) { mutableLongStateOf(secondsUntil(target, clock())) }
    LaunchedEffect(target) {
        while (remaining > 0) {
            delay(1_000)
            remaining = secondsUntil(target, clock())
        }
    }
    Column(modifier) {
        Text(
            "Next puzzles in",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatCountdown(remaining),
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"), // steady digits
        )
    }
}

private fun secondsUntil(target: Instant, now: Instant): Long = (target - now).inWholeSeconds.coerceAtLeast(0)

internal fun formatCountdown(seconds: Long): String =
    listOf(seconds / 3600, seconds % 3600 / 60, seconds % 60).joinToString(":") { it.toString().padStart(2, '0') }
