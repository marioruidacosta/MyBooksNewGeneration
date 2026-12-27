package com.mcosta.mybooks.social

import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind.FINISHED
import com.mcosta.mybooks.social.model.ProgressKind.HIDDEN
import com.mcosta.mybooks.social.model.ProgressKind.NOT_STARTED
import com.mcosta.mybooks.social.model.ProgressKind.READING
import com.mcosta.mybooks.social.model.ProgressKind.STOPPED
import com.mcosta.mybooks.social.model.ProgressKind.UNOPENED
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The same cases, with the same texts, as the website's `clubs/text.test.ts`. */
class ClubTextTest {
    private fun member(id: String, organiser: Boolean = false, joined: Boolean = true) =
        ClubMember(Person(id, id, id.replaceFirstChar { it.uppercase() }, null), joined, organiser)

    private fun club(members: List<ClubMember>, organiser: Boolean) = Club(1, "Tuesday", organiser, members)

    @Test
    fun namesMyCopyOnlyWhenItsTitleIsAnotherOne() {
        assertEquals("Your copy: Dune: Part One", copyText("Dune", "Dune: Part One"))
        assertEquals(null, copyText("Os Lusíadas", " os lusiadas "))
        assertEquals(null, copyText("Dune", null))
    }

    @Test
    fun progressReads() {
        val texts = mapOf(
            ClubProgress(READING, 47) to "47%",
            ClubProgress(READING, 0) to "0%",
            ClubProgress(READING) to "Reading",
            ClubProgress(NOT_STARTED) to "Not started",
            ClubProgress(FINISHED, 100) to "Finished",
            ClubProgress(STOPPED, 40) to "Stopped at 40%",
            ClubProgress(STOPPED) to "Stopped",
            ClubProgress(UNOPENED) to "Not opened yet",
            ClubProgress(HIDDEN) to "Not shown",
        )
        texts.forEach { (progress, text) -> assertEquals(text, progressText(progress)) }
    }

    @Test
    fun theFinishDateHasTheYearOnlyWhenItIsFarAway() {
        val today = LocalDate(2026, 12, 26)
        assertEquals("Finish by 31 January", finishText(LocalDate(2027, 1, 31), LocalDate(2027, 1, 1)))
        // Next January is close enough to need no year.
        assertEquals("Finish by 31 January", finishText(LocalDate(2027, 1, 31), today))
        assertEquals("Finish by 26 June", finishText(LocalDate(2027, 6, 26), today))
        assertEquals("Finish by 26 July 2027", finishText(LocalDate(2027, 7, 26), today))
        assertEquals("Finish by 1 March 2027", finishText(LocalDate(2027, 3, 1), LocalDate(2027, 12, 31)))
        assertEquals("31 January 2027", longDate(LocalDate(2027, 1, 31)))
    }

    @Test
    fun countsTheDaysToTheFinishDate() {
        val today = LocalDate(2026, 12, 26)
        assertEquals("36 days left", daysLeftText(LocalDate(2027, 1, 31), today))
        assertEquals("1 day left", daysLeftText(LocalDate(2026, 12, 27), today))
        assertEquals("Today", daysLeftText(today, today))
        assertEquals("1 day ago", daysLeftText(LocalDate(2026, 12, 25), today))
        assertEquals("30 days ago", daysLeftText(LocalDate(2026, 11, 26), today))
    }

    /** The day and the month are the ones it was here, whatever the server's clock said. */
    @Test
    fun saysWhenAReadingStartedAndInWhichMonthItEnded() {
        val today = LocalDate(2026, 12, 26)
        val auckland = TimeZone.of("Pacific/Auckland")
        assertEquals("Started 20 December", startedText(Instant.parse("2026-12-19T11:05:00Z"), today, auckland))
        assertEquals("Started 19 December", startedText(Instant.parse("2026-12-19T11:05:00Z"), today, TimeZone.UTC))
        assertEquals("Started 20 December 2025", startedText(Instant.parse("2025-12-20T10:00:00Z"), today, TimeZone.UTC))
        assertEquals("Nov 2026", monthText(Instant.parse("2026-11-30T23:00:00Z"), TimeZone.UTC))
        assertEquals("Dec 2026", monthText(Instant.parse("2026-11-30T23:00:00Z"), auckland))
    }

    @Test
    fun saysWhatABookIsToTheClub() {
        val today = LocalDate(2026, 12, 27)
        assertEquals("The club is reading it until 31 January", clubReadsText(LocalDate(2027, 1, 31), today))
        assertEquals("The club is reading it until 27 December", clubReadsText(today, today))
        // The day is only shown: nothing happens when it passes.
        assertEquals("The club is reading it", clubReadsText(LocalDate(2026, 12, 26), today))
        assertEquals("The club is reading it", clubReadsText(null, today))
        assertEquals("Read together in Nov 2026", togetherText(Instant.parse("2026-11-15T12:00:00Z")))
        assertEquals("Suggested by Ana", suggestedText(member("ana").person, "me"))
        assertEquals("Suggested by you", suggestedText(member("me").person, "me"))
    }

    @Test
    fun countsMyVoteWithTheOthers() {
        val s = ClubSuggestion(1, FeedBook("", null, "Stoner", "", null), null, likes = 3, dislikes = 1)
        assertEquals(s.copy(likes = 4, myVote = true), s.withVote(true))
        assertEquals(s.copy(likes = 2, dislikes = 2, myVote = false), s.copy(myVote = true).withVote(false))
        assertEquals(s.copy(dislikes = 0), s.copy(myVote = false).withVote(null))
        assertEquals(s.copy(myVote = true), s.copy(myVote = true).withVote(true))
    }

