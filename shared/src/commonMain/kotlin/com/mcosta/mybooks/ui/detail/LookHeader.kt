package com.mcosta.mybooks.ui.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.COVER_COLORS
import com.mcosta.mybooks.ui.components.coverColorIndex
import com.mcosta.mybooks.ui.look.coverShadow
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.lamplight
import com.mcosta.mybooks.ui.look.ledge
import com.mcosta.mybooks.ui.look.tiles
import com.mcosta.mybooks.ui.sharedCover
import com.mcosta.mybooks.ui.theme.LookStyle

private val Night = Color(0xFF10151C)
private val Cobalt = Color(0xFF1B49A8)
private val Brass = Color(0xFF6F6338)
private val OnCloth = Color(0xFFF7F1E6)

private fun cloth(title: String): Color = COVER_COLORS[coverColorIndex(title)]
private fun libravioCloth(title: String): Color = lerp(Night, cloth(title), 0.74f)

/** A book page's scrolling, and whether its header's cloth is still under the top bar: it shows behind Libravio's rounded corners. */
@Stable
class HeaderCloth(val scroll: ScrollState) {
    internal var height by mutableIntStateOf(0)

    /** The colour behind the bar on the page of [title]; none once the header is scrolled away. */
    fun behind(title: String?): Color = if (title == null || scroll.value >= height) Color.Unspecified else libravioCloth(title)
}

@Composable
fun rememberHeaderCloth(): HeaderCloth = rememberScrollState().let { remember(it) { HeaderCloth(it) } }

/** How a look puts a cover in the header: the frame round it, and what is under it. */
private class Frame(val white: Dp, val line: Dp, val colour: Color, val under: Dp = 0.dp)

private val WALL = 208.dp
private val LEDGE = 13.dp

private fun frame(look: Look): Frame = when (look) {
    Look.AZULEJO -> Frame(9.dp, 2.dp, Cobalt)
    Look.PAPERBACK -> Frame(0.dp, 3.dp, Color.White)
    Look.INK -> Frame(0.dp, 3.dp, Color.Black)
    Look.READING_ROOM -> Frame(0.dp, 0.dp, Color.Unspecified, under = LEDGE)
    else -> Frame(0.dp, 0.dp, Color.Unspecified)
}

private fun DrawScope.headerBack(look: Look, title: String, bar: Color) {
    when (look) {
        Look.READING_ROOM -> {
            drawRect(lerp(Color(0xFF0C140F), cloth(title), 0.4f))
            clipRect { lamplight(Offset(size.width / 2, 144.dp.toPx()), 704.dp, 576.dp, 0.32f) }
            drawRect(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f)))
            drawRect(Brass, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
        }
        Look.AZULEJO -> {
            val wall = WALL.toPx()
            clipRect(bottom = wall) { tiles(65.dp.toPx(), cloth(title), centred = true) }
            drawRect(bar, Offset(0f, wall), Size(size.width, 2.dp.toPx()))
        }
        Look.PAPERBACK -> drawRect(lerp(Night, cloth(title), 0.82f))
        Look.INK -> {
            drawRect(Color.White)
            drawRect(Color.Black, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx()))
        }
        else -> Unit
    }
}

