package com.mcosta.mybooks.ui.brainshelf.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.brainshelf.GameError

fun GameError.userText(): String = when (this) {
    GameError.Network -> "No connection. Check your network and try again."
    GameError.NotGenerated -> "Today's puzzles are not ready yet. Try again in a minute."
    GameError.AuthUnavailable -> "Could not sign you in right now. Try again in a moment."
    GameError.Unauthorized -> "Your session expired. Try again."
    GameError.FutureDay -> "That day has not started yet."
    GameError.Finished -> "This puzzle is already finished."
    GameError.Conflict -> "Something changed while you played. Try again."
    GameError.InvalidItem, GameError.BadRequest, GameError.NoPuzzle, is GameError.Unknown -> "Something went wrong. Try again."
}

/** A retry message that sits above the content, so what the player typed stays on screen. */
@Composable
fun ErrorBanner(error: GameError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(error.userText(), Modifier.politeLive(), color = MaterialTheme.colorScheme.onErrorContainer)
            Button(onClick = onRetry) { Text("Try again") }
        }
    }
}
