package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.social.NO_BOOK
import com.mcosta.mybooks.social.NO_COPY
import com.mcosta.mybooks.social.PRIVATE_BOOK
import com.mcosta.mybooks.social.PROGRESS_SEEN
import com.mcosta.mybooks.social.copyText
import com.mcosta.mybooks.social.finishText
import com.mcosta.mybooks.social.membersText
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.CurrentBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.noBookText
import com.mcosta.mybooks.social.progressText
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.animatedProgress
import com.mcosta.mybooks.ui.social.PersonAvatar
import com.mcosta.mybooks.ui.social.PersonRow
import com.mcosta.mybooks.ui.today

/** One club: what it reads and how far each member is, its suggestions, its earlier books and its members. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClubScreen(viewModel: ClubViewModel, onBack: () -> Unit, onOpenPerson: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // Friends read on meanwhile, and so do I: coming back from the book shows it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); viewModel.dismissMessage() } }
    LaunchedEffect(state.left) { if (state.left) onBack() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Book club") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        val club = state.club
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                club != null -> PullToRefreshBox(isRefreshing = state.loading && !state.busy, onRefresh = viewModel::load, modifier = Modifier.fillMaxSize()) {
                    ClubPage(club, state, viewModel, onOpenPerson)
                }
                state.gone -> Text(state.error.orEmpty(), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
                state.error != null -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LoadProblem(state.error!!, viewModel::load)
                }
                else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
    state.club?.let { ClubSheets(viewModel, state, it) }
}

@Composable
private fun ClubPage(club: Club, state: ClubState, viewModel: ClubViewModel, onOpenPerson: (String) -> Unit) {
    val open = viewModel::open
    val enabled = !state.busy
    val joined = club.members.filter { it.joined }
    LazyColumn(Modifier.fillMaxSize()) {
        block("head") {
            Text(club.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(membersText(joined.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.error?.let { LoadProblem(it, viewModel::load) }
        }
        block("current") {
            Surface(
                shape = clubCardShape, color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (club.current == null) {
                        Text(NO_BOOK, style = MaterialTheme.typography.titleMedium)
                        Text(noBookText(club), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        CurrentBookPart(club.current, enabled, viewModel::showProgress)
                        CopyPart(club.current, state.copyTitle, state.copyProblem, enabled, viewModel::addToLibrary) { open(ClubSheet.ChooseCopy) }
                        HorizontalDivider()
                        for (member in joined) Reader(member, viewModel.me)
                    }
                }
            }
            if (club.organiser) OrganiserButtons(club.current, enabled, open)
        }
        block("suggestions") {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Heading("Suggested books", Modifier.padding(end = 8.dp))
                OutlinedButton(onClick = { open(ClubSheet.Suggest) }, enabled = enabled) { Text("Suggest a book") }
            }
            if (club.suggestions.isEmpty()) {
                Text("No suggestions yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        itemsIndexed(club.suggestions, key = { _, it -> "suggestion${it.id}" }, contentType = { _, _ -> "book" }) { index, suggestion ->
            if (index > 0) BookDivider()
            val mine = suggestion.by != null && suggestion.by.id == viewModel.me
            Suggestion(
                suggestion, mine, enabled,
                onStart = { open(ClubSheet.Start(suggestion.book.title, ClubPick.Suggested(suggestion.id))) }.takeIf { club.organiser },
                onRemove = { viewModel.removeSuggestion(suggestion.id) }.takeIf { club.organiser || mine },
            )
        }
        if (club.earlier.isNotEmpty()) {
            block("earlier") { Heading("Earlier books") }
            itemsIndexed(club.earlier, key = { _, it -> "earlier${it.id}" }, contentType = { _, _ -> "book" }) { index, earlier ->
                if (index > 0) BookDivider()
                ClubBook(earlier.book)
            }
        }
        block("members") { Heading("Members") }
        items(club.members, key = { "member${it.person.id}" }, contentType = { "member" }) { member ->
            Member(
                member, enabled, onClick = { onOpenPerson(member.person.id) },
                onRemove = {
                    if (member.joined) open(ClubSheet.Remove(member.person)) else viewModel.remove(member.person.id)
                }.takeIf { club.organiser && member.person.id != viewModel.me },
            )
        }
        block("club") {
            Buttons {
                if (club.organiser) {
                    OutlinedButton(onClick = { open(ClubSheet.Invite) }, enabled = enabled) { Text("Invite friends") }
                    OutlinedButton(onClick = { open(ClubSheet.Rename) }, enabled = enabled) { Text("Rename") }
                }
                OutlinedButton(onClick = { open(ClubSheet.Leave) }, enabled = enabled) { Text("Leave club") }
                if (club.organiser) {
                    OutlinedButton(onClick = { open(ClubSheet.Close) }, enabled = enabled) {
                        if (enabled) Text("Close club", color = MaterialTheme.colorScheme.error) else Text("Close club")
                    }
                }
            }
        }
    }
}

/** A part of the page, with the page's margins. */
private fun LazyListScope.block(key: String, content: @Composable () -> Unit) = item(key = key, contentType = key) {
    Column(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }

@Composable
private fun CurrentBookPart(current: CurrentBook, enabled: Boolean, onShowProgress: (Boolean) -> Unit) {
    val book = current.book
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BookCover(book.coverUrl, Modifier.width(88.dp).height(132.dp), title = book.title, authors = book.authors)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium)
            if (book.authors.isNotBlank()) {
                Text(book.authors, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            current.finishBy?.let { Text(finishText(it, today()), style = MaterialTheme.typography.bodyMedium) }
            Text(if (current.excluded && !current.shown) PRIVATE_BOOK else PROGRESS_SEEN, style = MaterialTheme.typography.bodyMedium)
            if (current.excluded) {
                OutlinedButton(onClick = { onShowProgress(!current.shown) }, enabled = enabled) {
                    Text(if (current.shown) "Hide my progress" else "Show my progress")
                }
            }
        }
    }
}

