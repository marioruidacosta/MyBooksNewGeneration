package com.mcosta.mybooks.ui.activity

import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.DatedChallenge
import com.mcosta.mybooks.domain.Pace
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ActivityCardsTest {
    private val today = LocalDate.parse("2026-11-03")
    private fun year(y: Int) = YearChallenge(ChallengeProgress(y, 10, 1), Pace.OnTrack)
    private fun dated(id: String, start: String, end: String) =
        DatedProgress(DatedChallenge(id, id, 5, LocalDate.parse(start), LocalDate.parse(end)), 1, Pace.OnTrack)

    @Test
    fun inviteFirstWhenNoGoalThisYear() {
        val past = year(2025)
        assertEquals(listOf(ActivityCard.Invite(2026), ActivityCard.Year(past)), activityCards(today, null, listOf(past), emptyList()))
    }

    @Test
    fun orderIsThisYearFutureOngoingUpcomingFinishedPast() {
        val now = year(2026)
        val a = dated("A", "2026-10-01", "2026-12-31")
        val b = dated("B", "2026-11-01", "2026-11-30")
        val c = dated("C", "2027-01-01", "2027-03-31")
        val d = dated("D", "2026-12-01", "2027-02-28")
        val e = dated("E", "2026-01-01", "2026-06-30")
        val f = dated("F", "2026-07-01", "2026-09-30")
        val cards = activityCards(today, now, listOf(year(2024), year(2027), year(2025)), listOf(a, b, c, d, e, f))
        assertEquals(
            listOf(
                ActivityCard.Year(now), ActivityCard.Year(year(2027)),
                ActivityCard.Dated(b), ActivityCard.Dated(a), ActivityCard.Dated(d), ActivityCard.Dated(c),
                ActivityCard.Dated(f), ActivityCard.Dated(e),
                ActivityCard.Year(year(2025)), ActivityCard.Year(year(2024)),
            ),
            cards,
        )
    }

    @Test
    fun onlyTheInviteWhenNothingElse() {
        assertEquals(listOf(ActivityCard.Invite(2026)), activityCards(today, null, emptyList(), emptyList()))
    }

    @Test
    fun aChallengeEndingTodayIsStillOngoing() {
        val endsToday = dated("T", "2026-10-01", "2026-11-03")
        val ended = dated("Y", "2026-10-01", "2026-11-02")
        assertEquals(
            listOf(ActivityCard.Invite(2026), ActivityCard.Dated(endsToday), ActivityCard.Dated(ended)),
            activityCards(today, null, emptyList(), listOf(ended, endsToday)),
        )
    }

    @Test
    fun aCardOpensItsOwnChallengeAndTheFocusSurvivesTheRoute() {
        val autumn = DatedChallenge("a b", "Autumn", 4, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-30"))
        assertEquals(null, ActivityCard.Invite(2026).focus(2026))
        assertEquals(null, ActivityCard.Year(YearChallenge(ChallengeProgress(2026, 30, 1), Pace.Behind(24))).focus(2026))
        assertEquals(ActivityFocus.Year(2025), ActivityCard.Year(YearChallenge(ChallengeProgress(2025, 1, 1), Pace.Complete)).focus(2026))
        assertEquals(ActivityFocus.Dated("a b"), ActivityCard.Dated(DatedProgress(autumn, 0, Pace.Upcoming)).focus(2026))
        for (f in listOf(ActivityFocus.Year(2025), ActivityFocus.Dated("a b"))) assertEquals(f, ActivityFocus.of(f.key()))
        assertEquals(null, ActivityFocus.of(null))
        assertEquals(null, ActivityFocus.of("year:soon"))
    }
}
