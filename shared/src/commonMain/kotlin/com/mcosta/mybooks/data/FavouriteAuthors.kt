package com.mcosta.mybooks.data

import com.mcosta.mybooks.domain.authorKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The authors whose new books the bell tells about. Synced with the library, as the webapp's (same key and format). */
class FavouriteAuthors(
    private val prefs: Preferences?,
    /** Told (with the preference key) after each change; used by sync. Runs in [scope]. */
    private val onChanged: (suspend (key: String) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _names = MutableStateFlow(parse(prefs?.get(KEY)))
    val names: StateFlow<List<String>> = _names.asStateFlow()

    /** Adds [name] (trimmed) unless it is blank or already there, whatever its order or accents. */
    fun add(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || _names.value.any { authorKey(it) == authorKey(clean) }) return
        save(_names.value + clean)
    }

    fun remove(name: String) {
        save(_names.value.filterNot { authorKey(it) == authorKey(name) })
    }

    private fun save(all: List<String>) {
        if (all == _names.value) return
        _names.value = all
        prefs?.set(KEY, stored())
        onChanged?.let { scope.launch { try { it(KEY) } catch (e: CancellationException) { throw e } catch (_: Exception) { /* sync is best effort */ } } }
    }

    /** The value as kept and synced: one name per line, in the order added. */
    fun stored(): String = _names.value.joinToString("\n")

    /** Reads the stored value again (once the library's preferences have loaded). */
    fun reload() {
        _names.value = parse(prefs?.get(KEY))
    }

    /** The value from another device (null: removed there): shown at once and kept, but not reported as a change. */
    fun pulled(value: String?) {
        _names.value = parse(value)
        prefs?.set(KEY, stored())
    }

    companion object {
        /** The preference's key, also its id in sync. */
        const val KEY = "authors.favourites"

        private fun parse(value: String?): List<String> = value?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    }
}
