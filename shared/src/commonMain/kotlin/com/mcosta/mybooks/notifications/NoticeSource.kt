package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.data.releases.ReleasesRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.FeedScope
import com.mcosta.mybooks.social.model.SessionState
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Gathers what the bell's notices are made from. Signed out (or without [social]) only the library's own: year in review,
 * stalled books and favourite authors. Each source that fails (offline) counts as empty.
 */
class NoticeSource(
    private val library: suspend () -> List<Book>,
    private val social: SocialServices?,
    private val favouriteAuthors: () -> List<String>,
    private val releases: ReleasesRepository?,
) {
    suspend fun load(now: Instant): NoticeInputs {
        val me = (social?.auth?.session?.value as? SessionState.SignedIn)?.userId
        val s = social?.takeIf { me != null }
        val favourites = favouriteAuthors()
        return NoticeInputs(
            library = library(),
            suggestions = s?.let { orElse(emptyList()) { it.activity.bookSuggestions() } }.orEmpty(),
            requests = s?.let { orElse(emptyList()) { it.friends.incomingRequests() } }.orEmpty(),
            news = s?.let { orElse(emptyList()) { it.activity.communityNews(now - KEEP_DAYS.days) } }.orEmpty(),
            friendsFeed = s?.let { orElse(emptyList()) { it.activity.feed(FeedScope.FRIENDS).entries } }.orEmpty(),
            me = me,
            releases = if (favourites.isEmpty() || releases == null) emptyMap() else latestReleases(releases),
            favouriteAuthors = favourites,
        )
    }

    /** The newest finished month of New in Portugal, as the monthly alert reads it. */
    private suspend fun latestReleases(repo: ReleasesRepository): Map<String, List<ReleaseBook>> = orElse(emptyMap()) {
        val month = repo.months().value.filter { it.complete }.maxOfOrNull { it.month } ?: return@orElse emptyMap()
        mapOf(month to repo.books(month).value)
    }

    private suspend fun <T> orElse(empty: T, load: suspend () -> T): T = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        empty
    }
}
