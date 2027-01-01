package com.mcosta.mybooks.ui.voice

import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.authors.sameTitleInLibrary
import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.physical.Bookcase
import com.mcosta.mybooks.physical.findShelf
import com.mcosta.mybooks.physical.isEbook
import com.mcosta.mybooks.physical.onShelf
import com.mcosta.mybooks.physical.paper
import com.mcosta.mybooks.ui.library.OUTSIDE_SEARCH_MIN
import com.mcosta.mybooks.ui.library.OutsideSearchState
import com.mcosta.mybooks.ui.library.OutsideSection
import com.mcosta.mybooks.ui.library.Section
import com.mcosta.mybooks.ui.library.label
import com.mcosta.mybooks.ui.library.lentText
import com.mcosta.mybooks.ui.physical.ordinal
import com.mcosta.mybooks.voice.Heard
import com.mcosta.mybooks.voice.booksSaid
import com.mcosta.mybooks.voice.hasTitle

/** What a card's button does. */
sealed interface VoiceAct {
    /** Searches for these words instead ("" for a fresh start). */
    data class Search(val words: String) : VoiceAct
    data class Open(val id: Long) : VoiceAct
    data class OpenShelf(val shelfId: String) : VoiceAct
    data class Update(val book: Book, val page: Int) : VoiceAct
    data class Finish(val book: Book) : VoiceAct

    /** [lookUp]: the lookup fills what the listing leaves empty. */
    data class Add(val book: Book, val lookUp: Boolean) : VoiceAct
    data class Retry(val section: OutsideSection) : VoiceAct
}

data class VoiceButton(val label: String, val act: VoiceAct)

/** What was asked for aloud, to confirm: nothing is changed without a tap. As the website's `CommandCard.tsx`. */
sealed interface VoiceCard {
    val title: String

    /** Which of these books was meant. */
    data class Pick(override val title: String, val books: List<Pair<Book, String>>) : VoiceCard

    data class Ask(
        override val title: String,
        val book: Book? = null,
        /** What would change, or the answer. */
        val line: String? = null,
        val more: String? = null,
        val text: String? = null,
        /** The last one does what was asked. */
        val buttons: List<VoiceButton> = emptyList(),
    ) : VoiceCard
}

/** The library a spoken command is about. */
data class VoiceLibrary(val books: List<Book> = emptyList(), val bookcases: List<Bookcase> = emptyList(), val ebookIds: Set<Long> = emptySet())

private val cancel = VoiceButton("Cancel", VoiceAct.Search(""))
private fun open(book: Book) = VoiceButton("Open the book", VoiceAct.Open(book.id))

/** The books a command can mean. The page and the end go to a book being read, when there is one among them. */
private fun meant(title: String?, where: Boolean, books: List<Book>): List<Book> {
    fun reading(list: List<Book>) = list.filter { it.status == ReadingStatus.READING }.sortedByDescending { it.dateStarted ?: 0 }
    if (title == null) return reading(books)
    val said = booksSaid(title, books)
    return if (where) said else reading(said).ifEmpty { said }
}

/** The card for [command]; [chosen] is the book picked when several could be meant, [outside] the search for a book to add. */
fun voiceCard(command: Heard.Command, library: VoiceLibrary, chosen: Long? = null, outside: OutsideSearchState = OutsideSearchState()): VoiceCard {
    val title = when (command) {
        is Heard.Add -> return addCard(command, library.books, outside)
        is Heard.Page -> command.title
        is Heard.Finished -> command.title
        is Heard.Where -> command.title
    }
    val all = meant(title, command is Heard.Where, library.books)
    if (all.isEmpty()) {
        return if (title == null) VoiceCard.Ask("You aren’t reading a book now", buttons = listOf(VoiceButton("OK", VoiceAct.Search(""))))
        else VoiceCard.Ask("“$title” isn’t in your library", buttons = listOf(cancel, VoiceButton("Search for it", VoiceAct.Search(title))))
    }
    val book = all.singleOrNull() ?: all.find { it.id == chosen } ?: return VoiceCard.Pick(
        when (command) {
            is Heard.Page -> "Which book are you on page ${command.page} of?"
            is Heard.Finished -> "Which book did you finish?"
            else -> "Which book?"
        },
        all.map { it to if (command is Heard.Where) it.authors else it.currentPage?.let { page -> "now $page" } ?: it.status.label() },
    )
    return when (command) {
        is Heard.Where -> whereCard(book, library)
        is Heard.Finished -> finishCard(book)
        is Heard.Page -> pageCard(book, command.page)
        is Heard.Add -> error("answered above")
    }
}

