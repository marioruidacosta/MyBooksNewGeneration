package com.mcosta.mybooks.domain

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** How many covers the card's mosaic shows. */
const val REVIEW_MOSAIC = 24

/** How many of the mosaic's covers the shared picture shows (the last ones read), in rows of [PICTURE_ROW]. */
const val PICTURE_MOSAIC = 14

/** Covers in each of the picture's rows. */
const val PICTURE_ROW = 7

/** A fact of the card the shared picture can show. */
enum class ReviewFact { LONGEST, BUSIEST_MONTH, TOP_AUTHOR, SHORTEST, FIRST }

/** A book as the card shows it. [bookId] only on one's own card (its books open, its photo covers show). */
@Serializable
data class CardBook(val title: String, val cover: String?, val rating: Int?, val pages: Int?, val bookId: Long?)

@Serializable
data class CardMonth(val month: Int, val books: Int)

@Serializable
data class CardAuthor(val name: String, val books: Int)

/**
 * Everything a year-in-review card shows, the same JSON in the webapp: one's own card is drawn from it, and a published
 * review carries it (without photo covers or book ids) so friends see the same card.
 */
@Serializable
data class ReviewCardData(
    val v: Int = 1,
    val year: Int,
    val books: Int,
    val pages: Int,
    val average: Double?,
    val goal: Int?,
    val favourites: List<CardBook>,
    val longest: CardBook?,
    val shortest: CardBook?,
    val busiestMonth: CardMonth?,
    val topAuthor: CardAuthor?,
    val first: String?,
    val latest: String?,
    val mosaic: List<CardBook>,
) {
    /**
     * Only covers anyone may load: https links, and the public copies of shared books' photos ([photoCopies], by book id,
     * as "shared-covers/…" paths). Other photos are private, so friends see a title cover there.
     */
    fun forFriends(photoCopies: Map<Long, String> = emptyMap()): ReviewCardData {
        fun CardBook.shared() = copy(cover = cover?.takeIf { it.startsWith("https://") } ?: bookId?.let { photoCopies[it] }, bookId = null)
        return copy(
            favourites = favourites.map { it.shared() }, longest = longest?.shared(), shortest = shortest?.shared(),
            mosaic = mosaic.map { it.shared() },
        )
    }

    /** Every cover through [link]: a received card's "shared-covers/…" paths become links to the server's copies. */
    fun withCoverLinks(link: (String?) -> String?): ReviewCardData {
        fun CardBook.linked() = copy(cover = link(cover))
        return copy(
            favourites = favourites.map { it.linked() }, longest = longest?.linked(), shortest = shortest?.linked(),
            mosaic = mosaic.map { it.linked() },
        )
    }

    /** The two facts the shared picture shows: Longest and Busiest month, else the next ones this card has. */
    fun pictureFacts(): List<ReviewFact> = listOfNotNull(
        longest?.let { ReviewFact.LONGEST }, busiestMonth?.let { ReviewFact.BUSIEST_MONTH }, topAuthor?.let { ReviewFact.TOP_AUTHOR },
        shortest?.let { ReviewFact.SHORTEST }, first?.let { ReviewFact.FIRST },
    ).take(2)

    fun toJson(): String = JSON.encodeToString(serializer(), this)
}

private val JSON = Json { ignoreUnknownKeys = true; explicitNulls = true; encodeDefaults = true }

private fun Book.card() = CardBook(title, coverUrl, rating, pageCount, id)

fun cardData(r: YearReview): ReviewCardData = ReviewCardData(
    year = r.year,
    books = r.stats.books,
    pages = r.stats.pages,
    average = r.stats.averageScore,
    goal = r.goal,
    favourites = r.favourites.map { it.card() },
    longest = r.longest?.card(),
    shortest = r.shortest?.card(),
    busiestMonth = r.busiestMonth?.let { CardMonth(it, r.stats.perMonth[it - 1]) },
    topAuthor = r.stats.topAuthors.firstOrNull()?.takeIf { it.second > 1 }?.let { CardAuthor(it.first, it.second) },
    first = r.first?.title,
    latest = r.last?.takeIf { r.books.size > 1 }?.title,
    mosaic = r.books.takeLast(REVIEW_MOSAIC).map { it.card() },
)

/**
 * The only covers a received card may load: the book catalogues' and the shared copies on this server, as the server's
 * allowed_cover_url() has it. Any other address would tell its owner who looks at the card.
 */
private val CARD_COVER = Regex(
    "https://(books\\.google\\.com|books\\.googleusercontent\\.com|covers\\.openlibrary\\.org|rnod\\.bnportugal\\.gov\\.pt)(/.*)?" +
        "|shared-covers/[A-Za-z0-9_-]+/[A-Za-z0-9_-]+\\.jpg",
)

/** What a card can show of one someone else wrote: values no card holds become null, extra books are left out. */
private fun ReviewCardData.drawable(): ReviewCardData {
    fun CardBook.drawable() = copy(cover = cover?.takeIf(CARD_COVER::matches), rating = rating?.takeIf { it in 1..5 })
    return copy(
        goal = goal?.takeIf { it > 0 },
        favourites = favourites.take(REVIEW_FAVOURITES).map { it.drawable() },
        longest = longest?.drawable(),
        shortest = shortest?.drawable(),
        busiestMonth = busiestMonth?.takeIf { it.month in 1..12 },
        mosaic = mosaic.take(REVIEW_MOSAIC).map { it.drawable() },
    )
}

/** A published card as sent by the server; null when it isn't one this version can draw. */
fun reviewCardData(json: String): ReviewCardData? = try {
    JSON.decodeFromString(ReviewCardData.serializer(), json).takeIf { it.v == 1 }?.drawable()
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
