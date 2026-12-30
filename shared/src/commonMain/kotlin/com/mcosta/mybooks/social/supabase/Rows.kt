package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.social.model.BrainshelfDayCard
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.reviewCardData
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.CommunityNews
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.PublicBookState
import com.mcosta.mybooks.social.model.Relationship
import com.mcosta.mybooks.social.model.Visibility
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant
import com.mcosta.mybooks.social.model.BookReview
import com.mcosta.mybooks.social.model.BookScore
import com.mcosta.mybooks.social.model.BookSuggestion
import com.mcosta.mybooks.social.model.CommunitySuggestion
import com.mcosta.mybooks.social.model.FriendReading
import com.mcosta.mybooks.social.model.FriendWithBook

/** A row of the feed / person_activity functions. */
@Serializable
internal data class FeedRow(
    val id: Long,
    val kind: String,
    val rating: Int? = null,
    val progress: Int? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("actor_id") val actorId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    @SerialName("book_id") val bookId: String? = null,
    val isbn: String? = null,
    val title: String? = null,
    /** Null for a year in review (no book). */
    val authors: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    val review: String? = null,
    @SerialName("like_count") val likeCount: Int = 0,
    @SerialName("liked_by_me") val likedByMe: Boolean = false,
    @SerialName("book_blurb") val bookBlurb: String? = null,
    @SerialName("book_pages") val bookPages: Int? = null,
    @SerialName("book_current_page") val bookCurrentPage: Int? = null,
    @SerialName("review_year") val reviewYear: Int? = null,
    @SerialName("review_summary") val reviewSummary: JsonObject? = null,
)

internal fun FeedRow.toEntry(avatarUrl: (String?) -> String?, coverLink: (String?) -> String? = { it }) = FeedEntry(
    id = id,
    actor = Person(actorId, username, displayName, avatarUrl(avatarPath)),
    kind = ActivityKind.valueOf(kind.uppercase()),
    rating = rating,
    progress = progress,
    createdAt = Instant.parse(createdAt),
    book = bookId?.let { FeedBook(it, isbn, title.orEmpty(), authors.orEmpty(), coverLink(coverUrl), bookBlurb, bookPages, bookCurrentPage) },
    review = review,
    likeCount = likeCount,
    likedByMe = likedByMe,
    yearReview = reviewSummary?.takeIf { kind == "year_review" }?.let { reviewCardData(it.toString()) }?.withCoverLinks(coverLink),
    brainshelfDay = reviewSummary?.takeIf { kind == "brainshelf_day" }?.let(::brainshelfDayCard),
)

/** Null when a field is missing or a mark is not a finished game's (a newer server's summary this version can't read). */
internal fun brainshelfDayCard(summary: JsonObject): BrainshelfDayCard? = runCatching {
    val finished = mapOf("solved" to Status.SOLVED, "failed" to Status.FAILED, "gave_up" to Status.GAVE_UP)
    BrainshelfDayCard(
        date = summary.getValue("date").jsonPrimitive.content,
        number = summary.getValue("number").jsonPrimitive.int,
        marks = summary.getValue("marks").jsonArray.map { finished.getValue(it.jsonPrimitive.content) },
        score = summary.getValue("score").jsonPrimitive.int,
        streak = summary.getValue("streak").jsonPrimitive.int,
    )
}.getOrNull()

@Serializable
internal data class CommunityNewsRow(
    val kind: String,
    @SerialName("person_id") val personId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    @SerialName("activity_id") val activityId: Long? = null,
    @SerialName("activity_kind") val activityKind: String? = null,
    val title: String? = null,
    @SerialName("review_year") val reviewYear: Int? = null,
    val at: String,
    @SerialName("from_link") val fromLink: Boolean = false,
)

