package com.mcosta.mybooks.social.model

import kotlinx.datetime.LocalDate

enum class ProgressKind { UNOPENED, HIDDEN, NOT_STARTED, READING, FINISHED, STOPPED }

/** How far a member is in the club's book. The percentage is null when it isn't known. */
data class ClubProgress(val kind: ProgressKind, val percent: Int? = null)

/** One of my clubs in the list; no title without a current book. */
data class ClubSummary(val id: Long, val name: String, val members: Int, val title: String?, val mine: ClubProgress?)

/** [inviter] is null when they are gone. */
data class ClubInvitation(val id: Long, val name: String, val members: Int, val inviter: String?)

data class MyClubs(val clubs: List<ClubSummary> = emptyList(), val invitations: List<ClubInvitation> = emptyList())

/** Someone in the club, or (seen by the organiser only) invited to it. */
data class ClubMember(val person: Person, val joined: Boolean, val organiser: Boolean, val progress: ClubProgress?)

data class CurrentBook(
    val id: Long,
    val book: FeedBook,
    /** A day, never a moment: it is the same day everywhere. */
    val finishBy: LocalDate?,
    /** I have opened the club during this reading. */
    val opened: Boolean,
    /** My library's copy, by its uuid; null when none is linked or it is gone. */
    val copy: String?,
    /** I marked that copy "Don't share this book"... */
    val excluded: Boolean,
    /** ...and chose to show its progress here all the same. */
    val shown: Boolean,
    val mine: ClubProgress,
)

data class ClubSuggestion(val id: Long, val book: FeedBook, val by: Person?)

data class EarlierBook(val id: Long, val book: FeedBook)

data class Club(
    val id: Long,
    val name: String,
    /** Whether I am the organiser. */
    val organiser: Boolean,
    /** In the order they joined, then the open invitations. */
    val members: List<ClubMember>,
    val current: CurrentBook? = null,
    val suggestions: List<ClubSuggestion> = emptyList(),
    val earlier: List<EarlierBook> = emptyList(),
)

/** What the organiser starts: one of the suggestions, or another book. */
sealed interface ClubPick {
    data class Suggested(val id: Long) : ClubPick
    data class Other(val book: FeedBook) : ClubPick
}

/** The limits the server keeps, for the apps to say before asking. */
const val MAX_CLUB_NAME = 60
const val MAX_CLUB_PEOPLE = 15