    @Test
    fun namesTheBooksOfAClub() {
        assertEquals("No book being read now", booksText(emptyList()))
        assertEquals("Stoner, Emma", booksText(listOf("Stoner", "Emma")))
        assertEquals(null, goesOnText(emptyList()))
        assertEquals("The club goes on reading Stoner too.", goesOnText(listOf("Stoner")))
        assertEquals("The club goes on reading Stoner and Emma too.", goesOnText(listOf("Stoner", "Emma")))
        assertEquals("The club goes on reading Stoner, Emma and 2 others too.", goesOnText(listOf("Stoner", "Emma", "Dune", "Solaris")))
    }

    @Test
    fun saysWhoHasNotStarted() {
        assertEquals(null, notStartedText(emptyList(), 3))
        assertEquals("You haven't started.", notStartedText(listOf("You"), 3))
        assertEquals("Ana hasn't started.", notStartedText(listOf("Ana"), 3))
        assertEquals("You and Ana haven't started.", notStartedText(listOf("You", "Ana"), 3))
        assertEquals("Ana, Rui and João haven't started.", notStartedText(listOf("Ana", "Rui", "João"), 5))
        assertEquals("Ana, Rui and 3 others haven't started.", notStartedText(listOf("Ana", "Rui", "João", "Eva", "Zoe"), 7))
        assertEquals("Nobody has started yet.", notStartedText(listOf("You", "Ana"), 2))
        assertEquals("You haven't started.", notStartedText(listOf("You"), 1))
    }

    @Test
    fun keepsEveryPictureOnTheLineInSight() {
        assertEquals(emptyList(), pinPlaces(emptyList()))
        assertEquals(listOf(12, 47, 68, 100), pinPlaces(listOf(12, 47, 68, 100)))
        assertEquals(listOf(47, 52), pinPlaces(listOf(47, 47)))
        assertEquals(listOf(90, 95, 100), pinPlaces(listOf(100, 100, 100)))
        assertEquals(listOf(0, 5, 98), pinPlaces(listOf(0, 0, 98)))
        // Fifteen at the end still fit.
        assertEquals(30, pinPlaces(List(15) { 100 }).first())
    }

    @Test
    fun saysHowManyInvitationsWentOut() {
        assertEquals("Invitation sent", invitedText(1, 1))
        assertEquals("3 invitations sent", invitedText(3, 3))
        assertEquals("Invitation sent. Some friends couldn't be invited.", invitedText(1, 2))
        assertEquals("Some friends couldn't be invited.", invitedText(0, 2))
    }

    @Test
    fun saysWhoInvitesAlsoWhenTheyAreGone() {
        assertEquals("Ana invited you to Tuesday", invitationText(ClubInvitation(1, "Tuesday", 2, "Ana", null)))
        assertEquals("You're invited to Tuesday", invitationText(ClubInvitation(1, "Tuesday", 2, null, null)))
        assertEquals("4 members. They will see your progress on the books the club reads.", invitationNote(ClubInvitation(1, "Tuesday", 4, null, null)))
    }

    @Test
    fun asksForTheFirstBookOrTheNext() {
        val members = listOf(member("ana", organiser = true), member("me"))
        val first = "What shall we read first?"
        assertEquals(first to "Start a book now, or suggest one and decide together.", firstBookText(club(members, true)))
        assertEquals(first to "Suggest a book. Ana chooses when to start.", firstBookText(club(members, false)))
        val read = EarlierBook(1, FeedBook("", null, "Stoner", "", null), Instant.parse("2026-11-01T00:00:00Z"))
        assertEquals("What shall we read next?", firstBookText(club(members, true).copy(earlier = listOf(read))).first)
    }

    @Test
    fun saysWhatLeavingDoes() {
        val plain = "You stop seeing the club, and members stop seeing your progress."
        val others = listOf(member("me", organiser = true), member("ana"), member("rui"), member("eva", joined = false))
        assertEquals("$plain Ana becomes the organiser.", leaveText(club(others, true), "me"))
        assertEquals(plain, leaveText(club(listOf(member("ana", organiser = true), member("me")), false), "me"))
        // Someone only invited is not a member yet.
        val alone = listOf(member("me", organiser = true), member("eva", joined = false))
        assertEquals("You're the only member, so the club is deleted.", leaveText(club(alone, true), "me"))
    }

    @Test
    fun explainsWhatWentWrong() {
        fun message(kind: SocialException.Kind, doing: ClubAction) = clubMessage(SocialException(kind, ""), doing)
        assertEquals("A club has at most 15 people, open invitations included.", message(SocialException.Kind.TOO_MANY, ClubAction.INVITE))
        assertEquals("You can be in up to 20 clubs.", message(SocialException.Kind.TOO_MANY, ClubAction.JOIN))
        assertEquals("You can be in up to 20 clubs.", message(SocialException.Kind.TOO_MANY, ClubAction.START))
        assertEquals("The club already has 50 suggestions.", message(SocialException.Kind.TOO_MANY, ClubAction.SUGGEST))
        assertEquals(
            "The club is reading five books, the most at a time. Finish one before starting another.",
            message(SocialException.Kind.TOO_MANY, ClubAction.READ),
        )
        assertEquals("This club isn't available.", message(SocialException.Kind.NOT_AVAILABLE, ClubAction.OPEN))
        assertEquals("Your library isn't saved online yet. Try again in a moment.", message(SocialException.Kind.REJECTED, ClubAction.LINK))
        assertEquals("Something went wrong. Try again.", message(SocialException.Kind.REJECTED, ClubAction.START))
        assertEquals("You're offline", message(SocialException.Kind.OFFLINE, ClubAction.OPEN))
        assertEquals("Something went wrong. Try again.", clubMessage(IllegalStateException("x"), ClubAction.OPEN))
    }
}