/** [BookHeader] in a look of its own: each binds the book's page in the colour of its cloth in its own way. */
@Composable
internal fun LookHeader(
    style: LookStyle, coverUrl: String?, title: String, authors: String, pages: PagerState, coverHeight: Dp, shareKey: String?, cloth: HeaderCloth?,
    addPhoto: (@Composable () -> Unit)?, dots: @Composable () -> Unit, panel: @Composable (Int) -> Unit,
) {
    val look = style.look
    val frame = frame(look)
    val card = look == Look.CARD_CATALOGUE
    val paperback = look == Look.PAPERBACK
    val scheme = MaterialTheme.colorScheme
    val onCloth = when (look) {
        Look.LIBRAVIO, Look.READING_ROOM -> OnCloth
        Look.PAPERBACK -> Color.White
        else -> null
    }
    val colours = if (onCloth == null) scheme else scheme.copy(
        primary = onCloth, onSurface = onCloth, onBackground = onCloth, onSurfaceVariant = onCloth.copy(alpha = 0.8f), outlineVariant = onCloth.copy(alpha = 0.35f),
    )
    val back = when (look) {
        Look.LIBRAVIO -> RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp).let { Modifier.clip(it).background(libravioCloth(title)) }
        Look.CARD_CATALOGUE -> RoundedCornerShape(style.card).let { Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).shadow(1.5.dp, it).background(scheme.surfaceContainerLow, it) }
        else -> Modifier.drawBehind { headerBack(look, title, style.bar) }
    }
    val side = if (card || paperback) 16.dp else 24.dp
    val edge = frame.white + frame.line
    MaterialTheme(colours) {
        CompositionLocalProvider(LocalContentColor provides colours.onSurface) {
            Column(
                Modifier.onSizeChanged { cloth?.height = it.height }.then(back).fillMaxWidth().padding(start = side, end = side, top = if (card) 16.dp else 14.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box {
                    HorizontalPager(pages, Modifier.fillMaxWidth().height(coverHeight + edge * 2 + frame.under)) { page ->
                        if (page == 0) {
                            Box(Modifier.fillMaxSize(), contentAlignment = if (card) Alignment.TopStart else if (paperback) Alignment.TopEnd else Alignment.TopCenter) {
                                if (look == Look.READING_ROOM) Box(
                                    Modifier.align(Alignment.BottomCenter).width(256.dp).height(LEDGE).drawBehind { ledge(Offset.Zero, size.width, LEDGE) },
                                )
                                Framed(frame) {
                                    Surface(shape = coverShape(6.dp), modifier = Modifier.sharedCover(shareKey).coverShadow(10.dp, 6.dp)) {
                                        BookCover(coverUrl, Modifier.width(coverHeight * 2 / 3).height(coverHeight), title = title, authors = authors)
                                    }
                                }
                            }
                        } else {
                            // On the wall of tiles words need a plate of their own.
                            val plate = if (look == Look.AZULEJO) Modifier.background(Color.White).border(2.dp, Cobalt).padding(horizontal = 14.dp, vertical = 10.dp) else Modifier
                            Box(Modifier.fillMaxSize().then(plate), contentAlignment = Alignment.Center) { panel(page) }
                        }
                    }
                    if (card) {
                        // The title is beside the cover, and makes room for the details when they are swiped in.
                        val shown by animateFloatAsState(if (pages.targetPage == 0) 1f else 0f)
                        NamesBesideCover(
                            title, authors,
                            Modifier.padding(start = coverHeight * 2 / 3 + 16.dp, top = 8.dp).fillMaxWidth().height(coverHeight - 8.dp).graphicsLayer { alpha = shown },
                        )
                    }
                }
                dots()
                addPhoto?.let { MaterialTheme(colours) { it() } }
                if (!card) Names(title, authors, if (paperback) TextAlign.Start else TextAlign.Center, if (paperback) FontWeight.Bold else null)
            }
        }
    }
}

@Composable
private fun Framed(frame: Frame, cover: @Composable () -> Unit) {
    if (frame.line == 0.dp) cover()
    else Box(Modifier.background(if (frame.white > 0.dp) Color.White else frame.colour).border(frame.line, frame.colour).padding(frame.white + frame.line)) { cover() }
}

@Composable
private fun ColumnScope.Names(title: String, authors: String, align: TextAlign, authorWeight: FontWeight? = null) {
    val poster = authorWeight != null
    Text(
        title, if (poster) Modifier.fillMaxWidth() else Modifier, textAlign = align,
        style = if (poster) MaterialTheme.typography.displaySmall.let { it.copy(lineHeight = it.fontSize) } else MaterialTheme.typography.headlineSmall,
    )
    if (authors.isNotBlank()) Text(authors, if (poster) Modifier.fillMaxWidth() else Modifier, style = MaterialTheme.typography.titleMedium, fontWeight = authorWeight, textAlign = align)
}

/** Title and author beside the cover, no taller than it: a long title gets smaller until both fit and no word is broken. */
@Composable
private fun NamesBesideCover(title: String, authors: String, modifier: Modifier) = BoxWithConstraints(modifier) {
    val head = MaterialTheme.typography.headlineSmall
    val by = MaterialTheme.typography.titleMedium
    val measurer = rememberTextMeasurer()
    val room = constraints
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val style = remember(title, authors, room, head, by, gap, measurer) {
        val wide = Constraints(maxWidth = room.maxWidth)
        val left = room.maxHeight - if (authors.isBlank()) 0 else gap + measurer.measure(authors, by, constraints = wide).size.height
        val sizes = (20 downTo 11).map { head.copy(fontSize = head.fontSize * (it / 20f), lineHeight = head.lineHeight * (it / 20f)) }
        sizes.firstOrNull { size ->
            val text = measurer.measure(title, size, constraints = wide)
            text.size.height <= left && (0 until text.lineCount - 1).none { line -> text.getLineEnd(line).let { title[it - 1].isLetter() && title[it].isLetter() } }
        } ?: sizes.last()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f, fill = false), style = style, overflow = TextOverflow.Ellipsis)
        if (authors.isNotBlank()) Text(authors, style = by)
    }
}
