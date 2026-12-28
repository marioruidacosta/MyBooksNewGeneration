package com.mcosta.mybooks.ui.physical

import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.physical.ShelfItem
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.look.segmentShape
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.coverLift

/** How a shelf's books are shown: the list (to reorder), Cover Flow, or a curved shelf. */
enum class ShelfView(val label: String) { LIST("List"), FLOW("Cover Flow"), CURVE("Curved shelf") }

/** A row of segments, one chosen. */
@Composable
fun <T> Segments(choices: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier) {
        choices.forEachIndexed { i, c ->
            SegmentedButton(
                selected = c == chosen,
                onClick = { onChoose(c) },
                shape = segmentShape(i, choices.size),
                icon = {},
                // One line always: a long label ("Month added") shrinks to fit its segment rather than wrap or be cut.
                label = {
                    BasicText(
                        label(c),
                        style = LocalTextStyle.current.copy(color = LocalContentColor.current, textAlign = TextAlign.Center),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                    )
                },
            )
        }
    }
}

/** One cover at a time, full width; the ones beside it turn away. Swipe, or use the arrows, cover by cover. */
@Composable
fun CoverFlow(books: List<Book>, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    val pager = rememberPagerState { books.size }
    val scope = rememberCoroutineScope()
    val at = pager.currentPage.coerceIn(0, (books.size - 1).coerceAtLeast(0))
    val book = books.getOrNull(at) ?: return
    Column(modifier.testTag("cover-flow")) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val side = maxWidth * 0.18f
            HorizontalPager(pager, contentPadding = PaddingValues(horizontal = side), modifier = Modifier.fillMaxHeight()) { page ->
                val b = books[page]
                Box(
                    Modifier
                        .fillMaxHeight()
                        .zIndex(-abs(pager.currentPage - page + pager.currentPageOffsetFraction))
                        .graphicsLayer {
                            // How far this page is from the front one: 0 in front, 1 a page to the left, -1 to the right.
                            val o = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1.5f, 1.5f)
                            rotationY = (o * 55f).coerceIn(-60f, 60f)
                            // The covers beside it slide in behind it, so their edges show (as on the website).
                            translationX = o * size.width * 0.3f
                            val s = 1f - min(abs(o), 1f) * 0.22f
                            scaleX = s
                            scaleY = s
                            alpha = 1f - min(abs(o), 1.5f) * 0.3f
                            cameraDistance = 12f * density
                        }
                        .semantics { contentDescription = if (page == at) "Open ${b.title}" else "Show ${b.title}" }
                        .clickable { if (page == at) onOpen(b.id) else scope.launch { pager.animateScrollToPage(page) } },
                    contentAlignment = Alignment.Center,
                ) {
                    BookCover(
                        b.coverUrl,
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f).shadow(coverLift(10.dp), coverShape(4.dp)).clip(coverShape(4.dp)),
                        title = b.title,
                        authors = b.authors,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { scope.launch { pager.animateScrollToPage(at - 1) } }, enabled = at > 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous cover")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (book.authors.isNotBlank()) Text(book.authors, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${at + 1} / ${books.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { scope.launch { pager.animateScrollToPage(at + 1) } }, enabled = at < books.size - 1) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next cover")
            }
        }
    }
}

/** The shelf as an arc: the book in the middle faces you, the others fold in like an accordion; dividers mark groups. */
@Composable
fun CurvedShelf(items: List<ShelfItem>, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val near = with(density) { 60.dp.toPx() }
    val step = with(density) { 46.dp.toPx() }
    // Books overlap: each takes less room than its width.
    val overlap = with(density) { 76.dp.roundToPx() }
    Column(modifier.testTag("curved-shelf")) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(250.dp)) {
            LazyRow(
                state = list,
                contentPadding = PaddingValues(horizontal = maxWidth / 2 - 30.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Start,
                modifier = Modifier.fillMaxHeight().padding(bottom = 6.dp),
            ) {
                itemsIndexed(items, key = { i, item -> if (item is ShelfItem.Shelved) "b${item.book.id}" else "d$i" }) { index, item ->
                    // Where this item's centre is from the middle of the shelf, in pixels (read while drawing only).
                    val fromMiddle: () -> Float = {
                        val info = list.layoutInfo
                        val seen = info.visibleItemsInfo.firstOrNull { it.index == index }
                        if (seen == null) 0f
                        else seen.offset + seen.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    }
                    val look = Modifier.graphicsLayer {
                        val px = fromMiddle()
                        val fold = min(1f, abs(px) / near)
                        val side = sign(px)
                        val a = min(abs(px) / (size.width.coerceAtLeast(1f) * 3f), 1.4f)
                        translationX = side * step * fold
                        rotationY = side * 70f * fold
                        val s = 1f - a * a * 0.18f
                        scaleX = s
                        scaleY = s
                        cameraDistance = 10f * density.density
                    }
                    when (item) {
                        is ShelfItem.Shelved -> Box(
                            Modifier
                                .zIndex(-abs(fromMiddle()))
                                .layout { m, c ->
                                    val p = m.measure(c)
                                    layout(p.width - overlap, p.height) { p.place(-overlap / 2, 0) }
                                }
                                .then(look)
                                .size(120.dp, 176.dp)
                                .semantics { contentDescription = listOf(item.book.title, item.book.authors).filter { it.isNotBlank() }.joinToString(", ") }
                                .clickable { onOpen(item.book.id) },
                        ) {
                            BookCover(
                                item.book.coverUrl,
                                Modifier.fillMaxWidth().fillMaxHeight().shadow(coverLift(8.dp), coverShape(3.dp)).clip(coverShape(3.dp)),
                                title = item.book.title,
                                authors = item.book.authors,
                            )
                        }
                        is ShelfItem.Divider -> Box(
                            Modifier
                                .padding(horizontal = 4.dp)
                                .then(look)
                                .width(44.dp)
                                .height(200.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .semantics { heading() },
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Text(
                                item.label,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(top = 12.dp)
                                    // Turned on its side, as on a real divider: it takes its height as its width.
                                    .layout { m, _ ->
                                        val p = m.measure(Constraints())
                                        layout(p.height, p.width) { p.place(-(p.width - p.height) / 2, (p.width - p.height) / 2) }
                                    }
                                    .rotate(90f),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 6.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}
