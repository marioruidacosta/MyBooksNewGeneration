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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.mcosta.mybooks.data.FavouriteAuthors
import com.mcosta.mybooks.domain.authorKey
import com.mcosta.mybooks.domain.searchKey
import kotlinx.coroutines.flow.Flow

/** How many of the library's authors are offered while typing. */
private const val OFFERED = 8

/** Settings › Favourite authors: the authors whose new books the bell tells about. Pick from [libraryAuthors] or type a name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavouriteAuthorsScreen(favourites: FavouriteAuthors, libraryAuthors: Flow<List<String>>, onBack: () -> Unit) {
    val names by favourites.names.collectAsState()
    val library by libraryAuthors.collectAsState(emptyList())
    var typed by remember { mutableStateOf("") }
    val chosen = names.map { authorKey(it) }.toSet()
    val offered = if (typed.isBlank()) emptyList() else library
        .filter { authorKey(it) !in chosen && searchKey(it).contains(searchKey(typed.trim())) }
        .take(OFFERED)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Favourite authors") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "The bell tells you when New in Portugal has a new book by one of them that isn't in your library.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text("Author") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("favourite-author-input"),
                )
                TextButton(enabled = typed.isNotBlank(), onClick = { favourites.add(typed); typed = "" }) { Text("Add") }
            }
            for (name in offered) {
                TextButton(onClick = { favourites.add(name); typed = "" }, modifier = Modifier.fillMaxWidth()) {
                    Text(name, Modifier.fillMaxWidth())
                }
            }
            HorizontalDivider()
            if (names.isEmpty()) Text("No favourite authors yet. Type a name above.", style = MaterialTheme.typography.bodyMedium)
            for (name in names) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { favourites.remove(name) }) { Icon(Icons.Filled.Close, "Remove $name") }
                }
            }
        }
    }
}

/** The library's authors, each once (as first written), sorted. */
fun authorNames(authorsFields: List<String>): List<String> {
    val known = LinkedHashMap<String, String>()
    for (field in authorsFields) for (name in field.split(',').map { it.trim() }.filter { it.isNotEmpty() }) known.getOrPut(authorKey(name)) { name }
    return known.values.sortedBy { searchKey(it) }
}
