package com.mcosta.mybooks.social

import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.time.Instant

// The website says the same, letter for letter (web/src/clubs/text.ts).

private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
)

/** The button on Community, with the number of invitations to answer. */
fun clubsButton(waiting: Int): String = if (waiting > 0) "Book clubs ($waiting waiting)" else "Book clubs"

const val NO_CLUBS = "Read a book together with friends and see how far each one is."
const val NO_BOOK = "No book being read now"
const val FIVE_BOOKS = "The club is reading five books, the most at a time. Finish one before starting another."
const val PROGRESS_SEEN = "Members see your progress on these books."
const val NO_DATE = "No finish date"
const val NO_COPY = "This book isn't in your library."
const val PRIVATE_BOOK = "You marked this book \"Don't share\", so members don't see your progress."
const val CLUB_CHANGED = "The club changed. Here is how it is now."
const val CLUB_GONE = "This club isn't available."
const val NOT_SAVED_YET = "Your library isn't saved online yet. Try again in a moment."
const val ALREADY_READING = "The club is already reading this book. To change its date, use \"Edit reading\"."
const val ALREADY_LISTED = "It's already on the list"
const val NOT_SHARED = "This book is marked \"Don't share\"."
const val SHOW_COVER = "Show its cover to the club"
const val CLUB_FULL = "A club has at most 15 people, open invitations included."
const val FINISH_READING = "It goes to the \"Read together\" shelf. Nobody's own library changes."
const val READ_LATER = "It goes back to \"Suggested books\", without its finish date. Nobody's own library changes."
const val CLOSE_CLUB = "This deletes the club for everyone. It can't be undone."

/** Which book of mine the club reads my progress from, when its title isn't the club's; it can be another edition or volume. */
fun copyText(title: String, copy: String?): String? =
    copy?.takeIf { searchKey(it.trim()) != searchKey(title.trim()) }?.let { "Your copy: $it" }

fun progressText(progress: ClubProgress): String = when (progress.kind) {
    ProgressKind.READING -> progress.percent?.let { "$it%" } ?: "Reading"
    ProgressKind.NOT_STARTED -> "Not started"
    ProgressKind.FINISHED -> "Finished"
    ProgressKind.STOPPED -> progress.percent?.let { "Stopped at $it%" } ?: "Stopped"
    ProgressKind.UNOPENED -> "Not opened yet"
    ProgressKind.HIDDEN -> "Not shown"
}

/** Names in a sentence: "Ana, Rui and João", or "Ana, Rui and 3 others" when there are more. */
private fun listText(names: List<String>): String {
    val all = if (names.size > 3) names.take(2) + "${names.size - 2} others" else names
    return if (all.size < 2) all.firstOrNull().orEmpty() else "${all.dropLast(1).joinToString(", ")} and ${all.last()}"
}

/** "31 January 2027". */
fun longDate(day: LocalDate): String = "${dayText(day)} ${day.year}"

/** "31 January". */
internal fun dayText(day: LocalDate) = "${day.day} ${MONTHS[day.month.number - 1]}"

/** "31 January", with the year when it is more than about half a year away, before or after. */
private fun shortDate(day: LocalDate, today: LocalDate) = if (abs(today.daysUntil(day)) <= 183) dayText(day) else longDate(day)

fun finishText(day: LocalDate, today: LocalDate): String = "Finish by ${shortDate(day, today)}"

fun daysLeftText(day: LocalDate, today: LocalDate): String {
    val days = today.daysUntil(day)
    if (days == 0) return "Today"
    val count = if (abs(days) == 1) "1 day" else "${abs(days)} days"
    return if (days > 0) "$count left" else "$count ago"
}

/** The day it was here at [moment], the server's time. */
fun startedText(moment: Instant, today: LocalDate, zone: TimeZone = TimeZone.currentSystemDefault()): String =
    "Started ${shortDate(moment.toLocalDateTime(zone).date, today)}"