private fun whereCard(book: Book, library: VoiceLibrary): VoiceCard {
    val lentTo = book.lentTo
    val ebook = book.isEbook(library.ebookIds)
    val place = if (ebook || book.status == ReadingStatus.WISHLIST) null else library.bookcases.findShelf(book.shelfId)
    if (place != null && lentTo == null) {
        val index = if (book.shelfPosition == null) -1 else library.books.paper(library.ebookIds).onShelf(place.shelfId).indexOfFirst { it.id == book.id }
        return VoiceCard.Ask(
            "It is here", book, place.location, if (index >= 0) "${ordinal(index + 1)} from the left" else null,
            buttons = listOf(open(book), VoiceButton("Show the shelf", VoiceAct.OpenShelf(place.shelfId))),
        )
    }
    val line = when {
        book.status == ReadingStatus.WISHLIST -> "You don’t have it yet: it’s in To buy"
        lentTo != null -> lentText(lentTo, book.lentOn)
        ebook -> "It’s an ebook"
        else -> "No shelf chosen yet"
    }
    return VoiceCard.Ask("Where it is", book, line, buttons = listOf(cancel, open(book)))
}

private fun finishCard(book: Book): VoiceCard =
    if (book.status == ReadingStatus.READ) VoiceCard.Ask("Nothing to change", book, "Already in Read", buttons = listOf(cancel, open(book)))
    else VoiceCard.Ask("Mark it as read?", book, "Finished today", buttons = listOf(cancel, VoiceButton("Mark as read", VoiceAct.Finish(book))))

private fun pageCard(book: Book, page: Int): VoiceCard {
    val count = book.pageCount?.takeIf { it > 0 }
    if (count != null && page > count) {
        return VoiceCard.Ask("There is no page $page", book, "It has $count pages.", buttons = listOf(cancel, open(book)))
    }
    if (page == count) return finishCard(book)
    val of = if (count == null) "" else " of $count"
    val line = when {
        book.status != ReadingStatus.READING -> "${book.status.label()} to Reading, page $page$of"
        book.currentPage == null -> "Page $page$of"
        else -> "Page ${book.currentPage} to $page$of"
    }
    return VoiceCard.Ask("Update your page?", book, line, buttons = listOf(cancel, VoiceButton("Update", VoiceAct.Update(book, page))))
}

private fun AuthorBook.toAdd(status: ReadingStatus) = VoiceAct.Add(
    Book(
        title = title, authors = authors, isbn = isbn, publisher = publisher, publishedYear = year,
        pageCount = pageCount, coverUrl = coverUrl, description = description, status = status,
    ),
    lookUp = isbn != null && (description == null || pageCount == null || coverUrl == null || publisher == null),
)

private fun ReleaseBook.toAdd(status: ReadingStatus) = VoiceAct.Add(
    Book(
        title = title, authors = authors.joinToString(", "), isbn = isbn, publisher = publisher, publishedYear = year,
        coverUrl = cover ?: bnCover, status = status,
    ),
    lookUp = true,
)

private fun addCard(command: Heard.Add, library: List<Book>, outside: OutsideSearchState): VoiceCard {
    val title = command.title
    val others = VoiceButton("Another edition", VoiceAct.Search(title))
    fun alreadyHere(copy: Book) =
        VoiceCard.Ask("You have this book", copy, "Already in ${copy.status.label()}", buttons = listOf(others, open(copy)))
    library.firstOrNull { hasTitle(title, it.title) }?.let { return alreadyHere(it) }

    val online = outside.online
    if (title.trim().length >= OUTSIDE_SEARCH_MIN && (online is Section.Idle || online is Section.Searching)) {
        return VoiceCard.Ask("Looking for “$title”…")
    }
    // The one with exactly that title, else the first.
    val found = (online as? Section.Results)?.items.orEmpty().map { it.toAdd(command.status) } +
        (outside.releases as? Section.Results)?.items.orEmpty().map { it.book.toAdd(command.status) }
    val best = found.firstOrNull { hasTitle(title, it.book.title) } ?: found.firstOrNull()
    if (best != null) {
        val copy = library.firstOrNull { best.book.isbn != null && it.isbn == best.book.isbn }
            ?: sameTitleInLibrary(best.book.title, best.book.authors, library)
        if (copy != null) return alreadyHere(copy)
        return VoiceCard.Ask("Add this book?", best.book, command.status.label(), buttons = listOf(others, VoiceButton("Add", best)))
    }
    if (online is Section.Failed) {
        return VoiceCard.Ask(
            "Couldn’t look for it", text = "Check your connection and try again.",
            buttons = listOf(cancel, VoiceButton("Try again", VoiceAct.Retry(OutsideSection.ONLINE))),
        )
    }
    return VoiceCard.Ask("No book found for “$title”", buttons = listOf(cancel, VoiceButton("Search for it", VoiceAct.Search(title))))
}
