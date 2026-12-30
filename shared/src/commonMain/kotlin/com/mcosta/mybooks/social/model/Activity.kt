package com.mcosta.mybooks.social.model

import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.domain.ReviewCardData

import com.mcosta.mybooks.domain.ReadingStatus
import kotlin.time.Instant

enum class ActivityKind { STARTED, FINISHED, WANT_TO_READ, WANT_TO_BUY, RATED, REVIEWED, PROGRESS, YEAR_REVIEW, BRAINSHELF_DAY }

/** A posted Brainshelf day, as the server built it: number since the first day, one mark per game in display order. */
data class BrainshelfDayCard(val date: String, val number: Int, val marks: List<Status>, val score: Int, val streak: Int)

/** The Activity screen's tabs: friends and me, or every public reader. */
enum class FeedScope { FRIENDS, EVERYONE }

/** What the community sees of one book. Also used for the "before" state (status, rating, progress, review). */
data class PublicBookState(
    val shareId: String,
    val isbn: String?,
    val title: String,
    val authors: String,
    val coverUrl: String?,
    val status: ReadingStatus,
    val rating: Int?,
    val progress: Int?,
    val review: String,
    /** The start of the book's description, its page count and the page the reader is on (none create activity). */
    val blurb: String? = null,
    val pages: Int? = null,
    val currentPage: Int? = null,
    /** When a Read book was finished: an old day (back from reading it again) isn't told as news. */
    val finishedOn: Long? = null,
)

data class FeedBook(
    val shareId: String,
    val isbn: String?,
    val title: String,
    val authors: String,
    val coverUrl: String?,
    val blurb: String? = null,
    val pages: Int? = null,
    val currentPage: Int? = null,
)

/** A friend's book on Reading, for "Friends are reading". */
data class FriendReading(val person: Person, val book: FeedBook, val progress: Int?, val updatedAt: Instant)

/** A friend who has a book (by ISBN): their shelf, score, progress and the start of their review ("" for none). */
data class FriendWithBook(val person: Person, val status: ReadingStatus, val rating: Int?, val progress: Int?, val review: String)

data class FeedEntry(
    val id: Long,
    val actor: Person,
    val kind: ActivityKind,
    /** The rating or progress when the entry was made (rated / progress entries). */
    val rating: Int?,
    val progress: Int?,
    val createdAt: Instant,
    /** The entry's book; null only on a published year in review. */
    val book: FeedBook?,
    /** The book's current review, only on reviewed entries. */
    val review: String?,
    val likeCount: Int,
    val likedByMe: Boolean,
    /** The card of a published year in review ([ActivityKind.YEAR_REVIEW]). */
    val yearReview: ReviewCardData? = null,
    /** The result of a posted Brainshelf day ([ActivityKind.BRAINSHELF_DAY]). */
    val brainshelfDay: BrainshelfDayCard? = null,
)

/** Something that happened to the signed-in person: a like on their activity, or their friend request accepted. */
data class CommunityNews(
    val kind: Kind,
    val person: Person,
    val activityId: Long?,
    val activityKind: ActivityKind?,
    /** The liked entry's book title; null on a year in review and on accepted requests. */
    val title: String?,
    val reviewYear: Int?,
    val at: Instant,
    /** An accepted friend who came through my invitation link, so was never asked. */
    val fromLink: Boolean = false,
) {
    enum class Kind { LIKE, ACCEPTED }
}

/** Where the next page starts: the last entry seen. */
data class FeedCursor(val createdAt: Instant, val id: Long)

/** [next] is null when there are no more entries. */
data class FeedPage(val entries: List<FeedEntry>, val next: FeedCursor?)

const val FEED_PAGE_SIZE = 20

/** Reviews per page of [ActivityService.bookReviews] (the server function's default). */
const val BOOK_REVIEWS_PAGE = 10

/** The community's scores for a book: [perScore] is how many gave 5, 4, 3, 2 and 1 stars, in that order. */
data class BookScore(val ratings: Int, val average: Double?, val perScore: List<Int>, val reviews: Int) {
    companion object {
        val NONE = BookScore(0, null, List(5) { 0 }, 0)
    }
}

/** A reader's score and review of a book. */
data class BookReview(val person: Person, val rating: Int?, val review: String, val updatedAt: Instant)

/** The longest note on a book suggestion, and how many friends one can go to (the server's limits). */
const val SUGGESTION_NOTE_MAX = 280
const val SUGGESTION_MAX_FRIENDS = 20

/** A book a friend suggested to the signed-in person. [seen]: they have looked at it (the badge counts the others). */
data class BookSuggestion(
    val id: Long,
    val sender: Person,
    val book: FeedBook,
    val note: String,
    val createdAt: Instant,
    val seen: Boolean,
)

/** A book community readers loved: [readers] of them who also loved the reader's favourite [because] (an ISBN). */
data class CommunitySuggestion(
    val isbn: String,
    val title: String,
    val authors: String,
    val coverUrl: String?,
    val readers: Int,
    val because: String,
)
