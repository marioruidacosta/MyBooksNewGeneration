package com.mcosta.mybooks.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.FavouriteNames
import com.mcosta.mybooks.domain.publisherMatchKey
import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.look.TopAppBar
import kotlinx.coroutines.flow.Flow
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.flushEnd
import com.mcosta.mybooks.ui.look.flushStart

/** How many known names are offered while typing. */
private const val OFFERED = 8

/** What the page of one kind of favourite says. */
class FavouriteWords(val title: String, val intro: String, val field: String, val none: String, val inputTag: String)

/** Settings › Favourite authors or publishers: whose new books the bell tells about. Pick from [known] or type a name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavouriteNamesScreen(favourites: FavouriteNames, known: Flow<List<String>>, words: FavouriteWords, onBack: () -> Unit) {
    val names by favourites.names.collectAsState()
    val all by known.collectAsState(emptyList())
    var typed by remember { mutableStateOf("") }
    val chosen = names.map(favourites.sameName).toSet()
    val offered = if (typed.isBlank()) emptyList() else all
        .filter { favourites.sameName(it) !in chosen && typedIn(it, typed.trim()) }
        .take(OFFERED)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(words.title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                words.intro,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text(words.field) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag(words.inputTag),
                )
                TextButton(modifier = Modifier.flushEnd(), enabled = typed.isNotBlank(), onClick = { favourites.add(typed); typed = "" }) { Text("Add") }
            }
            for (name in offered) {
                TextButton(onClick = { favourites.add(name); typed = "" }, modifier = Modifier.flushStart().fillMaxWidth()) {
                    Text(name, Modifier.fillMaxWidth())
                }
            }
            HorizontalDivider()
            if (names.isEmpty()) Text(words.none, style = MaterialTheme.typography.bodyMedium)
            for (name in names) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { favourites.remove(name) }) { Icon(Icons.Filled.Close, "Remove $name") }
                }
            }
        }
    }
}

/** Whether [typed] is part of [name], ignoring case and accents, and punctuation too ("tinta da" finds "Tinta-da-china"). */
private fun typedIn(name: String, typed: String): Boolean =
    searchKey(name).contains(searchKey(typed)) || publisherMatchKey(typed).let { it.isNotEmpty() && it in publisherMatchKey(name) }
