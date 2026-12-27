package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.social.model.Reading
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** Progress as the server sends it. A kind this version doesn't know shows nothing about the reader. */
@Serializable
internal data class ClubProgressRow(val kind: String, val percent: Int? = null) {
    fun toProgress(): ClubProgress = ProgressKind.entries.find { it.name.lowercase() == kind }
        ?.let { ClubProgress(it, percent) } ?: ClubProgress(ProgressKind.HIDDEN)
}

/** What my_clubs returns. */
@Serializable
internal data class MyClubsRow(val clubs: List<ClubSummaryRow>, val invitations: List<ClubInvitationRow>) {
    fun toMyClubs(avatarUrl: (String?) -> String?, coverLink: (String?) -> String?) = MyClubs(
        clubs.map { club ->
            ClubSummary(
                club.id, club.name, club.members,
                club.books.map { CoverBook(it.title, it.authors, coverLink(it.coverUrl)) }, club.people.map { it.toPerson(avatarUrl) },
            )
        },
        invitations.map { ClubInvitation(it.id, it.name, it.members, it.inviter, it.by?.toPerson(avatarUrl)) },
    )
}

@Serializable
internal data class ClubSummaryRow(val id: Long, val name: String, val members: Int, val books: List<ClubBookRow>, val people: List<ProfileRow>)

@Serializable
internal data class ClubInvitationRow(val id: Long, val name: String, val members: Int, val inviter: String? = null, val by: ProfileRow? = null)

@Serializable
internal data class ClubBookRow(
    val isbn: String? = null,
    val title: String,
    val authors: String = "",
    @SerialName("cover_url") val coverUrl: String? = null,
    val pages: Int? = null,
    val blurb: String? = null,
)

@Serializable
internal data class ClubMemberRow(val person: ProfileRow, val state: String, val organiser: Boolean)

@Serializable
internal data class ClubReadingRow(
    val id: Long,
    val book: ClubBookRow,
    @SerialName("finish_by") val finishBy: String? = null,
    @SerialName("started_at") val startedAt: Instant,
    val opened: Boolean,
    val copy: String? = null,
    val excluded: Boolean,
    val shown: Boolean,
    val progress: Map<String, ClubProgressRow>,
)

@Serializable
internal data class ClubSuggestionRow(
    val id: Long, val book: ClubBookRow, val by: ProfileRow? = null, val likes: Int = 0, val dislikes: Int = 0, @SerialName("my_vote") val myVote: Boolean? = null,
)

@Serializable
internal data class ClubEarlierRow(val id: Long, val book: ClubBookRow, @SerialName("ended_at") val endedAt: Instant)

/** What club_page returns. */
@Serializable
internal data class ClubRow(
    val id: Long,
    val name: String,
    val organiser: Boolean,
    val members: List<ClubMemberRow>,
    val readings: List<ClubReadingRow>,
    val suggestions: List<ClubSuggestionRow>,
    val earlier: List<ClubEarlierRow>,
) {
    fun toClub(avatarUrl: (String?) -> String?, coverLink: (String?) -> String?): Club {
        fun book(b: ClubBookRow, id: Long) = FeedBook("club:$id", b.isbn, b.title, b.authors, coverLink(b.coverUrl), b.blurb, b.pages)
        return Club(
            id = id,
            name = name,
            organiser = organiser,
            members = members.map { ClubMember(it.person.toPerson(avatarUrl), it.state == "joined", it.organiser) },
            readings = readings.map {
                Reading(
                    it.id, book(it.book, it.id), it.finishBy?.let(LocalDate::parse), it.startedAt, it.opened, it.copy, it.excluded, it.shown,
                    it.progress.mapValues { (_, row) -> row.toProgress() },
                )
            },
            suggestions = suggestions.map { ClubSuggestion(it.id, book(it.book, it.id), it.by?.toPerson(avatarUrl), it.likes, it.dislikes, it.myVote) },
            earlier = earlier.map { EarlierBook(it.id, book(it.book, it.id), it.endedAt) },
        )
    }
}

/** What club_news returns. */
@Serializable
internal data class ClubNewsRow(
    val kind: String,
    val club: Long,
    @SerialName("club_name") val clubName: String,
    @SerialName("person_name") val personName: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val book: Long? = null,
    val title: String? = null,
    val authors: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    val at: Instant,
) {
    /** Null for a kind this version doesn't show. */
    fun toNews(avatarUrl: (String?) -> String?, coverLink: (String?) -> String?): ClubNews? = ClubNews(
        kind = ClubNews.Kind.entries.find { it.name.lowercase() == kind } ?: return null,
        club = club,
        clubName = clubName,
        person = personName,
        avatarUrl = avatarUrl(avatarPath),
        bookId = book,
        book = title?.let { CoverBook(it, authors.orEmpty(), coverLink(coverUrl)) },
        at = at,
    )
}
