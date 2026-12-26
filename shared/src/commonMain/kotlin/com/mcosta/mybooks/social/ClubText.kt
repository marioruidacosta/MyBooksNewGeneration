package com.mcosta.mybooks.social

import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.ProgressKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

// The website says the same, letter for letter (web/src/clubs/text.ts).

private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
)

const val NO_CLUBS = "Read a book together with friends and see how far each one is."
const val INVITATION_NOTE = "Members will see your progress on the books the club reads."
const val NO_BOOK = "No book being read now"
const val PROGRESS_SEEN = "Members see your progress on this book."
const val NO_COPY = "This book isn't in your library."
const val PRIVATE_BOOK = "You marked this book \"Don't share\", so members don't see your progress."
const val CLUB_CHANGED = "The club changed. Here is how it is now."
const val CLUB_GONE = "This club isn't available."
const val NOT_SAVED_YET = "Your library isn't saved online yet. Try again in a moment."
const val ALREADY_LISTED = "It's already on the list"
const val CLUB_FULL = "A club has at most 15 people, open invitations included."
const val CLOSE_CLUB = "This deletes the club for everyone. It can't be undone."

/** Which book of mine the club reads my progress from, when its title isn't the club's; it can be another edition or volume. */
fun copyText(title: String, copy: String?): String? =
    copy?.takeIf { searchKey(it.trim()) != searchKey(title.trim()) }?.let { "Your copy: $it" }

fun progressText(progress: ClubProgress): String = when (progress.kind) {
    ProgressKind.READING -> progress.percent?.let { "$it%" } ?: "Reading"
    ProgressKind.NOT_STARTED -> "Not started"
    ProgressKind.FINISHED -> "Finished"
    ProgressKind.STOPPED -> progress.percent?.let { "Stopped at $it%" } ?: "Stopped"
    ProgressKind.UNOPENED -> "Hasn't opened it yet"
    ProgressKind.HIDDEN -> "Not shown"
}

/** "Finish by 31 January", with the year when it isn't this one. */
fun finishText(date: LocalDate, today: LocalDate): String =
    "Finish by ${dayText(date)}" + if (date.year == today.year) "" else " ${date.year}"

/** "31 January". */
private fun dayText(date: LocalDate) = "${date.day} ${MONTHS[date.month.number - 1]}"

/** A club in the list: its book and my progress, once I have opened it. */
fun rowText(club: ClubSummary): String {
    val title = club.title ?: return NO_BOOK
    val mine = club.mine?.takeIf { it.kind != ProgressKind.UNOPENED } ?: return title
    return "$title · ${progressText(mine)}"
}

fun invitationText(invitation: ClubInvitation): String =
    invitation.inviter?.let { "$it invited you to ${invitation.name}" } ?: "You're invited to ${invitation.name}"

/** After inviting [asked] friends, of whom [sent] got an invitation. */
fun invitedText(sent: Int, asked: Int): String = listOfNotNull(
    when (sent) {
        0 -> null
        1 -> "Invitation sent"
        else -> "$sent invitations sent"
    },
    "Some friends couldn't be invited.".takeIf { sent < asked },
).joinToString(". ")

fun noBookText(club: Club): String {
    val organiser = if (club.organiser) "You choose" else "${club.members.find { it.organiser }?.person?.displayName ?: "The organiser"} chooses"
    return "Members can suggest books. $organiser when to start."
}

fun startOverText(current: String, next: String): String = "$current moves to Earlier books. Start $next?"

fun finishBookText(current: String): String = "$current moves to Earlier books. The club will have no book until you start one."

/** What leaving does. [me] is my id; the members come in the order they joined. */
fun leaveText(club: Club, me: String?): String {
    val next = club.members.find { it.joined && it.person.id != me } ?: return "You're the only member, so the club is deleted."
    val plain = "You stop seeing the club, and members stop seeing your progress."
    return if (club.organiser) "$plain ${next.person.displayName} becomes the organiser." else plain
}

fun membersText(members: Int): String = if (members == 1) "1 member" else "$members members"

fun removeText(name: String): String = "$name stops seeing the club, and members stop seeing their progress."

/** What the person was doing when a club call failed. */
enum class ClubAction { OPEN, JOIN, START, INVITE, SUGGEST, LINK }

/** A short explanation for a failed club call. */
fun clubMessage(e: Throwable, doing: ClubAction): String = when ((e as? SocialException)?.kind) {
    SocialException.Kind.NOT_AVAILABLE -> CLUB_GONE
    SocialException.Kind.TOO_MANY -> when (doing) {
        ClubAction.INVITE -> CLUB_FULL
        ClubAction.SUGGEST -> "The club already has 50 suggestions."
        else -> "You can be in up to 20 clubs."
    }
    SocialException.Kind.REJECTED if doing == ClubAction.LINK -> NOT_SAVED_YET
    else -> socialMessage(e)
}
