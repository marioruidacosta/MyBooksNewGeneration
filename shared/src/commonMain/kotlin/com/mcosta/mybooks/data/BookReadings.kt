package com.mcosta.mybooks.data

import com.mcosta.mybooks.domain.Reading
import com.mcosta.mybooks.domain.latestFirst
import com.mcosta.mybooks.domain.parseReadings
import com.mcosta.mybooks.domain.stored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The key of a book's earlier readings: `readings.<the id the book syncs under>`. */
const val READINGS_PREFIX = "readings."

/**
 * The readings of each book before the one the book itself holds, one synced preference per book (as bookcases): two
 * devices changing different books can't overwrite each other; for the same one, the newest change wins.
 */
class BookReadings(
    private val prefs: Preferences,
    /** Every key in [prefs]. */
    private val storedKeys: () -> Collection<String>,
    /** Told (with the key) after a change made on this device; used by sync. */
    private val onChanged: suspend (String) -> Unit,
    /** Writes a value to disk now, before it is queued. */
    private val persist: suspend (key: String, value: String) -> Unit = { _, _ -> },
) {
    private val _all = MutableStateFlow(read())

    /** By the id each book syncs under, latest first; books without earlier readings aren't in it. */
    val all: StateFlow<Map<String, List<Reading>>> = _all.asStateFlow()

    /** The keys that sync, those of books that have none left included: that reaches the other devices too. */
    val keys: List<String> get() = storedKeys().filter { it.startsWith(READINGS_PREFIX) }

    /** The value as uploaded; null when the book has none left. */
    fun value(key: String): String? = prefs.get(key)?.ifEmpty { null }

    fun of(book: String): List<Reading> = _all.value[book].orEmpty()

    private fun read(): Map<String, List<Reading>> =
        keys.associate { it.removePrefix(READINGS_PREFIX) to parseReadings(prefs.get(it)).latestFirst() }.filterValues { it.isNotEmpty() }

    /** Reads the stored values again; call once the preferences are loaded. */
    fun reload() {
        _all.value = read()
    }

    /** A value from another device (null: none left there). Not reported as a change, or it would be pushed back. */
    fun pulled(key: String, value: String?) {
        prefs.set(key, value.orEmpty())
        reload()
    }

    suspend fun set(book: String, readings: List<Reading>) {
        val ordered = readings.latestFirst()
        if (ordered == of(book)) return
        val key = READINGS_PREFIX + book
        prefs.set(key, ordered.stored())
        persist(key, ordered.stored())
        reload()
        onChanged(key)
    }

    /** The book [from] became [to] (it joined the cloud's copy at the first sign-in): both have been read. Not reported as a change. */
    fun bookMoved(from: String, to: String) {
        val moved = of(from).ifEmpty { return }
        prefs.set(READINGS_PREFIX + from, "")
        pulled(READINGS_PREFIX + to, (of(to) + moved).distinct().latestFirst().stored())
    }
}
