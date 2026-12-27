package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.library.MemoryPreferences
import com.mcosta.mybooks.social.FakeClubs
import com.mcosta.mybooks.social.FakeSocial
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.socialFailure
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The check for the clubs' news while the app is closed. */
class ClubAlertsTest {
    private val fake = FakeSocial()
    private val ana = fake.addUser("ana")
    private val rui = fake.addUser("rui")
    private val clubs = FakeClubs(Club(3, "Tuesday", false, emptyList()))
    private val prefs = MemoryPreferences()
    private val store = NoticeStore(prefs)
    private val switches = NoticeSwitches(prefs)
    private var now = Instant.parse("2026-12-27T10:00:00Z")
    private val alerts = ClubAlerts(fake.servicesWith(clubs), store, switches, prefs) { now }

    private fun suggested(book: Long, at: Instant = now) =
        ClubNews(ClubNews.Kind.SUGGESTED, 3, "Tuesday", "Rui", null, book, CoverBook("Solaris", "", null), at)

    /** What the worker does; returns the ids it told. */
    private suspend fun tell(): List<String> {
        val alert = alerts.check() ?: return emptyList()
        alerts.told(alert)
        return alert.notices.map { it.id }
    }

    /** Signed in, with the first check behind them. */
    private suspend fun started() {
        fake.signInAs(ana)
        tell()
        now += 1.hours
    }

    @Test
    fun theFirstCheckOnlyTakesNote() = runTest {
        fake.signInAs(ana)
        clubs.news = listOf(suggested(6, now - 1.days))
        assertEquals(emptyList(), tell())
        now += 1.hours
        assertEquals(emptyList(), tell())
    }

    @Test
    fun tellsEachThingOnce() = runTest {
        started()
        clubs.news = listOf(suggested(6))
        assertEquals(listOf("club-suggested:6"), tell())
        clubs.news += suggested(7)
        assertEquals(listOf("club-suggested:7"), tell())
        assertEquals(emptyList(), tell())
        // The bell remakes its list meanwhile, without forgetting what was told.
        now += 2.days
        store.save(store.load().trimmed(now))
        assertEquals(emptyList(), tell())
        assertTrue("news ${now - KEEP_DAYS.days}" in clubs.calls)
    }

    @Test
    fun leavesOutWhatWasReadInTheBell() = runTest {
        started()
        clubs.news = listOf(suggested(6), suggested(7))
        store.save(store.load().copy(read = setOf("club-suggested:6")))
        assertEquals(listOf("club-suggested:7"), tell())
    }

    @Test
    fun whatCouldNotBeAskedIsAskedAgain() = runTest {
        started()
        clubs.news = listOf(suggested(6))
        clubs.on["news"] = { socialFailure(SocialException.Kind.OFFLINE) }
        assertFailsWith<SocialException> { alerts.check() }
        clubs.on.clear()
        assertEquals(listOf("club-suggested:6"), tell())
    }

    /** The times are the server's: a phone whose clock is ahead misses nothing. */
    @Test
    fun aWrongClockMissesNothing() = runTest {
        val serverNow = now
        now += 1.hours
        started()
        clubs.news = listOf(suggested(6, serverNow + 1.hours / 4))
        assertEquals(listOf("club-suggested:6"), tell())
    }

    /** Signed in again after weeks away: the news of the time between isn't told. */
    @Test
    fun startsAgainWithEachSignIn() = runTest {
        started()
        fake.services.auth.signOut()
        alerts.ended()
        fake.signInAs(ana)
        clubs.news = listOf(suggested(6))
        assertEquals(emptyList(), tell())
        clubs.news += suggested(7)
        assertEquals(listOf("club-suggested:7"), tell())
    }

    /** Turned on again, it tells what happens after its next check. */
    @Test
    fun turnedOffItAsksNothingAndKeepsNothingForLater() = runTest {
        started()
        switches.set(NoticeSwitches.Switch.CLUBS, false)
        clubs.calls.clear()
        clubs.news = listOf(suggested(6))
        now += 1.hours
        assertEquals(emptyList(), tell())
        assertEquals(emptyList(), clubs.calls)
        switches.set(NoticeSwitches.Switch.CLUBS, true)
        assertEquals(emptyList(), tell())
        now += 1.hours
        clubs.news += suggested(7)
        assertEquals(listOf("club-suggested:7"), tell())
    }

    @Test
    fun checksOnlyForWhoIsSignedIn() = runTest {
        assertNull(alerts.check())
        assertEquals(emptyList(), clubs.calls)
        assertFalse(alerts.signedIn.first())
        started()
        assertTrue(alerts.signedIn.first())
        clubs.news = listOf(suggested(6))
        val alert = alerts.check()!!
        assertTrue(alerts.isCurrent(alert))
        // Another account: its own first check, and nothing of the one before.
        fake.signInAs(rui)
        assertFalse(alerts.isCurrent(alert))
        assertEquals(emptyList(), tell())
    }

    @Test
    fun aStartingAppWaitsForTheSignInButNotForEver() = runTest {
        fake.loading()
        assertNull(alerts.check())
        assertEquals(emptyList(), clubs.calls)
    }
}
