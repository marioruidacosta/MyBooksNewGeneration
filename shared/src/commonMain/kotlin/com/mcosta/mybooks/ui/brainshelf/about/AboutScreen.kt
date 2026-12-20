package com.mcosta.mybooks.ui.brainshelf.about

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

/** How to play and the data credits, as on the website's About tab. */
@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Section("How to play", "Secret Rule", "A hidden rule decides which words or numbers fit. Test items to see if they fit, then say which of the check items fit.")
        Section(null, "Glyph", "Invented symbols stand for words. Study the examples, work out the dictionary, then translate the target by tapping words.")
        Section(null, "Bridge", "Connect the start word to the target word with a chain of related words, at most 4 links. Rejected links cost nothing.")
        Section(null, "First Line", "Name the book from its opening line. Clues unlock as you miss: the initials, the decade, the country. You have 6 guesses.")
        Section(null, "Shelf Order", "Put five books in the order they were first published. You have 4 tries, and each try shows which books sit in the right place.")
        Text("New puzzles appear every day at 00:00 UTC. The server checks every answer and scores it.")
        Text("Credits", style = MaterialTheme.typography.titleLarge)
        Text("ConceptNet 5.7, by Speer, Chin and Havasi, licensed CC BY-SA 4.0 (conceptnet.io).")
        Text("wordfreq, by Robyn Speer, data licensed CC BY-SA 4.0.")
        Text("Book titles, authors and publication years: Wikidata (CC0).")
        Text("Opening lines of public-domain books, checked against Project Gutenberg texts.")
    }
}

@Composable
private fun Section(heading: String?, title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        heading?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body)
    }
}
