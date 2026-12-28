package com.mcosta.mybooks.social

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.social.model.SessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How long this device's session lasts with no use. */
const val SESSION_IDLE_LIMIT_MS: Long = 90L * 24 * 60 * 60 * 1000

private const val LAST_USED = "session.last-used"
private const val EXPIRED = "session.expired"
private const val AWAY = "session.away"

/** Coming back after this long without use, home asks about the book that was being read. */
const val AWAY_MS: Long = 14L * 24 * 60 * 60 * 1000

/**
 * Each device keeps its own session for as long as it is used. After [SESSION_IDLE_LIMIT_MS] without use the session
 * ends here and on the server, and the library stays on the phone for the next sign-in.
 *
 * Only opening the app counts as use. Background work doesn't, although it keeps the token fresh: that is why the check
 * also runs at every process start and in the background check, so a phone left in a drawer doesn't stay signed in.
 */
class IdleSession(
    private val settings: Preferences?,
    private val session: StateFlow<SessionState>,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    /** Waits until the active library is open: the session can't be ended before that. */
    private val whenReady: suspend () -> Unit = {},
    /**
     * Whether the server can be reached now. Offline the session is never ended: the sign-in screen that follows needs a
     * network for its code, so an idle session ends at the first moment the phone is online instead.
     */
    private val online: () -> Boolean = { true },
    /** Ends the session on the server (or, offline, here) and hides the account's library. */
    private val end: suspend () -> Unit,
) {
    private val checking = Mutex()
    private val _expired = MutableStateFlow(settings?.get(EXPIRED) == "1")

    /** The session ended for lack of use, and the user hasn't been told yet. */
    val expired: StateFlow<Boolean> = _expired.asStateFlow()

    private val _away = MutableStateFlow(settings?.get(AWAY) == "1")

    /** The app was opened after a break of [AWAY_MS] or more, and home's question about it isn't answered yet. */
    val away: StateFlow<Boolean> = _away.asStateFlow()

    /** Home's question was answered, or there was nothing to ask. */
    fun answered() = setAway(false)

    private fun setAway(away: Boolean) {
        settings?.set(AWAY, if (away) "1" else "0")
        _away.value = away
    }

    private fun markUsed() {
        val now = clock()
        val last = settings?.get(LAST_USED)?.toLongOrNull()
        settings?.set(LAST_USED, now.toString())
        if (last != null && now - last >= AWAY_MS) setAway(true)
    }

    /** Never true without a recorded use (a session from before this version starts counting now) or with a clock moved back. */
    private fun isIdle(): Boolean {
        val last = settings?.get(LAST_USED)?.toLongOrNull() ?: return false
        val now = clock()
        return last <= now && now - last > SESSION_IDLE_LIMIT_MS
    }

    /** Ends the session if it has gone unused too long; true when it did. A failure is tried again next time. */
    suspend fun endIfIdle(): Boolean = checking.withLock {
        whenReady()
        if (session.first { it != SessionState.Loading } !is SessionState.SignedIn || !isIdle()) return@withLock false
        if (!online()) return@withLock false
        try {
            end()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withLock false
        }
        settings?.set(EXPIRED, "1")
        _expired.value = true
        true
    }

    /**
     * The app came to the front: too late ends the session, otherwise this counts as use. Past the limit but not ended
     * (offline, or the sign-out failed), it doesn't count, so the next check still ends it.
     */
    fun opened() {
        scope.launch { if (!endIfIdle() && !isIdle()) markUsed() }
    }

    /** The app went to the back. Past the limit this must not count, or coming back would look recent. */
    fun left() {
        if (!isIdle()) markUsed()
    }

    /** A code is about to be verified: the new session must not be judged by the old one's last use. */
    fun signingIn() {
        markUsed()
        dismissExpired()
    }

    fun dismissExpired() {
        settings?.set(EXPIRED, "0")
        _expired.value = false
    }
}
