package com.mcosta.mybooks.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.domain.datesText
import com.mcosta.mybooks.domain.shortText
import com.mcosta.mybooks.ui.activity.ActivityCard
import com.mcosta.mybooks.ui.activity.countText
import com.mcosta.mybooks.ui.activity.text
import com.mcosta.mybooks.ui.components.animatedProgress

/** "Your reading activity": every challenge, one card at a time, each the whole width; swipe between them. */
@Composable
internal fun ActivityCarousel(cards: List<ActivityCard>, onClick: (ActivityCard) -> Unit, modifier: Modifier = Modifier) {
    if (cards.isEmpty()) return
    val pager = rememberPagerState { cards.size }
    // When a card comes or goes (a goal set, a challenge synced in), the one being looked at stays in view.
    val ids = cards.map { it.id() }
    var shownIds by remember { mutableStateOf(ids) }
    LaunchedEffect(ids) {
        if (ids != shownIds) {
            pager.scrollToPage(pageAfter(shownIds, pager.currentPage, ids))
            shownIds = ids
        }
    }
    Column(modifier.fillMaxWidth()) {
        Text(
            "Your reading activity",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        HorizontalPager(
            pager,
            // The whole width, as the rest of Home: the dots say there are more.
            contentPadding = PaddingValues(horizontal = 16.dp),
            // As wide as the margin, so the next card starts at the screen edge (none of it shows).
            pageSpacing = 16.dp,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.testTag("activityPager"),
        ) { page -> ChallengeCard(cards[page]) { onClick(cards[page]) } }
        if (cards.size > 1) {
            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).testTag("activityDots")
                    .semantics { contentDescription = "Challenge ${pager.currentPage + 1} of ${cards.size}" },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(cards.size) { i ->
                    val color = if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                }
            }
        }
    }
}

/** Which card this is, whatever its progress: this year's invitation and its challenge are the same card. */
private fun ActivityCard.id(): String = when (this) {
    is ActivityCard.Invite -> "year-$year"
    is ActivityCard.Year -> "year-${challenge.progress.year}"
    is ActivityCard.Dated -> "dated-${progress.challenge.id}"
}

/** The page that shows, in the cards [now], the card that was at [page] in [before]; the nearest one left if it's gone. */
internal fun pageAfter(before: List<String>, page: Int, now: List<String>): Int =
    before.getOrNull(page)?.let(now::indexOf)?.takeIf { it >= 0 } ?: page.coerceAtMost(now.lastIndex).coerceAtLeast(0)

/** One challenge, as Home's card always showed this year's; or the invitation to set this year's goal. */
@Composable
private fun ChallengeCard(card: ActivityCard, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (card) {
                is ActivityCard.Invite -> {
                    Text("Set your ${card.year} reading goal", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Choose how many books you want to read this year and follow your progress.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is ActivityCard.Year -> Progress(
                    "${card.challenge.progress.year} Reading Challenge", card.challenge.progress, card.challenge.pace.text(),
                )
                is ActivityCard.Dated -> {
                    val c = card.progress.challenge
                    val line = if (card.progress.pace == Pace.Upcoming) "Starts on ${c.start.shortText()}" else card.progress.pace.text()
                    Progress(c.name, ChallengeProgress(c.start.year, c.goal, card.progress.read), "${c.datesText()} · $line")
                }
            }
        }
    }
}

@Composable
private fun Progress(title: String, progress: ChallengeProgress, line: String) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(progress.countText(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text("${progress.percent}%", style = MaterialTheme.typography.bodyMedium)
    }
    val shown = animatedProgress(progress.percent / 100f)
    LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
    Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
