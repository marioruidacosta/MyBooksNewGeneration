package com.mcosta.mybooks.notifications

import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/** The bell's list and this device's memory of it; shared by the bell and the daily phone notifications. */
class NoticeCenter(
    private val source: suspend (now: Instant) -> NoticeInputs,
    val store: NoticeStore,
    private val clock: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    /** Remakes the list from fresh inputs, recording first sightings and reading progress. */
    suspend fun refresh(): List<Notice> {
        val now = clock()
        val inputs = source(now)
        val before = store.load()
        val tracked = before.copy(progress = trackProgress(inputs.library, before.progress, now))
        val all = allNotices(inputs, tracked, now, zone())
        store.save(tracked.remember(all, now).trimmed(now, all.map { it.id }.toSet()))
        return shown(all, now)
    }

    val read: Set<String> get() = store.load().read

    fun markRead(ids: Collection<String>) {
        val state = store.load()
        store.save(state.copy(read = state.read + ids))
    }
}