/** Which book of my library my progress comes from. */
@Composable
private fun CopyPart(current: CurrentBook, title: String?, problem: String?, enabled: Boolean, onAdd: () -> Unit, onChoose: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (current.copy == null) Text(NO_COPY, style = MaterialTheme.typography.bodyMedium)
        copyText(current.book.title, title)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (current.copy == null) {
            Buttons {
                Button(onClick = onAdd, enabled = enabled) { Text("Add to my library") }
                OutlinedButton(onClick = onChoose, enabled = enabled) { Text("Choose my copy") }
            }
        } else {
            // Its text in line with what is above it.
            TextButton(onClick = onChoose, enabled = enabled, modifier = Modifier.offset(x = (-12).dp)) { Text("Use another copy") }
        }
    }
}

/** A member's line in the current reading: "You" for me, and a bar where the percentage is known. */
@Composable
private fun Reader(member: ClubMember, me: String?) {
    val name = if (member.person.id == me) "You" else member.person.displayName
    val progress = member.progress
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonAvatar(member.person.avatarUrl, size = 32.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // The progress goes below a name that needs the whole line.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, Modifier.alignByBaseline().padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (progress != null) {
                    Text(
                        progressText(progress), Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            progress?.percent?.let { percent ->
                val shown = animatedProgress(percent / 100f)
                LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$name, $percent%" })
            }
        }
    }
}

@Composable
private fun OrganiserButtons(current: CurrentBook?, enabled: Boolean, open: (ClubSheet) -> Unit) = Buttons {
    if (current != null) {
        OutlinedButton(onClick = { open(ClubSheet.FinishDate) }, enabled = enabled) {
            Text(if (current.finishBy == null) "Set a finish date" else "Change finish date")
        }
        OutlinedButton(onClick = { open(ClubSheet.Finish) }, enabled = enabled) { Text("Finish reading") }
    }
    OutlinedButton(onClick = { open(ClubSheet.ChooseBook) }, enabled = enabled) { Text(if (current == null) "Start a book" else "Start another book") }
}

@Composable
private fun Suggestion(suggestion: ClubSuggestion, mine: Boolean, enabled: Boolean, onStart: (() -> Unit)?, onRemove: (() -> Unit)?) {
    val title = suggestion.book.title
    ClubBook(suggestion.book, suggestion.by?.let { "suggested by ${if (mine) "you" else it.displayName}" }) {
        if (onStart != null || onRemove != null) Buttons {
            if (onStart != null) OutlinedButton(onClick = onStart, enabled = enabled, modifier = Modifier.named("Start reading $title")) { Text("Start reading") }
            if (onRemove != null) {
                val lone = if (onStart == null) Modifier.offset(x = (-12).dp) else Modifier
                TextButton(onClick = onRemove, enabled = enabled, modifier = lone.named("Remove $title")) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun BookDivider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp))

@Composable
private fun ClubBook(book: FeedBook, detail: String? = null, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BookCover(book.coverUrl, Modifier.width(44.dp).height(66.dp), title = book.title, authors = book.authors)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleSmall)
            for (line in listOfNotNull(book.authors.ifBlank { null }, detail)) {
                Text(
                    line, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            actions()
        }
    }
}

@Composable
private fun Member(member: ClubMember, enabled: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)?) {
    val person = member.person
    val detail = if (!member.joined) "Invited" else if (member.organiser) "Organiser" else null
    PersonRow(person, onClick, detail) {
        if (onRemove != null) {
            val name = if (member.joined) "Remove ${person.displayName}" else "Take back the invitation to ${person.displayName}"
            TextButton(onClick = onRemove, enabled = enabled, modifier = Modifier.named(name)) { Text(if (member.joined) "Remove" else "Take back") }
        }
    }
}
