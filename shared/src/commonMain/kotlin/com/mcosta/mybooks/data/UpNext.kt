package com.mcosta.mybooks.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val UP_NEXT_PLACES = 5

/** What the book page says when there is no place left. */
const val UP_NEXT_FULL = "Up next has five books already. Remove one first."

/**
 * The books to read next, chosen and ordered by hand, [UP_NEXT_PLACES] at most. Kept with the library and synced by the
 * ids the books sync under, one per line, as the website keeps them.
 */
class UpNext(
    private val prefs: Preferences?,
    /** The books in To read: the id each syncs under, and its id here. */
    private val waiting: Flow<Map<String, Long>>,
    /** Told (with the preference key) after each change; used by sync. Runs in [scope]. */
    private val onChanged: (suspend (key: String) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val ids = MutableStateFlow(parse(prefs?.get(KEY)))
    private val changing = Mutex()

    /** The chosen books still waiting in To read, in order: one that is started, moved or deleted frees its place. */
    val chosen: Flow<List<Long>> = combine(ids, waiting) { chosen, here -> places(chosen, here).map(here::getValue) }.distinctUntilChanged()

    /** Adds a book last; false when every place is taken. */
    suspend fun add(book: Long): Boolean = changing.withLock {
        val here = waiting.first()
        val now = places(ids.value, here)
        val id = here.entries.firstOrNull { it.value == book }?.key ?: return false
        when {
            id in now -> true
            now.size >= UP_NEXT_PLACES -> false
            else -> { save(now + id); true }
        }
    }

    suspend fun remove(book: Long) = change(book) { now, id -> now - id }

    /** Moves a book one place up (-1) or down (1), if there is one. */
    suspend fun move(book: Long, by: Int) = change(book) { now, id ->
        val from = now.indexOf(id)
        if (from < 0 || from + by !in now.indices) now else (now - id).toMutableList().apply { add(from + by, id) }
    }

    private suspend fun change(book: Long, next: (now: List<String>, id: String) -> List<String>) = changing.withLock {
        val here = waiting.first()
        val id = here.entries.firstOrNull { it.value == book }?.key ?: return@withLock
        save(next(places(ids.value, here), id))
    }

    private fun save(all: List<String>) {
        if (all == ids.value) return
        ids.value = all
        prefs?.set(KEY, all.joinToString("\n"))
        onChanged?.let { scope.launch { try { it(KEY) } catch (e: CancellationException) { throw e } catch (_: Exception) { /* sync is best effort */ } } }
    }

    /** The book [from] became [to] (it joined the cloud's copy at the first sign-in): it keeps the place. Not reported as a change. */
    fun bookMoved(from: String, to: String) {
        if (from in ids.value) pulled(ids.value.joinToString("\n") { if (it == from) to else it })
    }

    /** The value as kept and synced: one book per line, in order; null when none is chosen. */
    fun stored(): String? = ids.value.takeIf { it.isNotEmpty() }?.joinToString("\n")

    /** Reads the stored value again (once the library's preferences have loaded). */
    fun reload() {
        ids.value = parse(prefs?.get(KEY))
    }

    /** The value from another device (null: none chosen there): shown at once and kept, but not reported as a change. */
    fun pulled(value: String?) {
        ids.value = parse(value)
        prefs?.set(KEY, stored().orEmpty())
    }

    companion object {
        const val KEY = "home.upNext"

        private fun parse(value: String?): List<String> = value.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        private fun places(chosen: List<String>, here: Map<String, Long>) = chosen.filter { it in here }.take(UP_NEXT_PLACES)
    }
}
