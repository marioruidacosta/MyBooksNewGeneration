package com.mcosta.mybooks.data.backup

import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.Challenge
import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.Quote
import com.mcosta.mybooks.domain.Bookmark
import com.mcosta.mybooks.domain.Ebook
import com.mcosta.mybooks.domain.EbookFormat
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class BackupFormatException(message: String, cause: Throwable? = null, val advice: String = "Choose another file.") : Exception(message, cause)

/** A book's community sharing id and "Don't share this book" setting, kept in backups. */
data class BackupShare(val shareId: String, val excluded: Boolean)

/**
 * Library backup file format: `{ "version": 1, "exportedAt": ..., "books": [...], "challenges": [...] }`. The review,
 * sharing, challenge, tag, series and loan fields are optional, so older backups stay readable and the version stays 1.
 */
object BackupSerializer {
    private const val VERSION = 1
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** [shares] is keyed by [Book.id]. */
    fun encode(
        books: List<Book>,
        exportedAt: Long,
        shares: Map<Long, BackupShare> = emptyMap(),
        challenges: List<Challenge> = emptyList(),
        hiddenSuggestions: Collection<String> = emptyList(),
        /** Quotes keyed by [Book.id]. */
        quotes: Map<Long, List<Quote>> = emptyMap(),
        /** Ebooks and bookmarks keyed by [Book.id]: the reading place and file details, never the file. */
        ebooks: Map<Long, Ebook> = emptyMap(),
        bookmarks: Map<Long, List<Bookmark>> = emptyMap(),
        /** Each bookcase's id and stored value. */
        bookcases: List<Pair<String, String>> = emptyList(),
        /** The readings before the one each book holds, keyed by [Book.id]. */
        readings: Map<Long, List<Reading>> = emptyMap(),
    ): String = json.encodeToString(
        BackupFile(
            VERSION, exportedAt,
            books.map { it.toBackup(shares[it.id], quotes[it.id].orEmpty(), ebooks[it.id], bookmarks[it.id].orEmpty(), readings[it.id].orEmpty()) },
            challenges.map { BackupChallenge(it.year, it.goal) },
            hiddenSuggestions.sorted(),
            bookcases.map { BackupBookcase(it.first, it.second) },
        ),
    )

    /**
     * Each book's ebook (without the file) and bookmarks, in the order of [decode]'s books (none in older backups);
     * their bookId is 0. Throws like [decode].
     */
    fun decodeEbooks(text: String): List<Pair<Ebook?, List<Bookmark>>> = file(text).books.map { b ->
        b.ebook?.let { Ebook(0, it.format, it.fileName, it.size, it.dateAdded, it.position, it.lastOpened) } to
            b.bookmarks.map { Bookmark(bookId = 0, position = it.position, label = it.label, dateAdded = it.dateAdded) }
    }

    /** Each book's earlier readings, in the order of [decode]'s books; null in a backup from before they were kept. Throws like [decode]. */
    fun decodeReadings(text: String): List<List<Reading>?> = file(text).books.map { it.readings }

    /** Throws [BackupFormatException] if [text] is not a valid version-1 backup. */
    fun decode(text: String): List<Book> = decodeWithShares(text).map { it.first }

    /** Each book with its sharing info, if the backup has it. Throws like [decode]. */
    fun decodeWithShares(text: String): List<Pair<Book, BackupShare?>> =
        file(text).books.map { it.toBook() to it.shareId?.let { id -> BackupShare(id, it.shareExcluded) } }

    /** The reading challenges (none in backups made before them). Throws like [decode]. */
    fun decodeChallenges(text: String): List<Challenge> = file(text).challenges.map { Challenge(it.year, it.goal) }

    /** Books marked "Not interested" in suggestions (none in older backups). Throws like [decode]. */
    fun decodeHiddenSuggestions(text: String): List<String> = file(text).hiddenSuggestions

    /** The physical library's bookcases, as id and stored value (none in older backups). Throws like [decode]. */
    fun decodeBookcases(text: String): List<Pair<String, String>> = file(text).bookcases.map { it.id to it.value }

    /** Each book's quotes, in the order of [decode]'s books (none in older backups); their bookId is 0. Throws like [decode]. */
    fun decodeQuotes(text: String): List<List<Quote>> =
        file(text).books.map { b -> b.quotes.map { Quote(bookId = 0, text = it.text, page = it.page, dateAdded = it.dateAdded, position = it.position) } }

