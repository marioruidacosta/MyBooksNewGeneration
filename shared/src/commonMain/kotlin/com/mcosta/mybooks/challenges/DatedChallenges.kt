package com.mcosta.mybooks.challenges

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.domain.parseDatedChallenge
import com.mcosta.mybooks.domain.stored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The key of a challenge with dates: `challenge.<uuid>`. */
const val CHALLENGE_PREFIX = "challenge."

/** What a removed challenge's key holds: it stays listed, so that the removal reaches the other devices. */
private const val REMOVED = ""

/**
 * This library's challenges with dates, one synced preference each (as bookcases): two devices changing different
 * challenges can't overwrite each other; for the same one, the newest change wins.
 */
class DatedChallenges(
    private val prefs: Preferences,
    /** Every key in [prefs]. */
    private val storedKeys: () -> Collection<String>,
    /** Told (with the key) after a change made on this device; used by sync. */
    private val onChanged: suspend (String) -> Unit,
    /** Writes a value to disk now, before it is queued. */
    private val persist: suspend (key: String, value: String) -> Unit = { _, _ -> },
) {
    private val _challenges = MutableStateFlow(read())

    /** Ending last first. */
    val challenges: StateFlow<List<DatedChallenge>> = _challenges.asStateFlow()

    /** The keys that sync, removed ones included. */
    val keys: List<String> get() = storedKeys().filter { it.startsWith(CHALLENGE_PREFIX) }

    /** The value as uploaded; null when the challenge was removed. */
    fun value(key: String): String? = prefs.get(key)?.takeIf { it != REMOVED }

    private fun read(): List<DatedChallenge> =
        keys.mapNotNull { key -> value(key)?.let { parseDatedChallenge(key.removePrefix(CHALLENGE_PREFIX), it) } }
            .sortedWith(compareByDescending<DatedChallenge> { it.end }.thenBy { it.start })

    /** Reads the stored challenges again; call once the preferences are loaded. */
    fun reload() {
        _challenges.value = read()
    }

    /** A value from another device (null: removed there). Not reported as a change, or it would be pushed back. */
    fun pulled(key: String, value: String?) {
        prefs.set(key, value ?: REMOVED)
        reload()
    }

    suspend fun save(challenge: DatedChallenge) = record(CHALLENGE_PREFIX + challenge.id, challenge.stored())

    suspend fun remove(id: String) = record(CHALLENGE_PREFIX + id, REMOVED)

    private suspend fun record(key: String, value: String) {
        prefs.set(key, value)
        persist(key, value)
        reload()
        onChanged(key)
    }
}
