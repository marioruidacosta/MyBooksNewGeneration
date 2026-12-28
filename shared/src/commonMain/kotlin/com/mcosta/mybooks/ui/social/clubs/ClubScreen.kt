package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.domain.currentOccasion
import com.mcosta.mybooks.social.FIVE_BOOKS
import com.mcosta.mybooks.social.PROGRESS_SEEN
import com.mcosta.mybooks.social.firstBookText
import com.mcosta.mybooks.social.membersText
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.MAX_CLUB_READINGS
import com.mcosta.mybooks.social.monthText
import com.mcosta.mybooks.social.suggestedText
import com.mcosta.mybooks.ui.components.OwlMascot
import com.mcosta.mybooks.ui.look.TopAppBar
import com.mcosta.mybooks.ui.theme.LocalLook
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.PageBlock
import com.mcosta.mybooks.ui.look.underBar

/** One club: the books it reads and how far each member is, its suggestions, what it has read and its members. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClubScreen(viewModel: ClubViewModel, onBack: () -> Unit, onOpenPerson: (String) -> Unit, onOpenBook: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val club = state.club
    // Friends read on meanwhile, and so do I: coming back from the book shows it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); viewModel.dismissMessage() } }
    LaunchedEffect(state.left) { if (state.left) onBack() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (club != null) MoreMenu("Club options", clubMenu(club, viewModel::open), !state.busy) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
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
    club?.let { ClubSheets(viewModel, state, it, onOpenBook) }
}

private fun clubMenu(club: Club, open: (ClubSheet) -> Unit) = listOfNotNull(
    MenuItem("Rename club") { open(ClubSheet.Rename) }.takeIf { club.organiser },
    MenuItem("Leave club") { open(ClubSheet.Leave) },
    MenuItem("Close club", danger = true) { open(ClubSheet.Close) }.takeIf { club.organiser },
)

@Composable
private fun ClubPage(club: Club, state: ClubState, viewModel: ClubViewModel, onOpenPerson: (String) -> Unit) {
    val open = viewModel::open
    val enabled = !state.busy
    val joined = club.members.filter { it.joined }
    val full = club.readings.size >= MAX_CLUB_READINGS
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
        item(key = "head", contentType = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PageBlock(Modifier.padding(top = underBar), bleed = 16.dp) {
                    ClubHeading(club.name, style = ClubType.clubName)
                    Row(
                        Modifier.padding(top = 10.dp, bottom = if (LocalLook.current == Look.PAPERBACK) 14.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Faces(joined.map { it.person }, MaterialTheme.colorScheme.background)
                        Soft(membersText(joined.size))
                    }
                }
                state.error?.let { LoadProblem(it, viewModel::load) }
            }
        }
        if (club.readings.isEmpty()) {
            item(key = "first", contentType = "first") { FirstBook(club, enabled, open) }
        } else {
            section("Reading now") { Soft(PROGRESS_SEEN, Modifier.offset(y = (-8).dp)) }
            items(club.readings, key = { "reading${it.id}" }, contentType = { "reading" }) { reading ->
                ReadingCard(
                    reading, joined, viewModel.me, state.copies[reading.id]?.title, alone = club.readings.size == 1, enabled,
                    problem = state.copyProblem?.takeIf { it.reading == reading.id }?.text,
                    onOpen = { open(ClubSheet.Details(reading.id)) },
                    onEdit = { open(ClubSheet.EditReading(reading)) }.takeIf { club.organiser },
                    onAdd = { viewModel.addToLibrary(reading) }, onChooseCopy = { open(ClubSheet.ChooseCopy(reading)) },
                    onShow = { viewModel.showProgress(reading.id, it) }, Modifier.padding(bottom = 14.dp),
                )
            }
            item(key = "next", contentType = "next") {
                ButtonPair {
                    if (club.organiser) {
                        ClubButton("Start another book", { open(ClubSheet.ChooseBook) }, half(), enabled && !full, icon = ClubIcons.book)
                    }
                    ClubButton("Suggest a book", { open(ClubSheet.Suggest) }, half(), enabled, icon = ClubIcons.plus)
                }
                if (club.organiser && full) Soft(FIVE_BOOKS, Modifier.padding(top = 8.dp))
            }
        }
        if (club.suggestions.isNotEmpty()) {
            section("Suggested books")
            items(club.suggestions, key = { "suggestion${it.id}" }, contentType = { "suggestion" }) { suggestion ->
                SuggestionCard(
                    suggestion, viewModel.me, club.organiser, enabled, canStart = !full,
                    onOpen = { open(ClubSheet.Details(suggestion.id)) }, onVote = { viewModel.vote(suggestion, it) },
                    onStart = { open(ClubSheet.Start(suggestion.book, ClubPick.Suggested(suggestion.id))) },
                )
            }
        }
        if (club.earlier.isNotEmpty()) {
            section("Read together")
            item(key = "shelf", contentType = "shelf") { Shelf(club.earlier) { open(ClubSheet.Details(it)) } }
        }
        section("Members")
        items(club.members, key = { "member${it.person.id}" }, contentType = { "member" }) { member ->
            val person = member.person
            MemberRow(member, onClick = { onOpenPerson(person.id) }) {
                if (club.organiser && person.id != viewModel.me) {
                    val item = if (member.joined) MenuItem("Remove from club", danger = true) { open(ClubSheet.Remove(person)) }
                    else MenuItem("Take back invitation") { viewModel.remove(person.id) }
                    MoreMenu("Options for ${person.displayName}", listOf(item), enabled)
                }
            }
        }
        if (club.organiser) item(key = "invite", contentType = "invite") { InviteRow(enabled) { open(ClubSheet.Invite) } }
    }
}

/** A heading, with the room above it that starts another part of the page. */
private fun LazyListScope.section(title: String, note: @Composable () -> Unit = {}) = item(key = title, contentType = "section") {
    Column {
        ClubHeading(title, Modifier.padding(top = 26.dp, bottom = 10.dp))
        note()
    }
}

