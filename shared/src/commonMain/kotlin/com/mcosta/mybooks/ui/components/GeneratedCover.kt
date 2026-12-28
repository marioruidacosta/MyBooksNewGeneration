package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.headFamily
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** Muted cloth-binding tones; light text reads on all of them. */
internal val COVER_COLORS = listOf(
    Color(0xFF33506B), Color(0xFF6B3A3A), Color(0xFF2F5D50), Color(0xFF5B4A6E), Color(0xFF7A5C2E),
    Color(0xFF3E4A5C), Color(0xFF6E4B5A), Color(0xFF4A5D3A), Color(0xFF7B4A2F), Color(0xFF2E4E5E),
)

/**
 * The colour of a title's generated cover: the same on every device and in every version (a fixed hash of the
 * title ignoring case and accents, as String.hashCode isn't promised to match across platforms).
 */
/** The generated cover's colour for [title] as ARGB, for covers drawn outside Compose (the home-screen widget). */
fun coverColorArgb(title: String): Int = COVER_COLORS[coverColorIndex(title)].toArgb()

fun coverColorIndex(title: String): Int {
    var hash = 0
    for (c in searchKey(title)) hash = (hash * 31 + c.code) and 0x7fffffff
    return hash % COVER_COLORS.size
}

/** How a look binds a cover drawn for a book without one. The measures are parts of the cover's width. */
private class Binding(
    val start: Float, val end: Float, val top: Float, val bottom: Float, val ink: Color, val authorInk: Color,
    val size: Float = 0.13f, val line: Float = 0.155f, val weight: FontWeight = FontWeight.SemiBold,
    /** The width of an ordinary letter in the widest words (measured in the typeface: "Guerra", "Wood", "CONVENTO"), as a part of the title's size, and the room its label leaves free inside. */
    val letter: Float, val label: Float = 0f,
)

private fun plain(letter: Float) = Color(0xFFF7F1E6).let { Binding(0.14f, 0.08f, 0.1f, 0.08f, it, it.copy(alpha = 0.85f), letter = letter) }
private val PLAIN = plain(0.7f)
private val CLASSIC = plain(0.74f)

private fun binding(look: Look?): Binding = when (look) {
    Look.READING_ROOM -> Color(0xFFF3DBA6).let { Binding(0.18f, 0.13f, 0.14f, 0.12f, it, it, letter = 0.62f) }
    Look.AZULEJO -> Binding(0.16f, 0.13f, 0.15f, 0.13f, PLAIN.ink, PLAIN.authorInk, letter = 0.65f)
    Look.CARD_CATALOGUE -> Binding(0.18f, 0.07f, 0.12f, 0.08f, Color(0xFF24304A), PLAIN.authorInk, size = 0.105f, line = 0.125f, letter = 0.61f, label = 0.04f)
    Look.PAPERBACK -> Binding(0.08f, 0.08f, 0.07f, 0.07f, PLAIN.ink, Color(0xFF141418), size = 0.14f, line = 0.14f, weight = FontWeight.ExtraBold, letter = 0.67f)
    Look.INK -> Binding(0.1f, 0.08f, 0.1f, 0.08f, Color.White, Color.White, weight = FontWeight.ExtraBold, letter = 0.68f)
    Look.LIBRAVIO -> PLAIN
    // The phone's own serif, which is wide.
    else -> CLASSIC
}

/** What is bound over the [cloth]: a darker spine, and what the look adds or leaves out. */
private fun DrawScope.boundIn(look: Look?, cloth: Color) {
    drawRect(if (look == Look.INK) Color.Black else cloth)
    val w = size.width
    val h = size.height
    when (look) {
        // Printed flat, two covers that touch would be one: a hair of paper round Ink's, of ink round Paperback's.
        Look.INK -> drawRect(Color.White, style = Stroke(1.5.dp.toPx()))
        Look.PAPERBACK -> {
            drawRect(Color(0xFFF4F1E8), Offset(0f, h * 0.58f), Size(w, h * 0.42f))
            drawRect(Color(0xFF141418).copy(alpha = 0.35f), style = Stroke(1.dp.toPx()))
        }
        Look.CARD_CATALOGUE -> drawRect(Color(0xFF3B2C20), size = Size(w * 0.11f, h))
        Look.AZULEJO -> {
            drawRect(Color.White, Offset(w * 0.035f, w * 0.035f), Size(w * 0.93f, h - w * 0.07f), style = Stroke(w * 0.07f))
            drawRect(Color(0xFF1B49A8), style = Stroke(2.dp.toPx()))
        }
        else -> {
            drawRect(Color.Black.copy(alpha = 0.22f), size = Size(w * 0.07f, h))
            if (look == Look.READING_ROOM) {
                val gilt = Color(0xFFE7BE6E).copy(alpha = 0.75f)
                drawRect(gilt, Offset(w * 0.11f, h * 0.04f), Size(w * 0.84f, h * 0.92f), style = Stroke(1.dp.toPx()))
            }
        }
    }
}

/** A cover drawn for a book without one: its colour, a darker spine, the title in serif and the author below, bound as the look does. */
@Composable
fun GeneratedCover(title: String, authors: String, modifier: Modifier = Modifier) {
    val color = COVER_COLORS[coverColorIndex(title)]
    val look = LocalLookStyle.current?.look
    val binding = binding(look)
    BoxWithConstraints(modifier.drawBehind { boundIn(look, color) }) {
        val w = maxWidth
        // The longest word fits on a line, however large the phone's text is.
        val type = with(LocalDensity.current) {
            val room = 1f - binding.start - binding.end - 2 * binding.label
            min(w.value * binding.size * fontScale, w.value * room / (longestWord(title) * binding.letter)).dp.toSp()
        }
        Column(Modifier.fillMaxSize().padding(start = w * binding.start, end = w * binding.end, top = w * binding.top, bottom = w * binding.bottom)) {
            Text(
                title,
                // Card Catalogue's is a label pasted on the cloth.
                if (look == Look.CARD_CATALOGUE) Modifier.fillMaxWidth().background(Color(0xFFFDF5DE)).padding(w * binding.label) else Modifier,
                color = binding.ink,
                fontFamily = headFamily,
                fontWeight = binding.weight,
                fontSize = type,
                // Material sets text half a point apart: in proportion here, or a small cover's words fall apart.
                letterSpacing = if (binding === CLASSIC) 0.03.em else TextUnit.Unspecified,
                lineHeight = type * (binding.line / binding.size),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            val author = authors.substringBefore(',').trim()
            if (author.isNotEmpty()) {
                Text(
                    author,
                    color = binding.authorInk,
                    fontWeight = if (look == Look.PAPERBACK) FontWeight.SemiBold else null,
                    fontSize = (w.value * 0.085f).sp,
                    lineHeight = (w.value * 0.1f).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
