package com.mcosta.mybooks.domain

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** How many covers the card's mosaic shows. */
const val REVIEW_MOSAIC = 24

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
    /** Only covers anyone may load (https links); one's own photos are private, so friends see a title cover there. */
    fun forFriends(): ReviewCardData {
        fun CardBook.shared() = copy(cover = cover?.takeIf { it.startsWith("https://") }, bookId = null)
        return copy(
            favourites = favourites.map { it.shared() }, longest = longest?.shared(), shortest = shortest?.shared(),
            mosaic = mosaic.map { it.shared() },
        )
    }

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

/** A published card as sent by the server; null when it isn't one this version can draw. */
fun reviewCardData(json: String): ReviewCardData? = try {
    JSON.decodeFromString(ReviewCardData.serializer(), json).takeIf { it.v == 1 }
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