/** Null for a kind this version doesn't know. */
internal fun CommunityNewsRow.toNews(avatarUrl: (String?) -> String?): CommunityNews? = CommunityNews(
    kind = when (kind) {
        "like" -> CommunityNews.Kind.LIKE
        "accepted" -> CommunityNews.Kind.ACCEPTED
        else -> return null
    },
    person = Person(personId, username, displayName, avatarUrl(avatarPath)),
    activityId = activityId,
    activityKind = activityKind?.let { k -> ActivityKind.entries.firstOrNull { it.name == k.uppercase() } },
    title = title,
    reviewYear = reviewYear,
    at = Instant.parse(at),
    fromLink = fromLink,
)

internal fun ReadingStatus.dbValue() = when (this) {
    ReadingStatus.READING -> "reading"
    ReadingStatus.READ -> "read"
    ReadingStatus.TO_READ -> "to_read"
    ReadingStatus.DID_NOT_FINISH -> "did_not_finish"
    ReadingStatus.WISHLIST -> "to_buy"
}

/** publish_book's `book` argument. */
internal fun PublicBookState.toBookJson(): JsonObject = buildJsonObject {
    put("id", shareId)
    put("isbn", isbn)
    put("title", title)
    put("authors", authors)
    put("cover_url", coverUrl)
    put("status", status.dbValue())
    put("rating", rating)
    put("progress", progress)
    put("review", review)
    put("blurb", blurb)
    put("pages", pages)
    put("current_page", currentPage)
    put("finished_on", finishedOn)
}

/** A book sent to a friend or a club: the `p_book` argument of suggest_book and the club functions. [cover]: as the server takes it. */
internal fun FeedBook.toBookArg(cover: (String?) -> String?): JsonObject = buildJsonObject {
    put("isbn", isbn)
    put("title", title)
    put("authors", authors)
    put("cover_url", cover(coverUrl))
    put("pages", pages)
    put("blurb", blurb)
}

/** publish_book's `before` argument: only the fields that decide which entries are created. */
internal fun PublicBookState.toBeforeJson(): JsonObject = buildJsonObject {
    put("status", status.dbValue())
    put("rating", rating)
    put("progress", progress)
    put("review", review)
}

/** Rows as PostgREST returns them (column names from supabase/migrations). */
@Serializable
internal data class ProfileRow(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val visibility: String = "friends",
    @SerialName("share_activity") val shareActivity: Boolean = true,
)

@Serializable
internal data class NewProfileRow(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
)

@Serializable
internal data class FriendshipRow(
    val requester: String,
    val addressee: String,
    val status: String,
    @SerialName("responded_at") val respondedAt: String? = null,
    @SerialName("from_link") val fromLink: Boolean = false,
)

@Serializable
internal data class FriendLinkRow(val code: String, @SerialName("expires_at") val expiresAt: String)

@Serializable
internal data class NewReportRow(
    val reporter: String,
    val reported: String,
    val reason: String,
    val details: String?,
    val activity: Long? = null,
)

internal fun visibilityOf(value: String) = if (value == "public") Visibility.PUBLIC else Visibility.FRIENDS

internal fun Visibility.dbValue() = if (this == Visibility.PUBLIC) "public" else "friends"

internal fun ProfileRow.toProfile(avatarUrl: (String?) -> String?) =
    Profile(id, username, displayName, avatarUrl(avatarPath), visibilityOf(visibility), shareActivity)

internal fun ProfileRow.toPerson(avatarUrl: (String?) -> String?) =
    Person(id, username, displayName, avatarUrl(avatarPath), visibilityOf(visibility))

/** How [me] relates to [other], from the friendship rows visible to me. */
internal fun relationshipFrom(rows: List<FriendshipRow>, me: String, other: String): Relationship {
    val row = rows.firstOrNull { setOf(it.requester, it.addressee) == setOf(me, other) } ?: return Relationship.NONE
    return when {
        row.status == "accepted" -> Relationship.FRIENDS
        row.requester == me -> Relationship.REQUEST_SENT
        else -> Relationship.REQUEST_RECEIVED
    }
}

