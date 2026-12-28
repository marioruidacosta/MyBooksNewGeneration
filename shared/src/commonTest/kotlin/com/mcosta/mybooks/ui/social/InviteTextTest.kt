package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.social.model.Person
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** The same cases as the website's `invite.test.tsx`. */
class InviteTextTest {
    private fun from(day: String?) = Person("rui", "rui", "Rui", null, fromMyLinkAt = day?.let { Instant.parse("${it}T23:00:00Z") })
    private fun since(day: String?) = friendSince(from(day), LocalDate(2026, 12, 28), TimeZone.UTC)

    @Test
    fun saysSinceWhenAFriendFromTheLinkForAWeek() {
        assertEquals("Friends since today, from your link", since("2026-12-28"))
        assertEquals("Friends since yesterday, from your link", since("2026-12-27"))
        assertEquals("Friends since 22 December, from your link", since("2026-12-22"))
        assertNull(since("2026-12-20"))
        assertNull(since(null))
    }

    @Test
    fun theLinkOpensThroughTheWebsitesStartPage() {
        assertEquals("https://marioruidacosta.github.io/MyBooksNewGeneration/app/?p=invite/k7Qm2vRtAb12", inviteUrl("k7Qm2vRtAb12"))
    }

    @Test
    fun theLastDayIsTheOneHere() =
        assertEquals("Works until 26 January.", worksUntil(Instant.parse("2027-01-26T12:00:00Z"), TimeZone.UTC))
}
