package com.mcosta.mybooks.ui.social

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.socialMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One activity and who liked it; [entry] null once loaded means it is gone (or no longer visible). */
data class ActivityEntryState(val loading: Boolean = true, val entry: FeedEntry? = null, val likers: List<Person> = emptyList(), val error: String? = null)

class ActivityEntryViewModel(private val social: SocialServices, private val id: Long) : ViewModel() {
    private val _state = MutableStateFlow(ActivityEntryState())
    val state: StateFlow<ActivityEntryState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = try {
                val entry = social.activity.activityEntry(id)
                ActivityEntryState(loading = false, entry = entry, likers = if (entry == null) emptyList() else social.activity.likers(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ActivityEntryState(loading = false, error = socialMessage(e))
            }
        }
    }
}

/** Where a like notification opens: the activity, as in the feed, with who liked it below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityEntryScreen(viewModel: ActivityEntryViewModel, onBack: () -> Unit, onOpenPerson: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Activity") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        val entry = state.entry
        when {
            state.loading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            entry == null -> Text(
                state.error ?: "This activity is no longer available.",
                Modifier.padding(padding).padding(24.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            else -> Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
                FeedEntryCard(
                    entry = entry,
                    onPerson = { onOpenPerson(entry.actor.id) },
                    onBook = {},
                    onLike = null,
                    onLikers = {},
                    onReport = null,
                )
                HorizontalDivider()
                Text("Liked by", Modifier.padding(16.dp, 12.dp), style = MaterialTheme.typography.titleMedium)
                for (p in state.likers) PersonRow(p, onClick = { onOpenPerson(p.id) })
            }
        }
    }
}
