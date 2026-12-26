package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.Preferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** This device's [NoticeState], kept as JSON in [Preferences] (lost with them: then every notice is new again). */
class NoticeStore(private val prefs: Preferences?) {
    @Serializable
    private class Stored(
        val firstSeen: Map<String, Long> = emptyMap(),
        val read: List<String> = emptyList(),
        val progress: Map<String, Seen> = emptyMap(),
        val told: List<String> = emptyList(),
        val later: Map<String, Long> = emptyMap(),
    )

    @Serializable
    private class Seen(val value: String, val since: Long)

    private var memory = NoticeState()

    fun load(): NoticeState {
        val text = prefs?.get(KEY) ?: return memory
        val s = runCatching { json.decodeFromString<Stored>(text) }.getOrNull() ?: return NoticeState()
        return NoticeState(
            firstSeen = s.firstSeen.mapValues { Instant.fromEpochMilliseconds(it.value) },
            read = s.read.toSet(),
            progress = s.progress.mapValues { ProgressSeen(it.value.value, Instant.fromEpochMilliseconds(it.value.since)) },
            told = s.told.toSet(),
            later = s.later.mapValues { Instant.fromEpochMilliseconds(it.value) },
        )
    }

    fun save(state: NoticeState) {
        memory = state
        val p = prefs ?: return
        p.set(KEY, json.encodeToString(Stored(
            firstSeen = state.firstSeen.mapValues { it.value.toEpochMilliseconds() },
            read = state.read.toList(),
            progress = state.progress.mapValues { Seen(it.value.value, it.value.since.toEpochMilliseconds()) },
            told = state.told.toList(),
            later = state.later.mapValues { it.value.toEpochMilliseconds() },
        )))
    }

    /** Whether the bell was ever opened here (the first opening asks for permission to notify). */
    var opened: Boolean
        get() = prefs?.get(OPENED) == "true"
        set(value) { prefs?.set(OPENED, value.toString()) }

    /** Whether the phone's notifications ran here before (the first run tells nothing). */
    var phoneStarted: Boolean
        get() = prefs?.get(PHONE_STARTED) == "true"
        set(value) { prefs?.set(PHONE_STARTED, value.toString()) }

    private companion object {
        const val KEY = "notices.state"
        const val OPENED = "notices.opened"
        const val PHONE_STARTED = "notices.phone.started"
        val json = Json { ignoreUnknownKeys = true }
    }
}
