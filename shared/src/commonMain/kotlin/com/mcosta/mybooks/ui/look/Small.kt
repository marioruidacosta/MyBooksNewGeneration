package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLookFonts
import com.mcosta.mybooks.ui.theme.LocalLookStyle

/** The ends of a small box or chip: the look's, or a pill. */
@Composable
fun pillShape(): Shape = LocalLookStyle.current?.let { RoundedCornerShape(it.chip) } ?: CircleShape

/** A date, a count or another small fact: typed on the card in Card Catalogue, in italics in Ink, which has no softer grey; else [plain]. */
@Composable
fun factStyle(plain: TextStyle): TextStyle = when (LocalLookStyle.current?.look) {
    Look.CARD_CATALOGUE -> plain.copy(fontFamily = LocalLookFonts.current?.typed ?: plain.fontFamily)
    Look.INK -> plain.copy(fontStyle = FontStyle.Italic)
    else -> plain
}

/** The line under an error and under what can't be undone, in Ink: it has no red to say so. */
val errorLine: TextDecoration?
    @Composable get() = if (LocalLookStyle.current?.look == Look.INK) TextDecoration.Underline else null

/** One of the dots that say which page shows. Ink's others are rings: it has no paler colour for them. */
@Composable
fun PageDot(chosen: Boolean, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val ring = !chosen && LocalLookStyle.current?.look == Look.INK
    Box(
        Modifier.size(size).then(
            if (ring) Modifier.border(1.5.dp, colors.primary, CircleShape)
            else Modifier.background(if (chosen) colors.primary else colors.outlineVariant, CircleShape),
        ),
    )
}
