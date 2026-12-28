package com.mcosta.mybooks.ui.physical

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.physical.Network
import com.mcosta.mybooks.physical.Placed
import com.mcosta.mybooks.physical.SunburstBy
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.theme.LocalLook
import com.mcosta.mybooks.ui.theme.isDark
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.look.fieldShape
import com.mcosta.mybooks.ui.look.flushEnd
import androidx.compose.ui.text.font.FontFamily
import com.mcosta.mybooks.ui.theme.headFamily
import com.mcosta.mybooks.ui.theme.LocalLookFonts

/** How the physical library is shown. */
enum class LibraryView(val label: String) { CASES("Bookcases"), NETWORK("Network"), SUNBURST("Sunburst") }

/** Where the network is looked at from, in pixels: a point of it is shown at x × [k] + [x]. */
data class Camera(val k: Float, val x: Float, val y: Float)

/** A network, and what it was drawn [of]: the same books again (a sync, a rating) keep the drawing as it is. */
class DrawnNetwork(val of: Any, val net: Network)

/** Where the reader is in the two drawings. The view model keeps it, to be back there after opening a book. */
class MapSpot {
    var view by mutableStateOf(LibraryView.CASES)
    val network = NetworkSpot()
    val sunburst = SunburstSpot()
}

class NetworkSpot {
    var drawn by mutableStateOf<DrawnNetwork?>(null)

    /** Null while the whole drawing is kept in view by itself. */
    var camera by mutableStateOf<Camera?>(null)
    var selected by mutableStateOf<String?>(null)
    var alone by mutableStateOf(false)

    /** The covers loaded so far, small, by their address. */
    val covers = mutableStateMapOf<String, Painter>()
}

class SunburstSpot {
    var by by mutableStateOf(SunburstBy.PLACE)
        private set
    var at by mutableStateOf<String?>(null)
        private set
    var selected by mutableStateOf<String?>(null)
        private set

    fun open(at: String?, selected: String? = null) {
        this.at = at
        this.selected = selected
    }

    fun divide(by: SunburstBy) {
        this.by = by
        open(null)
    }
}

/** The titles on the spines, as in the bookcase drawing. */
internal val SpineText = Color(0xFFF7F1E6)

internal class MapColours(
    val paper: Color, val ring: Color, val ink: Color, val soft: Color, val first: Color, val onFirst: Color, val author: Color, val tag: Color,
    /** The headings' typeface and the text's, for the names drawn on it (null: the phone's). */
    val heads: FontFamily, val words: FontFamily?,
    /** Ink's black line, where its two colours can't tell things apart; null in the other looks. */
    val edge: Color?,
)

/** The look's colours; the author's and the tag's tell apart also for colour-blind eyes, on every look's paper. */
@Composable
internal fun mapColours(): MapColours {
    val c = MaterialTheme.colorScheme
    val dark = LocalLook.current.isDark(isSystemInDarkTheme())
    val style = LocalLookStyle.current
    val heads = headFamily
    val words = LocalLookFonts.current?.body
    return remember(c, dark, style, heads, words) {
        MapColours(
            c.background, c.surfaceContainerHighest, c.onBackground, c.onSurfaceVariant, c.primaryContainer, c.onPrimaryContainer,
            author = style?.mapAuthor ?: if (dark) Color(0xFFC98A2B) else Color(0xFFB3462E),
            tag = style?.mapTag ?: if (dark) Color(0xFF5B92D6) else Color(0xFF2F6DA8),
            heads, words,
            edge = style?.mapEdge?.takeIf { it.isSpecified },
        )
    }
}

/** About square on a phone, as on the website, and never the whole height: the list below stays in sight. */
@Composable
private fun mapHeight(): Dp {
    val window = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { minOf(window.height.toDp() * 0.58f, window.width.toDp() - 24.dp) }.coerceIn(272.dp, 608.dp)
}

/** The frame of a drawing; [says] is what a screen reader hears, before the list that tells the rest. */
@Composable
internal fun Modifier.mapFrame(says: String): Modifier {
    val shape = fieldShape(10.dp)
    return fillMaxWidth().height(mapHeight()).clip(shape)
        .background(MaterialTheme.colorScheme.background)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
        .semantics {
            contentDescription = says
            role = Role.Image
        }
}

/** A line of the list: a book to open ([placed]), or a circle or slice to go into. */
internal class MapRow(val key: String, val title: String, val sub: String, val placed: Placed? = null, val onPick: () -> Unit)

internal fun bookRow(p: Placed, onOpenBook: (Long) -> Unit) = MapRow(
    key = "book:${p.book.id}",
    title = p.book.title,
    sub = listOf(p.book.authors, p.place.label).filter { it.isNotBlank() }.joinToString(" · "),
    placed = p,
    onPick = { onOpenBook(p.book.id) },
)

/** Where "Back" goes. */
internal class MapBack(val label: String, val run: () -> Unit)

/** What is selected, in words: everything the drawing does can be done from here too. */
internal fun LazyListScope.mapList(title: String, sub: String, back: MapBack?, rows: List<MapRow>) {
    item(key = "map-title", contentType = "map-title") {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; heading() }) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            back?.let { TextButton(onClick = it.run, modifier = Modifier.flushEnd().semantics { contentDescription = it.label }) { Text("Back") } }
        }
    }
    items(rows, key = { "map-row:${it.key}" }, contentType = { if (it.placed != null) "map-book" else "map-row" }) { MapListRow(it) }
}

@Composable
private fun MapListRow(row: MapRow) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = row.onPick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            row.placed?.book?.let { BookCover(it.coverUrl, Modifier.size(32.dp, 48.dp), title = it.title, authors = it.authors) }
            Column(Modifier.weight(1f)) {
                Text(row.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(row.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}