/** "Nov 2026". */
fun monthText(moment: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String =
    moment.toLocalDateTime(zone).date.let { "${MONTHS[it.month.number - 1].take(3)} ${it.year}" }

/** The books a club in the list is reading. */
fun booksText(titles: List<String>): String = if (titles.isEmpty()) NO_BOOK else titles.joinToString(", ")

/** What starting a book does to the ones being read: nothing. */
fun goesOnText(titles: List<String>): String? = if (titles.isEmpty()) null else "The club goes on reading ${listText(titles)} too."

/** Who of the [members] has not started; I am "You", and come first. */
fun notStartedText(names: List<String>, members: Int): String? = when {
    names.isEmpty() -> null
    names.size == members && members > 1 -> "Nobody has started yet."
    else -> "${listText(names)} ${if (names.size == 1 && names[0] != "You") "hasn't" else "haven't"} started."
}

private const val PIN_GAP = 5

/**
 * Where on the line, in percent, to put the pictures of members who are at [percents] (in rising order): there, or a
 * little aside where one would hide another.
 */
fun pinPlaces(percents: List<Int>): List<Int> {
    val places = mutableListOf<Int>()
    for (percent in percents) places += places.lastOrNull()?.let { maxOf(percent, it + PIN_GAP) } ?: percent
    for (i in places.indices) places[i] = minOf(places[i], 100 - PIN_GAP * (places.lastIndex - i))
    return places
}

fun invitationText(invitation: ClubInvitation): String =
    invitation.inviter?.let { "$it invited you to ${invitation.name}" } ?: "You're invited to ${invitation.name}"

fun invitationNote(invitation: ClubInvitation): String =
    "${membersText(invitation.members)}. They will see your progress on the books the club reads."

/** After inviting [asked] friends, of whom [sent] got an invitation. */
fun invitedText(sent: Int, asked: Int): String = listOfNotNull(
    when (sent) {
        0 -> null
        1 -> "Invitation sent"
        else -> "$sent invitations sent"
    },
    "Some friends couldn't be invited.".takeIf { sent < asked },
).joinToString(". ")

/** What a club without a book says: a question, and what this person can do. */
fun firstBookText(club: Club): Pair<String, String> {
    val organiser = club.members.find { it.organiser }?.person?.displayName ?: "The organiser"
    return "What shall we read ${if (club.earlier.isEmpty()) "first" else "next"}?" to
        if (club.organiser) "Start a book now, or suggest one and decide together." else "Suggest a book. $organiser chooses when to start."
}

/** What leaving does. [me] is my id; the members come in the order they joined. */
fun leaveText(club: Club, me: String?): String {
    val next = club.members.find { it.joined && it.person.id != me } ?: return "You're the only member, so the club is deleted."
    val plain = "You stop seeing the club, and members stop seeing your progress."
    return if (club.organiser) "$plain ${next.person.displayName} becomes the organiser." else plain
}

fun membersText(members: Int): String = if (members == 1) "1 member" else "$members members"

fun removeText(name: String): String = "$name stops seeing the club, and members stop seeing their progress."

/** What the person was doing when a club call failed. */
enum class ClubAction { OPEN, JOIN, START, INVITE, SUGGEST, LINK, READ }

/** A short explanation for a failed club call. */
fun clubMessage(e: Throwable, doing: ClubAction): String = when ((e as? SocialException)?.kind) {
    SocialException.Kind.NOT_AVAILABLE -> CLUB_GONE
    SocialException.Kind.TOO_MANY -> when (doing) {
        ClubAction.INVITE -> CLUB_FULL
        ClubAction.READ -> FIVE_BOOKS
        ClubAction.SUGGEST -> "The club already has 50 suggestions."
        else -> "You can be in up to 20 clubs."
    }
    SocialException.Kind.REJECTED if doing == ClubAction.LINK -> NOT_SAVED_YET
    else -> socialMessage(e)
}

fun suggestedText(by: Person, me: String?): String = "Suggested by ${if (by.id == me) "you" else by.displayName}"

/** The day is only shown: a day that passed says nothing about the reading. */
fun clubReadsText(finishBy: LocalDate?, today: LocalDate): String =
    if (finishBy == null || finishBy < today) "The club is reading it" else "The club is reading it until ${shortDate(finishBy, today)}"

fun togetherText(endedAt: Instant): String = "Read together in ${monthText(endedAt)}"
