package com.mcosta.mybooks.ui.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.domain.CardBook
import com.mcosta.mybooks.domain.PICTURE_MOSAIC
import com.mcosta.mybooks.domain.PICTURE_ROW
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.domain.ReviewFact
import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.ui.components.BookCover
import kotlin.math.roundToInt

/** The shared picture's size in dp; drawn at 3 pixels per dp it is 1080 × 1350, a 4:5 picture a chat shows whole. */
internal const val PICTURE_WIDTH_DP = 360
internal const val PICTURE_HEIGHT_DP = 450
internal const val PICTURE_DENSITY = 3f

// Always the paper look, whatever the app's theme: the picture is seen outside the app.
private val PAPER = Color(0xFFF6F3EC)
private val INK = Color(0xFF222222)
private val INK_SOFT = Color(0xFF5A5652)
private val ACCENT = Color(0xFFB3462E)
private val GOLD = Color(0xFF9A7400)
private val TRACK = Color(0xFFE8E3D8)
private val STAR_OFF = Color(0xFFCFC8BA)

private fun style(size: TextUnit, color: Color = INK, weight: FontWeight = FontWeight.Normal, serif: Boolean = false) =
    TextStyle(fontSize = size, lineHeight = size * 1.2f, color = color, fontWeight = weight, fontFamily = if (serif) FontFamily.Serif else null)

/** What a fact says, as the card puts it: its label and its value. */
internal fun factText(c: ReviewCardData, fact: ReviewFact): Pair<String, String>? = when (fact) {
    ReviewFact.LONGEST -> c.longest?.let { "Longest" to "${it.title} · ${groupedNumber(it.pages ?: 0)} pages" }
    ReviewFact.SHORTEST -> c.shortest?.let { "Shortest" to "${it.title} · ${it.pages} pages" }
    ReviewFact.BUSIEST_MONTH -> c.busiestMonth?.let { (m, n) -> "Busiest month" to "${reviewMonth(m)} · $n ${if (n == 1) "book" else "books"}" }
    ReviewFact.TOP_AUTHOR -> c.topAuthor?.let { (name, n) -> "Most read author" to "$name · $n books" }
    ReviewFact.FIRST -> c.first?.let { "First of the year" to it }
}

/**
 * The year in review as a picture to share: 4:5, so a chat (WhatsApp) shows it whole. The big numbers, the challenge,
 * the favourites, two facts and the last covers; the full card stays in the app and in the community.
 */
@Composable
fun ReviewPicture(c: ReviewCardData) {
    Column(
        Modifier.size(PICTURE_WIDTH_DP.dp, PICTURE_HEIGHT_DP.dp).background(PAPER).padding(start = 24.dp, end = 24.dp, top = 21.dp, bottom = 19.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text("My ${c.year} in books", style = style(26.sp, serif = true))
        if (c.books == 0) {
            Text("No books finished in ${c.year}.", style = style(11.sp, INK_SOFT))
            return@Column
        }
        Row {
            Number(c.books.toString(), if (c.books == 1) "book" else "books", Modifier.weight(1f))
            Number(groupedNumber(c.pages), "pages", Modifier.weight(1f))
            c.average?.let { Number("${(it * 10).roundToInt() / 10.0}", "average", Modifier.weight(1f), star = true) }
                ?: Spacer(Modifier.weight(1f))
        }
        c.goal?.let { goal ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    if (c.books >= goal) "Reading challenge done: ${c.books} of $goal 🎉" else "Reading challenge: ${c.books} of $goal (${c.books * 100 / goal}%)",
                    style = style(10.5.sp, weight = FontWeight.Medium),
                )
                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(TRACK)) {
                    Box(Modifier.fillMaxWidth((c.books.toFloat() / goal).coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(3.dp)).background(ACCENT))
                }
            }
        }
        if (c.favourites.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Favourites", style = style(9.5.sp, ACCENT, FontWeight.SemiBold))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    for (b in c.favourites) Favourite(b)
                    repeat(3 - c.favourites.size) { Spacer(Modifier.width(FAVOURITE_WIDTH)) }
                }
            }
        }
        val facts = c.pictureFacts().mapNotNull { factText(c, it) }
        if (facts.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((label, value) in facts) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = style(9.5.sp, ACCENT, FontWeight.SemiBold))
                        Text(value, style = style(10.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (facts.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.weight(1f))
        val shown = c.mosaic.takeLast(PICTURE_MOSAIC)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // Two rows of [PICTURE_ROW], the newest last.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (row in shown.chunked(PICTURE_ROW)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (b in row) Cover(b, Modifier.width(28.dp).height(42.dp).clip(RoundedCornerShape(2.dp)))
                    }
                }
            }
            if (c.books > shown.size) Text("+${c.books - shown.size}", style = style(9.sp, INK_SOFT, FontWeight.Medium), modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.weight(1f))
            Text(APP_NAME, style = style(12.sp, ACCENT, FontWeight.SemiBold, serif = true))
        }
    }
}

@Composable
private fun Number(value: String, label: String, modifier: Modifier, star: Boolean = false) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = style(25.sp, weight = FontWeight.SemiBold), maxLines = 1)
            if (star) Text(" ★", style = style(17.sp, GOLD))
        }
        Text(label, style = style(9.5.sp, INK_SOFT, FontWeight.Medium))
    }
}

private val FAVOURITE_WIDTH = 75.dp

@Composable
private fun Favourite(b: CardBook) {
    Column(Modifier.width(FAVOURITE_WIDTH), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Cover(b, Modifier.width(FAVOURITE_WIDTH).height(102.dp).clip(RoundedCornerShape(3.dp)))
        Text(b.title, style = style(9.5.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row { for (n in 1..5) Text("★", style = style(9.sp, if (n <= (b.rating ?: 0)) GOLD else STAR_OFF)) }
    }
}

@Composable
private fun Cover(b: CardBook, modifier: Modifier) = BookCover(b.cover, modifier, title = b.title, authors = "")