/** What a club without a book shows: a question, and what this person can do. */
@Composable
private fun FirstBook(club: Club, enabled: Boolean, open: (ClubSheet) -> Unit) = ClubCard(Modifier.padding(top = 18.dp)) {
    val (question, answer) = firstBookText(club)
    val button = Modifier.widthIn(max = 352.dp).fillMaxWidth()
    Column(Modifier.padding(24.dp, 22.dp, 24.dp, 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        OwlMascot(Modifier.size(112.dp), remember { currentOccasion() })
        ClubHeading(question, style = ClubType.question.copy(textAlign = TextAlign.Center))
        Soft(answer, Modifier.padding(bottom = 6.dp), ClubType.body.copy(textAlign = TextAlign.Center))
        if (club.organiser) ClubButton("Start a book", { open(ClubSheet.ChooseBook) }, button, enabled, primary = true)
        ClubButton("Suggest a book", { open(ClubSheet.Suggest) }, button, enabled, primary = !club.organiser)
    }
}

/** A suggested book, which opens its details; under it my vote or, for the organiser and whoever suggested it, the totals. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionCard(
    suggestion: ClubSuggestion, me: String?, organiser: Boolean, enabled: Boolean, canStart: Boolean,
    onOpen: () -> Unit, onVote: (Boolean?) -> Unit, onStart: () -> Unit,
) = ClubCard(Modifier.padding(bottom = 10.dp)) {
    val book = suggestion.book
    Column {
        Row(
            Modifier.clickable(onClickLabel = "Show details", role = Role.Button, onClick = onOpen).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ClubCover(book, 58.dp)
            Column(Modifier.weight(1f)) {
                Text(book.title, style = ClubType.part, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (book.authors.isNotBlank()) Soft(book.authors, maxLines = 2)
                suggestion.by?.let { by ->
                    Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Face(by, 20.dp)
                        Soft(suggestedText(by, me), style = ClubType.tiny)
                    }
                }
            }
            Icon(ClubIcons.forward, contentDescription = null, Modifier.align(Alignment.CenterVertically).size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider()
        if (organiser || suggestion.isBy(me)) {
            FlowRow(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(12.dp, 8.dp), Arrangement.SpaceBetween, Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                Alignment.CenterVertically,
            ) {
                Totals(suggestion, Modifier.padding(end = 14.dp))
                if (organiser) ClubButton("Start reading", onStart, Modifier.named("Start reading ${book.title}"), enabled && canStart, primary = true, small = true)
            }
        } else {
            VoteButtons(suggestion, enabled, onVote)
        }
    }
}

/** The books read together, standing on a plank that stays while they slide along it. Each opens its details. */
@Composable
private fun Shelf(books: List<EarlierBook>, onOpen: (Long) -> Unit) {
    val plank = when (LocalLook.current) {
        Look.READING_ROOM -> Color(0xFF6B4126)
        Look.AZULEJO -> Color(0xFF1B49A8)
        Look.PAPERBACK, Look.INK -> MaterialTheme.colorScheme.onSurface
        else -> Color(0xFF8A6844)
    }
    LazyRow(
        Modifier.fillMaxWidth().drawBehind { drawRect(plank, Offset(0f, 105.dp.toPx()), Size(size.width, 9.dp.toPx())) },
        contentPadding = PaddingValues(10.dp, 12.dp, 10.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(books, key = { it.id }, contentType = { "book" }) { (id, book, endedAt) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.clickable(onClickLabel = "Show details", role = Role.Button) { onOpen(id) }.named(book.title)) { ClubCover(book, 62.dp) }
                Soft(monthText(endedAt), Modifier.padding(top = 15.dp), ClubType.tiny, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MemberRow(member: ClubMember, onClick: () -> Unit, menu: @Composable () -> Unit) {
    val person = member.person
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 62.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Face(person, 38.dp, if (member.joined) Modifier else Modifier.alpha(0.55f))
            Column {
                Text(person.displayName, style = ClubType.strong)
                Soft(if (!member.joined) "Invited" else if (member.organiser) "Organiser" else "@${person.username}")
            }
        }
        menu()
    }
    HorizontalDivider()
}

@Composable
private fun InviteRow(enabled: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled, role = Role.Button, onClick = onClick).alpha(if (enabled) 1f else 0.5f),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).dashed(accent, 19.dp), Alignment.Center) { Icon(ClubIcons.plus, contentDescription = null, tint = accent) }
        Text("Invite friends", color = accent, style = ClubType.strong)
    }
}
