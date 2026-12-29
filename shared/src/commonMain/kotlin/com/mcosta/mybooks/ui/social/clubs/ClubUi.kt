package com.mcosta.mybooks.ui.social.clubs

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.DropdownMenu
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.Card
import com.mcosta.mybooks.ui.look.buttonShape
import com.mcosta.mybooks.ui.look.cardShape
import com.mcosta.mybooks.ui.look.castShape
import com.mcosta.mybooks.ui.look.coverLift
import com.mcosta.mybooks.ui.look.coverShape
import com.mcosta.mybooks.ui.look.fieldShape
import com.mcosta.mybooks.ui.theme.LocalLookFonts
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.headFamily
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.TextUnit
import com.mcosta.mybooks.data.Look

/** The serif titles of the clubs, in the website's sizes (theme.css, "Book clubs"). */
internal object ClubType {
    @Composable
    private fun serif(size: Double, line: Double): TextStyle {
        val spacing = LocalLookFonts.current?.spacing ?: TextUnit.Unspecified
        return TextStyle(fontFamily = headFamily, fontWeight = FontWeight(650), fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing)
    }

    val clubName: TextStyle @Composable get() = serif(29.0, 33.0).let { plain ->
        LocalLookFonts.current?.let { plain.copy(fontFamily = it.poster, letterSpacing = it.posterSpacing) } ?: plain.copy(letterSpacing = (-0.015).em)
    }
    val sheet: TextStyle @Composable get() = serif(23.0, 29.0)
    val book: TextStyle @Composable get() = serif(22.0, 26.0)
    val question: TextStyle @Composable get() = serif(21.0, 26.0)
    val section: TextStyle @Composable get() = serif(19.0, 25.0)
    val row: TextStyle @Composable get() = serif(17.0, 21.0)
    val part: TextStyle @Composable get() = serif(16.0, 21.0)

    /** The words between the titles, set a little closer than Material's. */
    @Composable
    private fun words(size: Double, line: Double) = LocalLookFonts.current.let { TextStyle(fontFamily = it?.body, fontWeight = it?.textWeight, fontSize = size.sp * (it?.scale ?: 1f), lineHeight = line.sp * (it?.scale ?: 1f)) }

    val body: TextStyle @Composable get() = words(15.5, 21.0)
    val strong: TextStyle @Composable get() = body.copy(fontWeight = FontWeight.SemiBold)
    val small: TextStyle @Composable get() = words(14.0, 19.0)
    val tiny: TextStyle @Composable get() = words(13.0, 17.0)
    val label: TextStyle @Composable get() = small.copy(fontWeight = FontWeight.SemiBold)

    /** On a button or a chip: Ink's typeface is wider, so its words are a little smaller, to stay on one line. */
    val button: TextStyle @Composable get() = if (LocalLookStyle.current?.look == Look.INK) tiny.copy(fontWeight = FontWeight.SemiBold) else label
    val chip: TextStyle @Composable get() = if (LocalLookStyle.current?.look == Look.INK) tiny else small
}

internal val clubCardShape: Shape @Composable get() = cardShape(14.dp)
internal val clubFieldShape: Shape @Composable get() = fieldShape(10.dp)

/** What a button does, when its label alone doesn't say to whom or to which book. */
internal fun Modifier.named(name: String): Modifier = semantics { contentDescription = name }

@Composable
internal fun Soft(text: String, modifier: Modifier = Modifier, style: TextStyle = ClubType.small, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
internal fun ClubHeading(text: String, modifier: Modifier = Modifier, style: TextStyle = ClubType.section) =
    Text(text, modifier.semantics { heading() }, style = style)

@Composable
internal fun ClubCard(modifier: Modifier = Modifier, border: Color = MaterialTheme.colorScheme.outlineVariant, content: @Composable () -> Unit) =
    LocalLookStyle.current.let { look ->
        if (look == null) Surface(modifier.fillMaxWidth(), clubCardShape, MaterialTheme.colorScheme.surfaceContainerLow, border = BorderStroke(1.dp, border), content = content)
        else Card(modifier.fillMaxWidth()) { content() }
    }

/** The place in a card for something to do about its book. */
@Composable
internal fun ClubNote(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Box(modifier.fillMaxWidth().clip(clubFieldShape).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp)) { content() }

/** Buttons side by side, all as wide and as high as each other. */
@Composable
internal fun ButtonPair(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)

/** A button's place in a [ButtonPair]. */
@Composable
internal fun RowScope.half(): Modifier = Modifier.weight(1f).fillMaxHeight()

/**
 * A club's button: filled when it is [primary] (in the error colour when it is [danger]), else a line around it. One
 * that is [small] is only as wide as its words, on a line of its own or beside a title. On a coloured band a line alone
 * is hard to see: [container] fills it.
 */
@Composable
internal fun ClubButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = false, danger: Boolean = false, small: Boolean = false,
    icon: ImageVector? = null, container: Color = Color.Transparent,
) {
    val label = @Composable {
        if (icon != null) Icon(icon, contentDescription = null, Modifier.padding(end = 6.dp).size(19.dp))
        Text(text, style = ClubType.button, textAlign = TextAlign.Center)
    }
    val padding = PaddingValues(if (small) 14.dp else 6.dp, 4.dp)
    val size = modifier.heightIn(min = if (small) 40.dp else 46.dp)
    if (primary) {
        val colors = with(MaterialTheme.colorScheme) { if (danger) ButtonDefaults.buttonColors(error, onError) else null }
        Button(onClick, size, enabled, buttonShape(10.dp), colors, contentPadding = padding) { label() }
    } else {
        val ink = ButtonDefaults.outlinedButtonColors(container, contentColor = MaterialTheme.colorScheme.onSurface)
        val line = MaterialTheme.colorScheme.outline
        val border = if (LocalLookStyle.current == null) BorderStroke(1.dp, if (enabled) line else line.copy(alpha = 0.4f)) else null
        OutlinedButton(onClick, size, enabled, buttonShape(10.dp), ink, border, padding) { label() }
    }
}

