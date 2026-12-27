package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.SessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** New notices of [owner]'s book clubs, for the phone's notification bar. */
data class ClubAlert(val owner: String, val notices: List<Notice>)

/**
 * The background check for the book clubs' news (there are no push notifications): what wasn't told on this phone nor
 * read in the bell. An account's first check only takes note of the time, so nobody is told a week of old news.
 */
class ClubAlerts(
    private val social: SocialServices, private val store: NoticeStore, private val switches: NoticeSwitches, private val prefs: Preferences?,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    /** Whether there is someone to check for. */
    val signedIn: Flow<Boolean> = social.auth.session.filter { it !is SessionState.Loading }.map { it is SessionState.SignedIn }

    /** What to notify, or null when there's nothing new. A network failure is thrown, so the work is tried again. */
    suspend fun check(): ClubAlert? {
        val session = withTimeoutOrNull(SESSION_WAIT) { social.auth.session.first { it !is SessionState.Loading } }
        val owner = (session as? SessionState.SignedIn)?.userId ?: return null
        val clubs = social.clubs ?: return null
        val now = clock()
        val since = prefs?.get(sinceKey(owner))?.toLongOrNull()?.let(Instant::fromEpochMilliseconds)
        if (since == null || !switches.isOn(NoticeSwitches.Switch.CLUBS)) {
            // Turned on again, it tells what happens from then on.
            prefs?.set(sinceKey(owner), now.toEpochMilliseconds().toString())
            return null
        }
        val news = clubs.news(now - KEEP_DAYS.days).filter { it.at > since }
        val state = store.load()
        val fresh = clubNotices(news).filter { it.id !in state.told && it.id !in state.read }
        return if (fresh.isEmpty()) null else ClubAlert(owner, fresh)
    }

    /** Whether [alert]'s account is still the one signed in: its clubs aren't shown to the next person. */
    fun isCurrent(alert: ClubAlert): Boolean = (social.auth.session.value as? SessionState.SignedIn)?.userId == alert.owner

    /** [alert] was shown: its notices aren't told again. */
    fun told(alert: ClubAlert) {
        val state = store.load()
        // Remembered as seen too, or the store would forget they were told.
        store.save(state.copy(told = state.told + alert.notices.map { it.id }).remember(alert.notices, clock()))
    }

    private fun sinceKey(owner: String) = "notices.clubs.since.$owner"

    private companion object {
        /** How long a background run waits for the stored sign-in to be restored. */
        val SESSION_WAIT = 20.seconds
    }
}
