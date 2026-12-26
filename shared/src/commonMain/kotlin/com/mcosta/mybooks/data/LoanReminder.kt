package com.mcosta.mybooks.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** After how many days the bell asks about a lent book; null: never. Synced with the library, as the webapp's (same key and values). */
class LoanReminder(
    private val prefs: Preferences?,
    /** Told (with the preference key) after each change; used by sync. Runs in [scope]. */
    private val onChanged: (suspend (key: String) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _days = MutableStateFlow(parse(stored()))
    val days: StateFlow<Int?> = _days.asStateFlow()

    fun set(days: Int?) {
        if (days == _days.value && stored() != null) return
        _days.value = days
        prefs?.set(KEY, days?.toString() ?: NEVER)
        onChanged?.let { scope.launch { try { it(KEY) } catch (e: CancellationException) { throw e } catch (_: Exception) { /* sync is best effort */ } } }
    }

    /** The value as kept and synced; null while nothing was chosen. */
    fun stored(): String? = prefs?.get(KEY)?.takeIf { it.isNotEmpty() }

    /** Reads the stored value again (once the library's preferences have loaded). */
    fun reload() {
        _days.value = parse(stored())
    }

    /** The value from another device (null: removed there): kept, but not reported as a change. */
    fun pulled(value: String?) {
        prefs?.set(KEY, value.orEmpty())
        reload()
    }

    private fun parse(value: String?): Int? = if (value == NEVER) null else value?.toIntOrNull()?.takeIf { it in CHOICES } ?: DEFAULT_DAYS

    companion object {
        const val KEY = "loans.remindAfter"
        const val DEFAULT_DAYS = 30

        /** What Settings offers; null: never. */
        val CHOICES = listOf(30, 60, 90, null)
        private const val NEVER = "never"
    }
}
