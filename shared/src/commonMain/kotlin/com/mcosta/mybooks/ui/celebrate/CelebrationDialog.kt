package com.mcosta.mybooks.ui.celebrate

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.RatingStars
import com.mcosta.mybooks.ui.components.animatedProgress
import androidx.compose.foundation.layout.Box
import com.mcosta.mybooks.ui.components.Confetti
import com.mcosta.mybooks.ui.look.AlertDialog
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.coverLift

/**
 * "Finished!": the book's cover popping in, what it means for the year, its score and what to remember of it, which
 * both ways out ([onSetGoal], [onFinish]) hand over as typed.
 */
@Composable
fun CelebrationDialog(celebration: Celebration, onRate: (Int) -> Unit, onSetGoal: (String) -> Unit, onFinish: (String) -> Unit) {
    val book = celebration.book
    var shown by remember(book.id) { mutableStateOf(false) }
    LaunchedEffect(book.id) { shown = true }
    var memory by rememberSaveable(book.id) { mutableStateOf("") }
    val scale by animateFloatAsState(if (shown) 1f else 0.6f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    AlertDialog(
        onDismissRequest = { onFinish(memory) },
        icon = { Icon(Icons.Filled.Celebration, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Finished!") },
        text = {
            // A small phone, or the keyboard, leaves less room than the picture and the field need.
            Box(Modifier.verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = coverShape(6.dp), shadowElevation = coverLift(8.dp), modifier = Modifier.scale(scale)) {
                    BookCover(book.coverUrl, Modifier.width(96.dp).height(144.dp), title = book.title, authors = book.authors)
                }
                Text(book.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                celebration.line()?.let { Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
                celebration.challenge?.let { val shown = animatedProgress(it.percent / 100f); LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth()) }
                Text("Your score", style = MaterialTheme.typography.labelLarge)
                RatingStars(book.rating, onRate = { it?.let(onRate) }, size = 32.dp)
                OutlinedTextField(
                    memory, { memory = it },
                    label = { Text("What will you remember?") },
                    supportingText = { Text("Goes to your private notes.") },
                    minLines = 2, maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // A burst over the cover and the news; it goes away by itself (none with reduced motion).
            Confetti(Modifier.matchParentSize())
            }
        },
        confirmButton = { TextButton(onClick = { onFinish(memory) }) { Text("Done") } },
        dismissButton = if (celebration.offersGoal) {
            { TextButton(onClick = { onSetGoal(memory) }) { Text("Set a goal") } }
        } else {
            null
        },
    )
}
