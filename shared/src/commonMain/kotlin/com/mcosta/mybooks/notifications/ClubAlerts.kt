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
 * read in the bell. The first check after signing in, or after the switch is turned on, only takes note of what there
 * is, so nobody is told a week of old news.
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
        if (!switches.isOn(NoticeSwitches.Switch.CLUBS)) {
            ended()
            return null
        }
        val notices = clubNotices(clubs.news(clock() - KEEP_DAYS.days))
        if (prefs?.get(STARTED) != owner) {
            // Signed out while this ran: the next sign-in starts again.
            if (current != owner) return null
            told(notices)
            prefs?.set(STARTED, owner)
            return null
        }
        val state = store.load()
        val fresh = notices.filter { it.id !in state.told && it.id !in state.read }
        return if (fresh.isEmpty()) null else ClubAlert(owner, fresh)
    }

    /** Nobody is signed in any more: the next check is a first one. */
    fun ended() {
        prefs?.set(STARTED, "")
    }

    private val current: String? get() = (social.auth.session.value as? SessionState.SignedIn)?.userId

    /** Whether [alert]'s account is still the one signed in: its clubs aren't shown to the next person. */
    fun isCurrent(alert: ClubAlert): Boolean = current == alert.owner

    /** [alert] was shown: its notices aren't told again. */
    fun told(alert: ClubAlert) = told(alert.notices)

    private fun told(notices: List<Notice>) {
        val state = store.load()
        // Remembered as seen too, or the store would forget they were told.
        store.save(state.copy(told = state.told + notices.map { it.id }).remember(notices, clock()))
    }

    private companion object {
        /** The account whose first check is done. */
        const val STARTED = "notices.clubs.started"

        /** How long a background run waits for the stored sign-in to be restored. */
        val SESSION_WAIT = 20.seconds
    }
}
