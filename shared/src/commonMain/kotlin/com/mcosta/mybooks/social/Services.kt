package com.mcosta.mybooks.social

import com.mcosta.mybooks.social.model.BookReview
import com.mcosta.mybooks.social.model.BookScore
import com.mcosta.mybooks.social.model.BookSuggestion
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.CommunitySuggestion
import com.mcosta.mybooks.social.model.CommunityNews
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.social.model.FriendReading
import com.mcosta.mybooks.social.model.FriendWithBook
import com.mcosta.mybooks.social.model.FeedCursor
import com.mcosta.mybooks.social.model.FeedPage
import com.mcosta.mybooks.social.model.FeedScope
import com.mcosta.mybooks.social.model.InviteLink
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.PublicBookState
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.Relationship
import com.mcosta.mybooks.social.model.ReportReason
import com.mcosta.mybooks.social.model.SearchResult
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Instant

/** Failures the social screens explain to the user; every service call throws only this. */
class SocialException(val kind: Kind, message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** REJECTED: the server refused the data (e.g. a title over its length limit). */
    /** SHARING_OFF: refused because the person doesn't share their activity. */
    enum class Kind { OFFLINE, SECURE_CONNECTION, TIMEOUT, INVALID_CODE, USERNAME_TAKEN, NOT_AVAILABLE, REJECTED, TOO_MANY, SHARING_OFF, OTHER }
}

/** Email one-time-code sign-in. */
interface AuthService {
    val session: StateFlow<SessionState>
    suspend fun sendCode(email: String)
    suspend fun verifyCode(email: String, code: String)
    suspend fun signOut()

    /** Ends this device's session on the server; when the server can't be reached, it's forgotten here anyway. */
    suspend fun endSession() = signOut()
}

interface ProfileService {
    /** The signed-in user's profile, or null if they haven't chosen a username yet. */
    suspend fun myProfile(): Profile?
    suspend fun isUsernameAvailable(username: String): Boolean
    suspend fun createProfile(username: String, displayName: String): Profile
    suspend fun updateProfile(displayName: String, visibility: Visibility): Profile
    suspend fun uploadAvatar(jpeg: ByteArray): Profile
    /** Turns automatic sharing on or off; off also removes everything shared, on the server. */
    suspend fun setShareActivity(enabled: Boolean): Profile
    /** Another person, or null if they don't exist or a block hides them. */
    suspend fun person(userId: String): Person?
    /** Deletes the community account (avatar, profile, friendships); the local library is untouched. */
    suspend fun deleteAccount()
}

interface FriendsService {
    suspend fun friends(): List<Person>
    suspend fun incomingRequests(): List<Person>
    suspend fun outgoingRequests(): List<Person>
    /** At least 2 characters after trimming, else an empty list without a network call. */
    suspend fun search(query: String): List<SearchResult>
    suspend fun relationship(userId: String): Relationship
    /** Sends a request, or accepts theirs if they already asked; returns the new relationship. */
    suspend fun sendRequest(userId: String): Relationship
    suspend fun respond(requesterId: String, accept: Boolean)
    suspend fun cancelRequest(userId: String)
    suspend fun removeFriend(userId: String)
    /** My invitation link, made when I have none that works; [fresh] replaces it by a new one. */
    suspend fun inviteLink(fresh: Boolean = false): InviteLink = throw SocialException(SocialException.Kind.NOT_AVAILABLE, "not available")
}

interface SafetyService {
    suspend fun block(userId: String)
    suspend fun unblock(userId: String)
    suspend fun blockedPeople(): List<Person>
    /** [activityId]: the feed entry being reported, if any. */
    suspend fun report(userId: String, reason: ReportReason, details: String?, activityId: Long? = null)
}

/** Shared book activity: publishing (by the phone, automatically) and the feed. */
interface ActivityService {
    /** Uploads a book's public state; [before] is its state before the first shared change (null for a new book). */
    suspend fun publish(book: PublicBookState, before: PublicBookState?)
    /** Removes a shared book and its entries. Unknown ids are not an error. */
    suspend fun unpublish(shareId: String)
    suspend fun unpublishAll()
    suspend fun feed(scope: FeedScope, cursor: FeedCursor? = null): FeedPage
    /** One person's entries; empty when the caller may not see them. */
    suspend fun personActivity(userId: String, cursor: FeedCursor? = null): FeedPage
    suspend fun like(activityId: Long)
    suspend fun unlike(activityId: Long)
    suspend fun likers(activityId: Long): List<Person>
    /** Likes on the signed-in person's activity and their friend requests accepted, after [since], newest first. */
    suspend fun communityNews(since: Instant): List<CommunityNews> = emptyList()
    /** One activity, as the feed shows it; null when it is gone or the caller may not see it. */
    suspend fun activityEntry(id: Long): FeedEntry? = null
    /** Publishes (or replaces) the year in review [card] (already [ReviewCardData.forFriends]); its entry's id. */
    suspend fun publishYearReview(card: ReviewCardData): Long = throw SocialException(SocialException.Kind.NOT_AVAILABLE, "not available")
    /** The community's scores for the book with [isbn] (readers the caller may see, not the caller). */
    suspend fun bookScore(isbn: String): BookScore
    /** Readers' scores and reviews of the book, written reviews first, newest first; [skip] pages. */
    suspend fun bookReviews(isbn: String, skip: Int = 0): List<BookReview>
    /** Books loved by readers who also loved the books with [likedIsbns] (at most 50 are sent), most readers first. */
    suspend fun communitySuggestions(likedIsbns: List<String>): List<CommunitySuggestion>
    /** Books friends have on Reading (friends who share activity, not blocked), newest first, at most 20. */
    suspend fun friendsReading(): List<FriendReading> = emptyList()
    /** Friends who have a book with this ISBN: read first, then reading, to read, to buy. */
    suspend fun friendsWithBook(isbn: String): List<FriendWithBook> = emptyList()
    /** Suggests [book] to [recipients] (friends only); how many got it: those who already had it from you don't. */
    suspend fun suggestBook(book: FeedBook, recipients: List<String>, note: String): Int = 0
    /** What friends suggested to the signed-in person and is still open, newest first. */
    suspend fun bookSuggestions(): List<BookSuggestion> = emptyList()
    /** The person has looked at these suggestions: only the ones on their screen. */
    suspend fun markSuggestionsSeen(ids: List<Long>) = Unit
    /** The book was added or dismissed. */
    suspend fun closeSuggestion(id: Long) = Unit
}

class SocialServices(
    val auth: AuthService,
    val profiles: ProfileService,
    val friends: FriendsService,
    val safety: SafetyService,
    val activity: ActivityService,
    /** The library sync endpoint; null where sync is unavailable. */
    val sync: com.mcosta.mybooks.sync.SyncApi? = null,
    /** Public copies of shared books' cover photos; null where photos aren't shared. */
    val sharedCovers: com.mcosta.mybooks.share.SharedCovers? = null,
    /** Brainshelf, the daily puzzles, played as this account; null where it isn't available. */
    val brainshelf: com.mcosta.mybooks.brainshelf.BrainshelfApi? = null,
    /** The book clubs; null where they aren't available. */
    val clubs: ClubsService? = null,
)
