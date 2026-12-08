package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.model.Person
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class NoticeCenterTest {
    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }
    private var now = Instant.parse("2026-12-01T10:00:00Z")
    private val ulysses = Book(id = 3, title = "Ulysses", status = ReadingStatus.READING, currentPage = 120)
    private val ana = Person("ana", "ana", "Ana", null)
    private fun center(requests: List<Person> = emptyList()) = NoticeCenter(
        source = { NoticeInputs(listOf(ulysses), emptyList(), requests, emptyList(), emptyList(), "me", emptyMap(), emptyList()) },
        store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC },
    )

    @Test
    fun readStateAndReadingProgressSurviveAReload() = runTest {
        val first = center(listOf(ana))
        assertEquals(listOf("request:ana"), first.refresh().map { it.id })
        assertTrue(first.read.isEmpty())
        first.markRead(listOf("request:ana"))

        now += 16.days     // Ulysses' page hasn't moved since the first look
        val again = center(listOf(ana))
        val list = again.refresh()
        assertEquals(setOf("request:ana"), again.read)
        assertEquals("No progress on \"Ulysses\" for 16 days", list.first { it.kind == NoticeKind.STALLED }.text)
    }

    @Test
    fun signedOutTheSourceGivesOnlyTheLibrary() = runTest {
        val inputs = NoticeSource({ listOf(ulysses) }, social = null, favouriteAuthors = { emptyList() }, releases = null).load(now)
        assertEquals(listOf(ulysses), inputs.library)
        assertTrue(inputs.requests.isEmpty() && inputs.news.isEmpty() && inputs.friendsFeed.isEmpty() && inputs.suggestions.isEmpty())
        assertEquals(null, inputs.me)
    }
}