/** The book_score function's row. */
@Serializable
internal data class BookScoreRow(
    val ratings: Int = 0,
    val average: Double? = null,
    val five: Int = 0,
    val four: Int = 0,
    val three: Int = 0,
    val two: Int = 0,
    val one: Int = 0,
    val reviews: Int = 0,
) {
    fun toScore() = BookScore(ratings, average, listOf(five, four, three, two, one), reviews)
}

/** A row of the book_reviews function. */
@Serializable
internal data class BookReviewRow(
    @SerialName("person_id") val personId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val rating: Int? = null,
    val review: String = "",
    @SerialName("updated_at") val updatedAt: String,
) {
    fun toReview(avatarUrl: (String?) -> String?) =
        BookReview(Person(personId, username, displayName, avatarUrl(avatarPath)), rating, review, Instant.parse(updatedAt))
}

/** A row of the community_suggestions function. */
@Serializable
internal data class CommunitySuggestionRow(
    val isbn: String,
    val title: String,
    val authors: String = "",
    @SerialName("cover_url") val coverUrl: String? = null,
    val readers: Int = 0,
    val because: String = "",
) {
    fun toSuggestion() = CommunitySuggestion(isbn, title, authors, coverUrl, readers, because)
}

internal fun readingStatusOf(db: String): ReadingStatus = when (db) {
    "reading" -> ReadingStatus.READING
    "read" -> ReadingStatus.READ
    "to_read" -> ReadingStatus.TO_READ
    "did_not_finish" -> ReadingStatus.DID_NOT_FINISH
    else -> ReadingStatus.WISHLIST
}

/** A row of friends_reading. */
@Serializable
internal data class FriendReadingRow(
    @SerialName("actor_id") val actorId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    @SerialName("book_id") val bookId: String,
    val isbn: String? = null,
    val title: String,
    val authors: String = "",
    @SerialName("cover_url") val coverUrl: String? = null,
    val pages: Int? = null,
    @SerialName("current_page") val currentPage: Int? = null,
    val progress: Int? = null,
    @SerialName("updated_at") val updatedAt: String,
)

internal fun FriendReadingRow.toReading(avatarUrl: (String?) -> String?, coverLink: (String?) -> String? = { it }) = FriendReading(
    person = Person(actorId, username, displayName, avatarUrl(avatarPath)),
    book = FeedBook(bookId, isbn, title, authors, coverLink(coverUrl), pages = pages, currentPage = currentPage),
    progress = progress,
    updatedAt = Instant.parse(updatedAt),
)

/** A row of friends_with_book. */
@Serializable
internal data class FriendWithBookRow(
    @SerialName("actor_id") val actorId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val status: String,
    val rating: Int? = null,
    val progress: Int? = null,
    val review: String = "",
)

internal fun FriendWithBookRow.toFriend(avatarUrl: (String?) -> String?) = FriendWithBook(
    person = Person(actorId, username, displayName, avatarUrl(avatarPath)),
    status = readingStatusOf(status),
    rating = rating,
    progress = progress,
    review = review,
)

/** A row of my_book_suggestions. */
@Serializable
internal data class BookSuggestionRow(
    val id: Long,
    @SerialName("sender_id") val senderId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val isbn: String? = null,
    val title: String,
    val authors: String = "",
    @SerialName("cover_url") val coverUrl: String? = null,
    val pages: Int? = null,
    val blurb: String? = null,
    val note: String = "",
    @SerialName("created_at") val createdAt: String,
    val seen: Boolean = false,
)

internal fun BookSuggestionRow.toSuggestion(avatarUrl: (String?) -> String?, coverLink: (String?) -> String? = { it }) = BookSuggestion(
    id = id,
    sender = Person(senderId, username, displayName, avatarUrl(avatarPath)),
    book = FeedBook("suggestion:$id", isbn, title, authors, coverLink(coverUrl), blurb, pages),
    note = note,
    createdAt = Instant.parse(createdAt),
    seen = seen,
)
