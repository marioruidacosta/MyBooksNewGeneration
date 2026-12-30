package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.releases.ReleasesClient
import com.mcosta.mybooks.data.releases.ReleasesRepository
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.FakeClubs
import com.mcosta.mybooks.social.FakeSocial
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.socialFailure
import com.mcosta.mybooks.testing.fixture
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.io.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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

    /** A book being read again, finished before this year: one book of the library, and a year to review. */
    @Test
    fun earlierReadingsCountForTheYearInReviewOnly() = runTest {
        val before = ulysses.copy(status = ReadingStatus.READ, dateRead = Instant.parse("2026-03-01T10:00:00Z").toEpochMilliseconds())
        val inputs = NoticeSource({ listOf(ulysses, before) }, social = null, favouriteAuthors = { emptyList() }, releases = null).load(now)
        assertEquals(listOf(ulysses), inputs.library)
        val found = allNotices(inputs, NoticeState(), Instant.parse("2026-12-26T10:00:00Z"), TimeZone.UTC)
        assertEquals(listOf(NoticeKind.YEAR_REVIEW), found.map { it.kind })
    }

    @Test
    fun newInPortugalIsReadForAnyLibrary() = runTest {
        var requests = 0
        var offline = false
        val engine = MockEngine { request ->
            requests++
            if (offline) throw IOException("no network")
            respond(fixture("releases_" + request.url.encodedPath.substringAfterLast('/')), HttpStatusCode.OK)
        }
        fun source(library: List<Book>) = NoticeSource(
            { library }, social = null, favouriteAuthors = { emptyList() },
            releases = ReleasesRepository(ReleasesClient(HttpClient(engine), "https://pages.test/releases/"), FakeFileSystem(), "/releases".toPath(), { now }),
        )
        assertTrue(source(emptyList()).load(now).releases.isEmpty())
        assertEquals(0, requests)
        assertEquals(setOf("2026-10"), source(listOf(ulysses)).load(now).releases.keys)
        offline = true
        val without = source(listOf(ulysses)).load(now)
        assertTrue(without.releases.isEmpty())
        assertEquals(listOf(ulysses), without.library)
    }

    private val feedEntry = FeedEntry(
        1, ana, ActivityKind.FINISHED, null, null, Instant.parse("2026-12-01T09:00:00Z"), FeedBook("b1", null, "Os Maias", "Eça", null), null, 0, false,
    )
    private fun tellCenter(requests: () -> List<Person>) = NoticeCenter(
        source = { NoticeInputs(listOf(ulysses), emptyList(), requests(), emptyList(), listOf(feedEntry), "me", emptyMap(), emptyList()) },
        store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC },
    )

    @Test
    fun thePhoneIsToldEachNoticeOnceWithItsSwitchOnAndNeverFriendsActivity() = runTest {
        var requests = listOf(ana)
        val switches = NoticeSwitches(prefs)
        assertTrue(tellCenter { requests }.tellPhone(switches).isEmpty())     // the first run only takes note of what already is
        requests = listOf(ana, Person("rui", "rui", "Rui", null))
        assertEquals(listOf("request:rui"), tellCenter { requests }.tellPhone(switches).map { it.id })
        assertTrue(tellCenter { requests }.tellPhone(switches).isEmpty())     // told once

        now += 16.days
        switches.set(NoticeSwitches.Switch.STALLED, false)
        assertTrue(tellCenter { requests }.tellPhone(switches).none { it.kind == NoticeKind.STALLED })
        switches.set(NoticeSwitches.Switch.STALLED, true)
        val told = tellCenter { requests }.tellPhone(switches)
        assertEquals(listOf(NoticeKind.STALLED), told.map { it.kind })
        assertTrue(told.none { it.kind == NoticeKind.FRIENDS_ACTIVITY })
    }

    /** The same cases as the webapp's notices.test.ts. */
    private val lent = Book(id = 7, title = "Dune", lentTo = "Ana", lentOn = Instant.parse("2026-10-20T09:00:00Z").toEpochMilliseconds())
    private fun lendCenter(book: () -> Book, days: () -> Int? = { 30 }) = NoticeCenter(
        source = {
            NoticeInputs(listOf(book()), emptyList(), emptyList(), emptyList(), emptyList(), "me", emptyMap(), emptyList(), lentDays = days())
        },
        store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC },
    )

    @Test
    fun aBookLentLongAgoIsSaidWhenFirstSeenAndAWeekLongOnly() = runTest {
        now = Instant.parse("2026-11-18T10:00:00Z")
        val c = lendCenter({ lent })
        assertTrue(c.refresh().isEmpty())                  // 29 days
        now += 13.days
        val n = c.refresh().single()
        assertEquals("Ana has had \"Dune\" for 42 days", n.text)
        assertEquals(NoticeKind.LENT, n.kind)
        assertEquals(now, n.at)
        assertEquals(NoticeTarget.Book(7), n.target)
        now += 8.days
        assertTrue(c.refresh().isEmpty())
        now += 60.days
        assertTrue(c.refresh().isEmpty())                  // said once, unless asked for again
    }

    @Test
    fun remindMeLaterWaitsAsLongAgain() = runTest {
        val c = lendCenter({ lent })
        val first = c.refresh().single()
        c.later(first)
        assertTrue(c.last!!.isEmpty())
        assertTrue(c.refresh().isEmpty())
        now += 29.days
        assertTrue(c.refresh().isEmpty())
        now += 1.days
        val again = lendCenter({ lent }).refresh().single()   // kept on the device
        assertEquals("Ana has had \"Dune\" for 72 days", again.text)
        assertTrue(again.id != first.id && again.id !in c.read)
    }

    @Test
    fun lentAgainCountsFromTheNewDay() = runTest {
        var book = lent
        val c = lendCenter({ book })
        c.later(c.refresh().single())
        book = lent.copy(lentTo = null, lentOn = null)
        assertTrue(c.refresh().isEmpty())
        assertTrue(NoticeStore(prefs).load().later.isEmpty())
        book = lent.copy(lentTo = "Rui", lentOn = now.toEpochMilliseconds())
        now += 30.days
        assertEquals("Rui has had \"Dune\" for 30 days", c.refresh().single().text)
    }

    @Test
    fun neverOrNoDayMakesNoReminder() = runTest {
        assertTrue(lendCenter({ lent }, { null }).refresh().isEmpty())
        assertTrue(lendCenter({ lent }, { 60 }).refresh().isEmpty())
        assertTrue(lendCenter({ lent.copy(lentOn = null) }).refresh().isEmpty())
    }

    @Test
    fun thePhoneIsToldOfALentBook() = runTest {
        var days: Int? = null
        val c = lendCenter({ lent }, { days })
        c.tellPhone(NoticeSwitches(prefs))
        days = 30
        assertEquals(listOf(NoticeKind.LENT), c.tellPhone(NoticeSwitches(prefs)).map { it.kind })
        assertTrue(c.tellPhone(NoticeSwitches(prefs)).isEmpty())
    }

    // ---- book clubs ----

    private val clubs = FakeClubs(Club(3, "Tuesday", false, emptyList()))
    private fun news(book: Long, at: Instant = now) =
        ClubNews(ClubNews.Kind.SUGGESTED, 3, "Tuesday", "Rui", null, book, CoverBook("Solaris", "", null), at)

    @Test
    fun theNewsOfMyClubsComesFromTheLastWeek() = runTest {
        clubs.news = listOf(news(6))
        val social = FakeSocial().apply { signInAs(addUser("ana")) }.servicesWith(clubs)
        suspend fun load() = NoticeSource({ emptyList() }, social, favouriteAuthors = { emptyList() }, releases = null).load(now)
        assertEquals(clubs.news, load().clubNews)
        assertEquals(listOf("news 2026-11-24T10:00:00Z"), clubs.calls)
        clubs.on["news"] = { socialFailure(SocialException.Kind.OFFLINE) }
        assertTrue(load().clubNews.isEmpty())
    }

    /** They have a check of their own, every 15 minutes; the daily one would say the same again. */
    @Test
    fun theDailyCheckLeavesTheClubsAlone() = runTest {
        var clubNews = emptyList<ClubNews>()
        val c = NoticeCenter(
            source = { NoticeInputs(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "me", emptyMap(), emptyList(), clubNews = clubNews) },
            store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC },
        )
        c.tellPhone(NoticeSwitches(prefs))
        clubNews = listOf(news(6))
        assertTrue(c.tellPhone(NoticeSwitches(prefs)).isEmpty())
        assertTrue(NoticeStore(prefs).load().told.isEmpty())
        assertEquals(listOf("club-suggested:6"), c.last?.map { it.id })
    }

    /** The checks run beside each other: what one told or read while the list was made must stay so. */
    @Test
    fun whatIsToldWhileTheListIsMadeStaysTold() = runTest {
        val store = NoticeStore(prefs)
        val c = NoticeCenter(
            source = {
                store.save(store.load().copy(firstSeen = mapOf("club-suggested:6" to now), told = setOf("club-suggested:6"), read = setOf("club-suggested:6")))
                NoticeInputs(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "me", emptyMap(), emptyList())
            },
            store = store, clock = { now }, zone = { TimeZone.UTC },
        )
        c.refresh()
        assertEquals(setOf("club-suggested:6"), store.load().told)
        assertEquals(setOf("club-suggested:6"), store.load().read)
    }

    private fun held(gates: List<CompletableDeferred<List<Person>>>): NoticeCenter {
        var asked = 0
        return NoticeCenter(
            source = { NoticeInputs(emptyList(), emptyList(), gates[asked++].await(), emptyList(), emptyList(), "me", emptyMap(), emptyList()) },
            store = NoticeStore(prefs), clock = { now }, zone = { TimeZone.UTC }, dispatcher = Dispatchers.Unconfined,
        )
    }

    /** Someone else's clubs and friends must not stay on screen, nor come from a list still being made. */
    @Test
    fun nothingOfAnAccountStaysAfterIt() = runTest(UnconfinedTestDispatcher()) {
        val gates = List(2) { CompletableDeferred<List<Person>>() }
        val c = held(gates)
        gates[0].complete(listOf(ana))
        c.refresh()
        assertEquals(listOf("request:ana"), c.last?.map { it.id })
        val late = launch { c.refresh() }
        c.forget()
        assertNull(c.last)
        gates[1].complete(listOf(ana))
        late.join()
        assertNull(c.last)
    }

    @Test
    fun aSlowListDoesNotReplaceANewerOne() = runTest(UnconfinedTestDispatcher()) {
        val gates = List(2) { CompletableDeferred<List<Person>>() }
        val c = held(gates)
        val slow = launch { c.refresh() }
        val fast = launch { c.refresh() }
        gates[1].complete(emptyList())
        fast.join()
        gates[0].complete(listOf(ana))
        slow.join()
        assertEquals(emptyList(), c.last)
    }
}
