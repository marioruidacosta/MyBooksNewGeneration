package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.data.releases.ReleasesRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.eachOnce
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.FeedScope
import com.mcosta.mybooks.social.model.SessionState
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Gathers what the bell's notices are made from. Signed out (or without [social]) only the library's own: year in review,
 * stalled and lent books, new editions, and favourite authors and publishers. Each source that fails (offline) counts as empty.
 */
class NoticeSource(
    /** The library's books, each also for every time it was read before (see withReadings). */
    private val library: suspend () -> List<Book>,
    private val social: SocialServices?,
    private val favouriteAuthors: () -> List<String>,
    private val releases: ReleasesRepository?,
    private val favouritePublishers: () -> List<String> = { emptyList() },
    private val lentDays: () -> Int? = { null },
) {
    suspend fun load(now: Instant): NoticeInputs {
        val me = (social?.auth?.session?.value as? SessionState.SignedIn)?.userId
        val s = social?.takeIf { me != null }
        val readings = library()
        val books = readings.eachOnce()
        val authors = favouriteAuthors()
        val publishers = favouritePublishers()
        return NoticeInputs(
            library = books,
            readings = readings,
            suggestions = s?.let { orElse(emptyList()) { it.activity.bookSuggestions() } }.orEmpty(),
            requests = s?.let { orElse(emptyList()) { it.friends.incomingRequests() } }.orEmpty(),
            news = s?.let { orElse(emptyList()) { it.activity.communityNews(now - KEEP_DAYS.days) } }.orEmpty(),
            friendsFeed = s?.let { orElse(emptyList()) { it.activity.feed(FeedScope.FRIENDS).entries } }.orEmpty(),
            me = me,
            releases = if (releases == null || (books.isEmpty() && authors.isEmpty() && publishers.isEmpty())) emptyMap() else latestReleases(releases),
            favouriteAuthors = authors,
            favouritePublishers = publishers,
            lentDays = lentDays(),
            clubNews = s?.clubs?.let { orElse(emptyList()) { it.news(now - KEEP_DAYS.days) } }.orEmpty(),
        )
    }

    /** The newest finished month of New in Portugal, as the monthly alert reads it. */
    private suspend fun latestReleases(repo: ReleasesRepository): Map<String, List<ReleaseBook>> = orElse(emptyMap()) {
        repo.latestFinished()?.let { mapOf(it.month to it.books) }.orEmpty()
    }

    private suspend fun <T> orElse(empty: T, load: suspend () -> T): T = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        empty
    }
}
