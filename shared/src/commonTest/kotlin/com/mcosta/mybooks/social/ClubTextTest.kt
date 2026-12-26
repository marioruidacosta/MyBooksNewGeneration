package com.mcosta.mybooks.social

import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind.FINISHED
import com.mcosta.mybooks.social.model.ProgressKind.HIDDEN
import com.mcosta.mybooks.social.model.ProgressKind.NOT_STARTED
import com.mcosta.mybooks.social.model.ProgressKind.READING
import com.mcosta.mybooks.social.model.ProgressKind.STOPPED
import com.mcosta.mybooks.social.model.ProgressKind.UNOPENED
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The same cases, with the same texts, as the website's `clubs/text.test.ts`. */
class ClubTextTest {
    private fun member(id: String, organiser: Boolean = false, joined: Boolean = true) =
        ClubMember(Person(id, id, id.replaceFirstChar { it.uppercase() }, null), joined, organiser, null)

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
            ClubProgress(UNOPENED) to "Hasn't opened it yet",
            ClubProgress(HIDDEN) to "Not shown",
        )
        texts.forEach { (progress, text) -> assertEquals(text, progressText(progress)) }
    }

    @Test
    fun theFinishDateHasTheYearOnlyWhenItIsAnotherOne() {
        assertEquals("Finish by 31 January", finishText(LocalDate(2027, 1, 31), LocalDate(2027, 1, 1)))
        assertEquals("Finish by 31 January 2027", finishText(LocalDate(2027, 1, 31), LocalDate(2026, 12, 26)))
        assertEquals("Finish by 1 March", finishText(LocalDate(2027, 3, 1), LocalDate(2027, 12, 31)))
    }

    @Test
    fun saysHowManyInvitationsWentOut() {
        assertEquals("Invitation sent", invitedText(1, 1))
        assertEquals("3 invitations sent", invitedText(3, 3))
        assertEquals("Invitation sent. Some friends couldn't be invited.", invitedText(1, 2))
        assertEquals("Some friends couldn't be invited.", invitedText(0, 2))
    }

    @Test
    fun describesAClubInTheList() {
        val row = ClubSummary(1, "Tuesday", 3, "Stoner", ClubProgress(READING, 47))
        assertEquals("Stoner · 47%", rowText(row))
        assertEquals("Stoner", rowText(row.copy(mine = ClubProgress(UNOPENED))))
        assertEquals("No book being read now", rowText(row.copy(title = null, mine = null)))
    }

    @Test
    fun saysWhoInvitesAlsoWhenTheyAreGone() {
        assertEquals("Ana invited you to Tuesday", invitationText(ClubInvitation(1, "Tuesday", 2, "Ana")))
        assertEquals("You're invited to Tuesday", invitationText(ClubInvitation(1, "Tuesday", 2, null)))
    }

    @Test
    fun saysWhoChoosesTheNextBook() {
        val members = listOf(member("ana", organiser = true), member("me"))
        assertEquals("Members can suggest books. Ana chooses when to start.", noBookText(club(members, false)))
        assertEquals("Members can suggest books. You choose when to start.", noBookText(club(members, true)))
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
        assertEquals("This club isn't available.", message(SocialException.Kind.NOT_AVAILABLE, ClubAction.OPEN))
        assertEquals("Your library isn't saved online yet. Try again in a moment.", message(SocialException.Kind.REJECTED, ClubAction.LINK))
        assertEquals("Something went wrong. Try again.", message(SocialException.Kind.REJECTED, ClubAction.START))
        assertEquals("You're offline", message(SocialException.Kind.OFFLINE, ClubAction.OPEN))
        assertEquals("Something went wrong. Try again.", clubMessage(IllegalStateException("x"), ClubAction.OPEN))
    }
}
