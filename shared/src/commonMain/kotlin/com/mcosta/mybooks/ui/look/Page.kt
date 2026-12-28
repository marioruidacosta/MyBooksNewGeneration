package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.LookStyle
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ScaffoldDefaults
import com.mcosta.mybooks.ui.theme.LocalLookFonts
import androidx.compose.foundation.border
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

/** Card Catalogue's line under a card's heading, and its stamp. */
internal val RedLine = Color(0xFFC2404A)
internal val StampRed = Color(0xFFB3202C)

private val Lamp = Color(0xFFFFCD78)

/** Lamplight, an oval [width] by [height] around [at]. */
internal fun DrawScope.lamplight(at: Offset, width: Dp, height: Dp, strength: Float) {
    val r = width.toPx() / 2
    scale(1f, height / width, at) {
        drawCircle(Brush.radialGradient(0f to Lamp.copy(alpha = strength), 0.72f to Lamp.copy(alpha = 0f), center = at, radius = r), r, at)
    }
}

/** A walnut shelf's edge, [thick], with its shadow under it. */
internal fun DrawScope.ledge(at: Offset, width: Float, thick: Dp = 14.dp) {
    val h = thick.toPx()
    drawRect(Brush.verticalGradient(0f to Color(0xFF8A5A35), 0.3f to Color(0xFF5A3520), 1f to Color(0xFF2F1A0F), startY = at.y, endY = at.y + h), at, Size(width, h))
    val under = at + Offset(0f, h)
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), under.y, under.y + h), under, Size(width, h))
}

/** Material's Scaffold on the look's page: Reading Room's is lit by a lamp. */
@Composable
fun Scaffold(
    modifier: Modifier = Modifier, topBar: @Composable () -> Unit = {}, bottomBar: @Composable () -> Unit = {}, snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {}, contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets, content: @Composable (PaddingValues) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val lit = LocalLookStyle.current?.look == Look.READING_ROOM
    androidx.compose.material3.Scaffold(
        if (lit) modifier.drawBehind { drawRect(scheme.background); lamplight(Offset(size.width / 2, 150.dp.toPx()), 704.dp, 480.dp, 0.15f) } else modifier,
        topBar, bottomBar, snackbarHost, floatingActionButton, containerColor = if (lit) Color.Transparent else scheme.background, contentColor = scheme.onBackground,
        contentWindowInsets = contentWindowInsets, content = content,
    )
}

/** This look with its page's colour for a bar, as Paperback opens a page. */
internal fun LookStyle.asBlock(): LookStyle =
    copy(bar = page, onBar = Color.White, word = Color.White, barError = Color.White, barLine = 0.dp, progress = Color.White, track = Color.Black.copy(alpha = 0.3f), starOn = Color.White)

/**
 * The top of a page. Paperback opens it with a block of the page's colour, edge to edge ([bleed] past this column's own sides,
 * and up to [above] it); the other looks just show [content].
 */
@Composable
fun PageBlock(modifier: Modifier = Modifier, bleed: Dp = 0.dp, above: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style?.look != Look.PAPERBACK) {
        Column(modifier, content = content)
        return
    }
    val block = style.asBlock()
    val drawn = Modifier.drawBehind {
        val side = bleed.toPx()
        drawRect(block.bar, Offset(-side, -above.toPx()), Size(size.width + 2 * side, size.height + above.toPx()))
    }
    InBar(block) {
        CompositionLocalProvider(LocalLookStyle provides block, LocalContentColor provides Color.White) { Column(drawn.then(modifier).fillMaxWidth(), content = content) }
    }
}

/** The space over the name that opens a page, under a bar the look sets apart from it; none where they are one colour. */
val underBar: Dp @Composable get() = when (LocalLookStyle.current?.look) {
    null, Look.PAPERBACK -> 0.dp
    else -> 14.dp
}

/** Whether a section is an index card here, with its name on the card's tab (Card Catalogue). */
val sectionsAreCards: Boolean @Composable get() = LocalLookStyle.current?.look == Look.CARD_CATALOGUE

/** The space between a section's name and what it names: none where the name is the card's tab. */
@Composable
fun underName(plain: Dp): Dp = if (sectionsAreCards) 0.dp else plain

private val TabShape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)

/** The corners of the card under a section's name: square where the tab joins it. Null in looks without tabs. */
val underTabShape: Shape? @Composable get() = LocalLookStyle.current?.takeIf { it.look == Look.CARD_CATALOGUE }?.let { RoundedCornerShape(0.dp, it.card, it.card, it.card) }

/** The name of a section in [style]; in Card Catalogue on the tab of the card under it. */
@Composable
fun SectionName(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val tab = if (!sectionsAreCards) Modifier else Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, TabShape).padding(start = 15.dp, end = 15.dp, top = 7.dp, bottom = 5.dp)
    Text(text, modifier.then(tab).semantics { heading() }, style = style)
}

/** The paper of an index card behind what a section holds, in Card Catalogue; nothing elsewhere. */
@Composable
fun Modifier.sectionCard(): Modifier {
    val shape = underTabShape ?: return this
    return shadow(1.5.dp, shape).background(MaterialTheme.colorScheme.surfaceContainerLow, shape)
}

/** The day as a library card is stamped with it, in Card Catalogue; nothing elsewhere. Only a drawing: the page says it in words too. */
@Composable
fun DayStamp(what: String, day: String) {
    if (!sectionsAreCards) return
    Text(
        "$what\n$day".uppercase(),
        Modifier.clearAndSetSemantics {}.padding(end = 4.dp).rotate(-7f).border(2.dp, StampRed, RoundedCornerShape(4.dp)).padding(start = 9.dp, end = 9.dp, top = 6.dp, bottom = 4.dp),
        color = StampRed, textAlign = TextAlign.Center,
        style = TextStyle(fontFamily = LocalLookFonts.current?.typed, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 17.sp),
    )
}
