package com.mcosta.mybooks.ui.home

import com.mcosta.mybooks.ui.look.factStyle
import com.mcosta.mybooks.ui.look.PageDot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import com.mcosta.mybooks.ui.look.ElevatedCard
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.PageBlock
import com.mcosta.mybooks.ui.look.RedLine
import com.mcosta.mybooks.ui.look.SectionName
import com.mcosta.mybooks.ui.look.underName
import com.mcosta.mybooks.ui.look.underTabShape
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.data.Look
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** "Your reading activity": every current challenge, one card at a time, each the whole width; swipe between them. */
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
    val paperback = LocalLookStyle.current?.look == Look.PAPERBACK
    PageBlock((if (paperback) Modifier.padding(top = 16.dp, bottom = 14.dp) else Modifier).then(modifier).fillMaxWidth()) {
        SectionName("Your reading activity", sectionHeading, Modifier.padding(start = 16.dp, end = 16.dp, bottom = underName(if (paperback) 4.dp else 8.dp)))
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
                repeat(cards.size) { i -> PageDot(i == pager.currentPage, 6.dp) }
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
    ChallengeFrame(onClick) {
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

/** The card a challenge is on; in Paperback it is printed straight on the block of colour. */
@Composable
private fun ChallengeFrame(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalLookStyle.current?.look == Look.PAPERBACK) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    } else {
        ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = underTabShape) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
        }
    }
}

@Composable
private fun Progress(title: String, progress: ChallengeProgress, line: String) {
    val look = LocalLookStyle.current?.look
    Text(title, if (look == Look.CARD_CATALOGUE) Modifier.redLine() else Modifier, style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (look == Look.PAPERBACK) PosterCount(progress.countText(), Modifier.weight(1f).alignByBaseline())
        else Text(progress.countText(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text("${progress.percent}%", if (look == Look.PAPERBACK) Modifier.alignByBaseline() else Modifier, style = factStyle(MaterialTheme.typography.bodyMedium))
    }
    val shown = animatedProgress(progress.percent / 100f)
    LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
    Text(line, style = factStyle(MaterialTheme.typography.bodyMedium), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "18 of 24 books" with its first number as large as a price on a cover. */
@Composable
private fun PosterCount(text: String, modifier: Modifier) {
    val poster = MaterialTheme.typography.displayLarge
    val count = text.substringBefore(' ')
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 74.sp, letterSpacing = (-0.05).em)) { append(count) }
            append(text.removePrefix(count))
        },
        modifier, style = poster.copy(fontSize = 28.sp, lineHeight = 66.sp), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
    )
}

/** The red line under the heading of an index card. */
private fun Modifier.redLine(): Modifier = fillMaxWidth().drawBehind {
    drawRect(RedLine, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
}.padding(bottom = 6.dp)
