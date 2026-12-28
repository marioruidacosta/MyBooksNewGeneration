package com.mcosta.mybooks.ui.activity

import com.mcosta.mybooks.ui.components.plainError
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.mcosta.mybooks.APP_FILE_PREFIX
import com.mcosta.mybooks.APP_NAME
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.domain.CardBook
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.domain.cardData
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.RatingStars
import com.mcosta.mybooks.ui.look.LinearProgressIndicator
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.TopAppBar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.Month
import kotlin.math.roundToInt
import com.mcosta.mybooks.ui.components.CountUp
import com.mcosta.mybooks.ui.look.Scaffold
import com.mcosta.mybooks.ui.look.cardShape
import com.mcosta.mybooks.ui.look.lookCard
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.theme.LocalLookStyle

/** A year of reading as a single card, made to be shared as a picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearReviewScreen(viewModel: YearReviewViewModel, onOpenBook: (Long) -> Unit) {
    val review by viewModel.review.collectAsStateWithLifecycle()
    val sharer = LocalPlatformServices.current.imageSharer
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var sharing by remember { mutableStateOf(false) }
    val published by viewModel.published.collectAsStateWithLifecycle()
    val publishing by viewModel.publishing.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("${viewModel.year} in review") },
                actions = {
                    if (sharer != null && review != null) {
                        IconButton(enabled = !sharing, onClick = {
                            sharing = true
                            scope.launch {
                                try {
                                    sharer.share(layer.toImageBitmap(), "$APP_FILE_PREFIX-${viewModel.year}")
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    snackbar.showSnackbar(plainError(e, "Couldn't share the picture. Try again."))
                                } finally {
                                    sharing = false
                                }
                            }
                        }) { Icon(Icons.Filled.Share, "Share as a picture") }
                    }
                },
            )
        },
    ) { padding ->
        val r = review
        if (r == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            // Beside Share (in the bar): the card for friends, in the community.
            if (viewModel.canPublish) {
                OutlinedButton(onClick = viewModel::publish, enabled = !publishing, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Text(if (published) "Published · Update" else "Publish to community")
                }
            }
            val card = remember(r) { cardData(r) }
            // The picture Share sends: drawn off screen into [layer] only, at 1080 × 1350 whatever the phone.
            Box(Modifier.size(0.dp)) {
                CompositionLocalProvider(LocalDensity provides Density(PICTURE_DENSITY, fontScale = 1f)) {
                    Box(
                        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                            .requiredSize(PICTURE_WIDTH_DP.dp, PICTURE_HEIGHT_DP.dp)
                            // A copy of the card, never seen: screen readers skip it.
                            .clearAndSetSemantics { testTag = REVIEW_PICTURE_TAG }
                            .drawWithContent { layer.record { this@drawWithContent.drawContent() } },
                    ) { ReviewPicture(card) }
                }
            }
            ReviewCard(card, onOpenBook)
        }
    }
}

/** Tags the hidden picture Share draws. */
const val REVIEW_PICTURE_TAG = "review-picture"

/** A card book's cover: one's own (its photo included), else an https cover, else the generated title cover. */
@Composable
private fun CardCover(b: CardBook, modifier: Modifier) = BookCover(b.cover, modifier, title = b.title, authors = "")

/**
 * A year of reading as a single card, made to be shared as a picture. Drawn from the card's data, so a friend's
 * published review looks the same; without [onOpenBook] (a friend's card) its books don't open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewCard(c: ReviewCardData, onOpenBook: ((Long) -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().then(
            LocalLookStyle.current?.let { Modifier.lookCard(it) } ?: Modifier.clip(cardShape(24.dp)).background(colors.surfaceContainerLow),
        ).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column {
            Text("My ${c.year} in books", style = MaterialTheme.typography.headlineMedium)
            if (c.books == 0) {
                Text("No books finished in ${c.year}.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (c.books == 0) return@Column

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigNumber(c.books.toString(), if (c.books == 1) "book" else "books", Modifier.weight(1f), count = c.books)
            BigNumber(groupedNumber(c.pages), "pages", Modifier.weight(1f), count = c.pages, format = ::groupedNumber)
            c.average?.let { BigNumber("${(it * 10).roundToInt() / 10.0} ★", "average", Modifier.weight(1f)) }
        }

        c.goal?.let { goal ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val percent = c.books * 100 / goal
                Text(
                    if (c.books >= goal) "Reading challenge done: ${c.books} of $goal 🎉" else "Reading challenge: ${c.books} of $goal ($percent%)",
                    style = MaterialTheme.typography.titleSmall,
                )
                LinearProgressIndicator(progress = { (c.books.toFloat() / goal).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth())
            }
        }

        if (c.favourites.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("Favourites")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (b in c.favourites) {
                        val id = b.bookId
                        val open = if (onOpenBook != null && id != null) Modifier.clickable { onOpenBook(id) } else Modifier
                        Column(Modifier.weight(1f).then(open), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CardCover(b, Modifier.fillMaxWidth().height(140.dp).clip(coverShape(6.dp)))
                            Text(b.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            RatingStars(b.rating, onRate = null, size = 14.dp)
                        }
                    }
                    // Keep covers the same size when there are fewer than three.
                    repeat(3 - c.favourites.size) { Box(Modifier.weight(1f)) }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            c.longest?.let { Fact("Longest", "${it.title} · ${groupedNumber(it.pages ?: 0)} pages") }
            c.shortest?.let { Fact("Shortest", "${it.title} · ${it.pages} pages") }
            c.busiestMonth?.let { (m, n) -> Fact("Busiest month", "${reviewMonth(m)} · $n ${if (n == 1) "book" else "books"}") }
            c.topAuthor?.let { (name, n) -> Fact("Most read author", "$name · $n books") }
            c.first?.let { Fact("First of the year", it) }
            c.latest?.let { Fact("Latest", it) }
        }

        HorizontalDivider()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (b in c.mosaic) CardCover(b, Modifier.width(44.dp).height(66.dp).clip(coverShape(3.dp)))
        }
        if (c.books > c.mosaic.size) {
            Text("and ${c.books - c.mosaic.size} more", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        Text(
            APP_NAME,
            style = MaterialTheme.typography.labelLarge,
            color = colors.primary,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BigNumber(value: String, label: String, modifier: Modifier, count: Int? = null, format: (Int) -> String = { it.toString() }) {
    Column(modifier) {
        val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
        // Counts up when the review opens; text (the average score) stays as it is.
        if (count != null) CountUp(count, style, format = format) else Text(value, style = style, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Label(label)
        Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}


internal fun reviewMonth(month: Int): String = Month(month).name.lowercase().replaceFirstChar { it.uppercase() }
