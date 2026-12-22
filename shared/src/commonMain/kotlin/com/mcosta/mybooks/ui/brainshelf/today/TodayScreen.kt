package com.mcosta.mybooks.ui.brainshelf.today

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.DayView
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.common.Countdown
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.brainshelf.arcade.Button3D
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.dayMax
import com.mcosta.mybooks.ui.brainshelf.arcade.nextToPlay
import com.mcosta.mybooks.ui.brainshelf.common.kind
import com.mcosta.mybooks.ui.brainshelf.common.title
import com.mcosta.mybooks.platform.TextSharer
import com.mcosta.mybooks.ui.LocalPlatformServices
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    clock: () -> Instant,
    onOpenPuzzle: (date: String, kind: Kind) -> Unit,
    onPractice: () -> Unit,
    /** True with a community profile: a finished day can be posted to the feed. */
    canPost: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    TodayContent(state, clock, viewModel::refresh, onOpenPuzzle, onPractice, modifier, onPost = viewModel::post.takeIf { canPost })
}

@Composable
internal fun TodayContent(
    state: TodayUiState,
    clock: () -> Instant,
    onRetry: () -> Unit,
    onOpenPuzzle: (date: String, kind: Kind) -> Unit,
    onPractice: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null hides "Post to Community" (no community profile). */
    onPost: (() -> Unit)? = null,
) {
    val sharer = LocalPlatformServices.current.textSharer
    val shareMessage = remember(state.date, state.puzzles, state.streak) {
        state.date?.let { shareText(DayView(it, state.puzzles), state.streak, AppShareLabels) }
    }
    val ordered = remember(state.puzzles) { state.puzzles.sortedBy { it.kind } }
    val p = LocalBrainshelfPalette.current
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val date = state.date
        if (date != null) item { TodayHud(date, state.streak, state.dayScore) }
        state.error?.let { error -> item { ErrorBanner(error, onRetry) } }
        if (state.loading && state.puzzles.isEmpty() && state.error == null) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            }
        }
        if (date != null && state.puzzles.isNotEmpty()) {
            val day = DayView(date, state.puzzles)
            val next = nextToPlay(day)
            item { TodayPoints(todaySummary(day), dayMax(day)) }
            items(ordered.chunked(2), key = { row -> row.first().kind }) { row ->
                TileRow(row, next, onOpen = { onOpenPuzzle(date, it) })
            }
            if (next != null) {
                item {
                    Button3D("Continue: ${next.title}", { onOpenPuzzle(date, next) }, p.accent, p.onAccent, Modifier.fillMaxWidth(), leading = "▶")
                }
            }
            state.nextTrioAt?.let { at ->
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Countdown(at, clock) } }
            }
            if (shareMessage != null && sharer != null) item { ShareButton(shareMessage, sharer) }
            if (shareMessage != null && onPost != null) item { PostToCommunity(state.post, onPost) }
        }
        item {
            OutlinedButton(onClick = onPractice, modifier = Modifier.fillMaxWidth()) {
                Text("Practice past days")
            }
        }
    }
}

/** Shown only once every puzzle of the day is finished; sends the plain-text result through the system chooser. */
@Composable
private fun ShareButton(text: String, sharer: TextSharer) {
    Button(
        onClick = { sharer.share(text) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text("Share result")
    }
}

/** Shown with the share button once the day is finished; the server checks the day again and builds the post. */
@Composable
private fun PostToCommunity(post: PostState, onPost: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (post == PostState.POSTED) {
            Text("Posted to Community", fontWeight = FontWeight.SemiBold)
        } else {
            OutlinedButton(onClick = onPost, enabled = post != PostState.POSTING, modifier = Modifier.fillMaxWidth()) {
                Text("Post to Community")
            }
            when (post) {
                PostState.SHARING_OFF -> Text("Turn on sharing your activity in Account to post.", style = MaterialTheme.typography.bodySmall)
                PostState.FAILED -> Text("Could not post your result. Try again.", style = MaterialTheme.typography.bodySmall)
                else -> {}
            }
        }
    }
}

object AppShareLabels : ShareLabels {
    override fun title(number: Int) = "Brainshelf #${number}"
    override fun points(score: Int) = "${score} pts"
    override fun streak(days: Int) = "\uD83D\uDD25${days}"
    override val link: String get() = "https://marioruidacosta.github.io/MyBooksNewGeneration/app/brainshelf"
    override fun mark(status: Status) = when (status) {
        Status.SOLVED -> "\u2713"
        Status.FAILED -> "\u2717"
        Status.GAVE_UP -> "\u2796"
        Status.PLAYING -> error("unfinished puzzles are never shared")
    }
}

/** "Sun 13 Dec" for a "2026-12-13" date. */
internal fun shortDate(date: String): String {
    val day = LocalDate.parse(date)
    fun short(name: String) = name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "${short(day.dayOfWeek.name)} ${day.day} ${short(day.month.name)}"
}

