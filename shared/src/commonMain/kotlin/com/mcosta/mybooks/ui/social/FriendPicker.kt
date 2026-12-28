package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.socialMessage
import com.mcosta.mybooks.ui.look.OutlinedButton
import kotlinx.coroutines.CancellationException

/** My friends by name, loaded once, for [content]; until then what is going on, and [none] when there are none. */
@Composable
fun WithFriends(load: suspend () -> List<Person>, none: String, content: @Composable (List<Person>) -> Unit) {
    var friends by remember { mutableStateOf<List<Person>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        try {
            friends = load().sortedBy { it.displayName.lowercase() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = socialMessage(e)
        }
    }
    val people = friends
    when {
        error != null -> {
            Text(error!!, color = MaterialTheme.colorScheme.error, textDecoration = errorLine)
            OutlinedButton(onClick = { attempt++ }) { Text("Retry") }
        }
        people == null -> Text("Loading friends…", style = MaterialTheme.typography.bodyMedium)
        people.isEmpty() -> Text(none, style = MaterialTheme.typography.bodyMedium)
        else -> content(people)
    }
}

/** A list of friends with ticks. Past [max], the ones not chosen can't be ticked. */
@Composable
fun FriendPicker(friends: List<Person>, chosen: Set<String>, onToggle: (String) -> Unit, max: Int) {
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
        items(friends, key = { it.id }, contentType = { "friend" }) { person ->
            val ticked = person.id in chosen
            PersonRow(person, onClick = { if (ticked || chosen.size < max) onToggle(person.id) }) {
                Checkbox(
                    checked = ticked,
                    onCheckedChange = null,
                    enabled = ticked || chosen.size < max,
                    // Read with the person's row, which is what is tapped.
                    modifier = Modifier.semantics { toggleableState = ToggleableState(ticked) },
                )
            }
        }
    }
}

/** [this] with [id] added, or taken out. */
fun Set<String>.toggled(id: String): Set<String> = if (id in this) this - id else this + id
