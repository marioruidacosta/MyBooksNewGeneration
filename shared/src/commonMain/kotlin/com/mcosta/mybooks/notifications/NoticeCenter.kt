package com.mcosta.mybooks.notifications

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The bell's list and this device's memory of it; shared by the bell and the phone notifications. They read and save the
 * memory in one go on the main thread, so that none loses what another just noted.
 */
class NoticeCenter(
    private val source: suspend (now: Instant) -> NoticeInputs,
    val store: NoticeStore,
    private val clock: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    /** Where the list is made: off the main thread (the library is compared with a month of New in Portugal). */
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** Remakes the list from fresh inputs, recording first sightings and reading progress. */
    suspend fun refresh(): List<Notice> {
        val turn = ++asked
        val now = clock()
        val inputs = source(now)
        val before = store.load()
        val tracked = before.copy(progress = trackProgress(inputs.library, before.progress, now), later = trackLater(inputs.library, before.later))
        val all = withContext(dispatcher) { allNotices(inputs, tracked, now, zone()) }
        // As it is now: something may have been read, or told by the clubs' own check, while the list was made.
        val current = store.load()
        store.save(
            current.copy(progress = tracked.progress, later = trackLater(inputs.library, current.later))
                .remember(all, now).trimmed(now, all.map { it.id }.toSet()),
        )
        return shown(all, now).also {
            if (turn > answered) {
                answered = turn
                _list.value = it
            }
        }
    }

    /** The list as last made (null before the first), so the page opens with it while a fresh one loads. */
    val list: StateFlow<List<Notice>?> get() = _list
    private val _list = MutableStateFlow<List<Notice>?>(null)
    val last: List<Notice>? get() = _list.value

    /** Refreshes begun, and the latest of them that [list] shows: a slow one never replaces a newer one. */
    private var asked = 0
    private var answered = 0

    /** The account ended: its people and clubs aren't for whoever is next, nor is a list still being made. */
    fun forget() {
        answered = asked
        _list.value = null
    }

    val read: Set<String> get() = store.load().read

    /**
     * The new notices for the phone's notification bar: worth it ([Notice.phone]), their switch on, not read in the bell
     * and not told before. They are marked told (and saved) before they are returned. The first run only takes note of
     * what already is, so an update doesn't post a month of old likes. The book clubs have their own check ([ClubAlerts]).
     */
    suspend fun tellPhone(switches: NoticeSwitches): List<Notice> {
        val list = refresh()
        val state = store.load()
        val fresh = list.filter { it.phone && it.kind !in NoticeSwitches.Switch.CLUBS.kinds && switches.allows(it.kind) && it.id !in state.told && it.id !in state.read }
        store.save(state.copy(told = state.told + fresh.map { it.id }))
        if (!store.phoneStarted) {
            store.phoneStarted = true
            return emptyList()
        }
        return fresh
    }

    /** "Remind me later" on a lent book's notice: it goes now, and comes back after as many days again. */
    fun later(notice: Notice) {
        val id = notice.book?.id ?: return
        val state = store.load()
        store.save(state.copy(later = state.later + (id.toString() to clock())))
        drop(notice)
    }

    /** [notice] is dealt with: gone from the list at once, before the next [refresh] says so too. */
    fun drop(notice: Notice) {
        _list.update { list -> list?.filter { it.id != notice.id } }
    }

    fun markRead(ids: Collection<String>) {
        val state = store.load()
        store.save(state.copy(read = state.read + ids))
    }
}
