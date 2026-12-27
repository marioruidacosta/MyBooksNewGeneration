package com.mcosta.mybooks.social

import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MyClubs
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** The book clubs, the same calls the website makes (`web/src/clubs/api.ts`). They throw only [SocialException]. */
interface ClubsService {
    suspend fun mine(): MyClubs
    suspend fun page(id: Long): Club

    /** The new club's id. */
    suspend fun start(name: String, friends: List<String>): Long

    /** How many of [friends] were invited. */
    suspend fun invite(id: Long, friends: List<String>): Int
    suspend fun answer(id: Long, join: Boolean)
    suspend fun rename(id: Long, name: String)

    /** Removes a member, or takes back an open invitation. */
    suspend fun remove(id: Long, personId: String)
    suspend fun leave(id: Long)
    suspend fun close(id: Long)

    /** False when the book is already on the list, or being read. */
    suspend fun suggest(id: Long, book: FeedBook): Boolean
    suspend fun removeSuggestion(bookId: Long)

    /** Whether I like a suggested book; null takes my vote back. */
    suspend fun vote(bookId: Long, like: Boolean?)

    /** Starts [what] beside what is being read, to finish by [finish] if given. Returns its id. */
    suspend fun startBook(id: Long, what: ClubPick, finish: LocalDate?): Long
    suspend fun finishBook(bookId: Long)

    /** Stops reading it for now: it goes back to the suggestions. */
    suspend fun readLater(bookId: Long)

    /** Null clears the date. */
    suspend fun setFinish(bookId: Long, finish: LocalDate?)

    /** I have opened the club during this reading; [copy] is my library's copy (its uuid), null when there is none (yet). */
    suspend fun openBook(bookId: Long, copy: String?)
    suspend fun showProgress(bookId: Long, show: Boolean)

    /** What others did in my clubs since then, newest first. */
    suspend fun news(since: Instant): List<ClubNews>
}