    private fun file(text: String): BackupFile {
        val file = try {
            json.decodeFromString<BackupFile>(text)
        } catch (e: SerializationException) {
            throw BackupFormatException("Not a $APP_NAME backup file", e)
        } catch (e: IllegalArgumentException) {
            throw BackupFormatException("Not a $APP_NAME backup file", e)
        }
        if (file.version != VERSION) throw BackupFormatException(
            "This backup was made by a newer version of $APP_NAME", advice = "Update the app, then try again.",
        )
        return file
    }

    @Serializable
    private data class BackupFile(
        val version: Int,
        val exportedAt: Long = 0,
        val books: List<BackupBook> = emptyList(),
        val challenges: List<BackupChallenge> = emptyList(),
        val hiddenSuggestions: List<String> = emptyList(),
        val bookcases: List<BackupBookcase> = emptyList(),
    )

    @Serializable
    private data class BackupBookcase(val id: String, val value: String)

    @Serializable
    private data class BackupChallenge(val year: Int, val goal: Int)

    @Serializable
    private data class BackupQuote(val text: String = "", val page: Int? = null, val dateAdded: Long = 0, val position: String? = null)

    @Serializable
    private data class BackupEbook(
        val format: EbookFormat,
        val fileName: String = "",
        val size: Long = 0,
        val dateAdded: Long = 0,
        val position: String? = null,
        val lastOpened: Long? = null,
    )

    @Serializable
    private data class BackupBookmark(val position: String, val label: String = "", val dateAdded: Long = 0)

    @Serializable
    private data class BackupBook(
        val isbn: String? = null,
        val title: String = "",
        val authors: String = "",
        val publisher: String? = null,
        val publishedYear: Int? = null,
        val pageCount: Int? = null,
        val coverUrl: String? = null,
        val description: String? = null,
        val status: ReadingStatus = ReadingStatus.TO_READ,
        val rating: Int? = null,
        val notes: String = "",
        val dateAdded: Long = 0,
        val dateRead: Long? = null,
        val dateStarted: Long? = null,
        val currentPage: Int? = null,
        val progressPercent: Int? = null,
        val review: String = "",
        val shareId: String? = null,
        val shareExcluded: Boolean = false,
        val tags: List<String> = emptyList(),
        val series: String? = null,
        val seriesNumber: String? = null,
        val lentTo: String? = null,
        val lentOn: Long? = null,
        val shelfId: String? = null,
        val shelfPosition: Double? = null,
        val edition: String? = null,
        val translator: String? = null,
        /** By name, so a value this version doesn't know is no choice rather than an unreadable backup. */
        val medium: String? = null,
        val quotes: List<BackupQuote> = emptyList(),
        val ebook: BackupEbook? = null,
        val bookmarks: List<BackupBookmark> = emptyList(),
        val readings: List<Reading>? = null,
    ) {
        fun toBook() = Book(
            isbn = isbn, title = title, authors = authors, publisher = publisher, publishedYear = publishedYear,
            pageCount = pageCount, coverUrl = coverUrl, description = description, status = status,
            rating = rating, notes = notes, dateAdded = dateAdded, dateRead = dateRead,
            dateStarted = dateStarted, currentPage = currentPage, progressPercent = progressPercent, review = review,
            tags = tags, series = series, seriesNumber = seriesNumber, lentTo = lentTo, lentOn = lentOn,
            shelfId = shelfId, shelfPosition = shelfPosition, edition = edition, translator = translator,
            medium = BookMedium.entries.firstOrNull { it.name == medium },
        )
    }

    private fun Book.toBackup(share: BackupShare?, quotes: List<Quote>, ebook: Ebook?, bookmarks: List<Bookmark>, readings: List<Reading>) = BackupBook(
        isbn = isbn, title = title, authors = authors, publisher = publisher, publishedYear = publishedYear,
        pageCount = pageCount, coverUrl = coverUrl, description = description, status = status,
        rating = rating, notes = notes, dateAdded = dateAdded, dateRead = dateRead,
        dateStarted = dateStarted, currentPage = currentPage, progressPercent = progressPercent, review = review,
        shareId = share?.shareId, shareExcluded = share?.excluded ?: false,
        quotes = quotes.map { BackupQuote(it.text, it.page, it.dateAdded, it.position) },
        ebook = ebook?.let { BackupEbook(it.format, it.fileName, it.size, it.dateAdded, it.position, it.lastOpened) },
        bookmarks = bookmarks.map { BackupBookmark(it.position, it.label, it.dateAdded) },
        tags = tags, series = series, seriesNumber = seriesNumber, lentTo = lentTo, lentOn = lentOn,
        shelfId = shelfId, shelfPosition = shelfPosition, edition = edition, translator = translator,
        medium = medium?.name, readings = readings,
    )
}
