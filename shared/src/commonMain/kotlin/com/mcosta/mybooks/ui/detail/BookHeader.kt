package com.mcosta.mybooks.ui.detail

import com.mcosta.mybooks.ui.look.PageDot
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.look.DropdownMenu
import com.mcosta.mybooks.ui.sharedCover
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import androidx.compose.material3.ColorScheme

/**
 * A large cover over a softly blurred copy of it, fading into the page (Android blurs from version 12; earlier
 * it's a shaded wash), then the title and authors. Swiping the cover shows the book's [details], then its author, in its
 * place (three dots show which). Used by the library, New in Portugal and catalogue book pages.
 */
@Composable
fun BookHeader(
    coverUrl: String?,
    title: String,
    authors: String,
    /** The second panel: label and value per line. */
    details: List<Pair<String, String>>,
    author: AuthorPanel?,
    /** Called when the author panel is first shown (its biography is fetched then). */
    onAuthorShown: () -> Unit,
    /** Opens one of the library's other books by the author. */
    onOpenBook: (Long) -> Unit,
    /** Shown as "Add a cover photo" when there is no cover; null hides it. */
    onAddPhoto: (() -> Unit)? = null,
    /** Chooses a photo already on the device; with [onAddPhoto], "Add a cover photo" then offers both. */
    onChoosePhoto: (() -> Unit)? = null,
    /** The key the list's cover used: the cover grows from there into this header. */
    shareKey: String? = null,
    /** More lines under [details], from Wikidata, and its page (credited under them). */
    facts: List<Pair<String, String>> = emptyList(),
    factsUrl: String? = null,
    /** Called when the details panel is first shown (the work's facts are fetched then). */
    onDetailsShown: () -> Unit = {},
    /** The page's, where its top bar shows this header's cloth behind its corners. */
    cloth: HeaderCloth? = null,
) {
    val pages = rememberPagerState { 3 }
    // The work's facts and the author's biography are fetched only when their panel is first shown.
    LaunchedEffect(pages.currentPage) {
        when (pages.currentPage) {
            1 -> onDetailsShown()
            2 -> onAuthorShown()
        }
    }
    val style = LocalLookStyle.current
    if (style != null) {
        val page = MaterialTheme.colorScheme
        LookHeader(
            style, coverUrl, title, authors, pages, COVER_HEIGHT, shareKey, cloth,
            addPhoto = if (coverUrl.isNullOrBlank() && onAddPhoto != null) ({ AddCoverPhoto(onAddPhoto, onChoosePhoto, page) }) else null,
            dots = { PageDots(current = pages.currentPage, count = pages.pageCount) },
        ) { if (it == 1) DetailsPanel(details + facts, factsUrl) else AuthorPanelView(author, onOpenBook) }
        return
    }
    Box(Modifier.fillMaxWidth()) {
        BookCover(coverUrl, Modifier.matchParentSize().blur(28.dp).alpha(0.5f), title = title, authors = authors)
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.2f), MaterialTheme.colorScheme.surface)),
            ),
        )
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HorizontalPager(pages, modifier = Modifier.fillMaxWidth().height(COVER_HEIGHT)) { page ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (page == 0) {
                        Surface(shape = RoundedCornerShape(6.dp), shadowElevation = 10.dp, modifier = Modifier.sharedCover(shareKey)) {
                            BookCover(coverUrl, Modifier.width(COVER_HEIGHT * 2 / 3).height(COVER_HEIGHT), title = title, authors = authors)
                        }
                    } else {
                        if (page == 1) DetailsPanel(details + facts, factsUrl) else AuthorPanelView(author, onOpenBook)
                    }
                }
            }
            PageDots(current = pages.currentPage, count = pages.pageCount)
            // No cover found: photograph the book, or choose a photo already on the phone.
            if (coverUrl.isNullOrBlank() && onAddPhoto != null) AddCoverPhoto(onAddPhoto, onChoosePhoto)
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (authors.isNotBlank()) Text(authors, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

private val COVER_HEIGHT = 225.dp

/** "Add a cover photo": the camera straight away, or a menu with the camera and the device's photos. */
@Composable
private fun AddCoverPhoto(onTakePhoto: () -> Unit, onChoosePhoto: (() -> Unit)?, menuColors: ColorScheme = MaterialTheme.colorScheme) {
    if (onChoosePhoto == null) {
        TextButton(onClick = onTakePhoto) { Text("Add a cover photo") }
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("Add a cover photo") }
        // The menu is on the page's paper, not on the header's cloth.
        MaterialTheme(menuColors) {
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("Take photo") }, onClick = { open = false; onTakePhoto() })
                DropdownMenuItem(text = { Text("Choose from photos") }, onClick = { open = false; onChoosePhoto() })
            }
        }
    }
}

/** The book's details in the cover's place, as plain text over the blurred backdrop: label and value per line. */
@Composable
private fun DetailsPanel(details: List<Pair<String, String>>, sourceUrl: String?) {
    val uris = LocalUriHandler.current
    // Centred when it fits, scrolling within the cover's height when Wikidata adds more than fits.
    Box(Modifier.fillMaxHeight().widthIn(max = 300.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((label, value) in details) {
                Row {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(108.dp),
                    )
                    Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            sourceUrl?.let { url ->
                Text(
                    "Wikidata",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { runCatching { uris.openUri(url) } },
                )
            }
        }
    }
}

/** Which of the header's panels is showing. */
@Composable
private fun PageDots(current: Int, count: Int) {
    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i -> PageDot(i == current, 7.dp) }
    }
}