/** A button that is only its words, in line with the text above it. */
@Composable
internal fun ClubLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = Text(
    text, modifier.clickable(enabled, role = Role.Button, onClick = onClick).padding(vertical = 7.dp),
    color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.5f), style = ClubType.label,
)

/** One of a few choices, filled when it is the one [chosen]. */
@Composable
internal fun ClubChip(text: String, chosen: Boolean, onClick: () -> Unit) {
    val colors = with(MaterialTheme.colorScheme) { FilterChipDefaults.filterChipColors(selectedContainerColor = primary, selectedLabelColor = onPrimary) }
    FilterChip(chosen, onClick, { Text(text, style = ClubType.chip) }, Modifier.heightIn(min = 36.dp), shape = LocalLookStyle.current?.let { RoundedCornerShape(it.chip) } ?: CircleShape, colors = colors)
}

internal class MenuItem(val label: String, val danger: Boolean = false, val onClick: () -> Unit)

/** A ⋮ button, called [label], with a small panel of choices. */
@Composable
internal fun MoreMenu(label: String, items: List<MenuItem>, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, enabled = enabled) { Icon(Icons.Filled.MoreVert, label) }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = MaterialTheme.colorScheme.background) {
            for (item in items) {
                DropdownMenuItem(
                    text = { Text(item.label, color = if (item.danger) MaterialTheme.colorScheme.error else Color.Unspecified, textDecoration = if (item.danger) errorLine else null) },
                    onClick = { open = false; item.onClick() },
                )
            }
        }
    }
}

/**
 * The website's --book-shadow: drawn, since the system's own shadow lies apart from a book low on a long page. The far one is only for
 * covers with room around them, not for those in lists.
 */
private val nearShadow = Shadow(1.dp, Color.Black.copy(alpha = 0.2f), offset = DpOffset(0.dp, 1.dp))
private val farShadow = Shadow(18.dp, Color.Black.copy(alpha = 0.55f), spread = (-8).dp, offset = DpOffset(3.dp, 8.dp))

/** A cover [width] wide, standing a little off the page. It says nothing itself: its title is beside it. */
@Composable
internal fun ClubCover(book: CoverBook, width: Dp, modifier: Modifier = Modifier) {
    // A cover doesn't grow with the text size, so its words don't either; a small one's are smaller, as on the website.
    val words = Density(LocalDensity.current.density, if (width < 70.dp) 0.88f else 1.08f)
    val cast = castShape()
    val flat = coverLift(1.dp) == 0.dp
    CompositionLocalProvider(LocalDensity provides words) {
        BookCover(
            book.coverUrl,
            modifier.clearAndSetSemantics {}.then(if (flat) Modifier else Modifier.dropShadow(cast, nearShadow)).then(if (flat || width < 50.dp) Modifier else Modifier.dropShadow(cast, farShadow)).size(width, width * 1.5f).clip(coverShape()),
            title = book.title, authors = book.authors,
        )
    }
}

@Composable
internal fun ClubCover(book: FeedBook, width: Dp, modifier: Modifier = Modifier) =
    ClubCover(CoverBook(book.title, book.authors, book.coverUrl), width, modifier)

/** A dashed line around something not there yet. */
internal fun Modifier.dashed(color: Color, corner: Dp): Modifier = drawBehind {
    val width = 1.5.dp.toPx()
    val dash = 4.dp.toPx()
    drawRoundRect(
        color, Offset(width / 2, width / 2), Size(size.width - width, size.height - width), CornerRadius(corner.toPx()),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
    )
}

/** A row that adds something to the list above it: a dashed + and what it adds. */
@Composable
internal fun AddRow(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled, role = Role.Button, onClick = onClick).alpha(if (enabled) 1f else 0.5f),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).dashed(accent, 19.dp), Alignment.Center) { Icon(ClubIcons.plus, contentDescription = null, tint = accent) }
        Text(text, color = accent, style = ClubType.strong)
    }
}
