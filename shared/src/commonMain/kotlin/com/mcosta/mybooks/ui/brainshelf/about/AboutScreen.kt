package com.mcosta.mybooks.ui.brainshelf.about

import com.mcosta.mybooks.ui.brainshelf.arcade.panel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.ui.brainshelf.arcade.DarkInk
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import com.mcosta.mybooks.ui.brainshelf.common.icon
import com.mcosta.mybooks.ui.brainshelf.common.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** How to play and the data credits, as on the website's About tab: one panel per game, edged in its colour. */
@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val p = LocalBrainshelfPalette.current
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("How to play", color = p.ink, style = MaterialTheme.typography.titleLarge)
        for ((kind, body) in HOW_TO_PLAY) GamePanel(kind, body)
        Text("New puzzles appear every day at 00:00 UTC. The server checks every answer and scores it.", color = p.ink)
        Text("Credits", color = p.ink, style = MaterialTheme.typography.titleLarge)
        for (line in CREDITS) Text(line, color = p.inkSoft)
    }
}

private val HOW_TO_PLAY = listOf(
    Kind.SECRET_RULE to "A hidden rule decides which words or numbers fit. Test items to see if they fit, then say which of the check items fit.",
    Kind.GLYPH to "Invented symbols stand for words. Study the examples, work out the dictionary, then translate the target by tapping words.",
    Kind.BRIDGE to "Connect the start word to the target word with a chain of related words, at most 4 links. Rejected links cost nothing.",
    Kind.FIRST_LINE to "Name the book from its opening line. Clues unlock as you miss: the initials, the decade, the country. You have 6 guesses.",
    Kind.SHELF_ORDER to "Put five books in the order they were first published. You have 4 tries, and each try shows which books sit in the right place.",
    Kind.BOOKS_QUIZ to "Five questions about books: authors, characters, settings, awards and more. Each question gives you 20 seconds, " +
        "timed by the server, so a reload does not reset it. 50:50 removes two wrong answers and halves that question's points.",
)

private val CREDITS = listOf(
    "ConceptNet 5.7, by Speer, Chin and Havasi, licensed CC BY-SA 4.0 (conceptnet.io).",
    "wordfreq, by Robyn Speer, data licensed CC BY-SA 4.0.",
    "Book titles, authors, publication years and quiz facts: Wikidata (CC0).",
    "Opening lines of public-domain books, checked against Project Gutenberg texts.",
)

@Composable
private fun GamePanel(kind: Kind, body: String) {
    val p = LocalBrainshelfPalette.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).panel(p, RoundedCornerShape(16.dp))) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(kind.game))
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(kind.game), contentAlignment = Alignment.Center) {
                    Icon(kind.icon, contentDescription = null, tint = DarkInk, modifier = Modifier.size(20.dp))
                }
                Text(
                    kind.title,
                    Modifier.padding(start = 10.dp).semantics { heading() },
                    color = p.ink,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(body, color = p.ink)
        }
    }
}
