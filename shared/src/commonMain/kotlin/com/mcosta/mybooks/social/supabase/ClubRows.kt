package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSuggestion
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.CurrentBook
import com.mcosta.mybooks.social.model.EarlierBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.ProgressKind
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Progress as the server sends it. A kind this version doesn't know shows nothing about the reader. */
@Serializable
internal data class ClubProgressRow(val kind: String, val percent: Int? = null) {
    fun toProgress(): ClubProgress = ProgressKind.entries.find { it.name.lowercase() == kind }
        ?.let { ClubProgress(it, percent) } ?: ClubProgress(ProgressKind.HIDDEN)
}

/** What my_clubs returns. */
@Serializable
internal data class MyClubsRow(val clubs: List<ClubSummaryRow>, val invitations: List<ClubInvitationRow>) {
    fun toMyClubs() = MyClubs(
        clubs.map { ClubSummary(it.id, it.name, it.members, it.title, it.mine?.toProgress()) },
        invitations.map { ClubInvitation(it.id, it.name, it.members, it.inviter) },
    )
}

@Serializable
internal data class ClubSummaryRow(val id: Long, val name: String, val members: Int, val title: String? = null, val mine: ClubProgressRow? = null)

@Serializable
internal data class ClubInvitationRow(val id: Long, val name: String, val members: Int, val inviter: String? = null)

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
internal data class ClubMemberRow(val person: ProfileRow, val state: String, val organiser: Boolean, val progress: ClubProgressRow? = null)

@Serializable
internal data class ClubCurrentRow(
    val id: Long,
    val book: ClubBookRow,
    @SerialName("finish_by") val finishBy: String? = null,
    val opened: Boolean,
    val copy: String? = null,
    val excluded: Boolean,
    val shown: Boolean,
    val mine: ClubProgressRow,
)

@Serializable
internal data class ClubSuggestionRow(val id: Long, val book: ClubBookRow, val by: ProfileRow? = null)

@Serializable
internal data class ClubEarlierRow(val id: Long, val book: ClubBookRow)

/** What club_page returns. */
@Serializable
internal data class ClubRow(
    val id: Long,
    val name: String,
    val organiser: Boolean,
    val members: List<ClubMemberRow>,
    val current: ClubCurrentRow? = null,
    val suggestions: List<ClubSuggestionRow>,
    val earlier: List<ClubEarlierRow>,
) {
    fun toClub(avatarUrl: (String?) -> String?, coverLink: (String?) -> String?): Club {
        fun book(b: ClubBookRow, id: Long) = FeedBook("club:$id", b.isbn, b.title, b.authors, coverLink(b.coverUrl), b.blurb, b.pages)
        return Club(
            id = id,
            name = name,
            organiser = organiser,
            members = members.map { ClubMember(it.person.toPerson(avatarUrl), it.state == "joined", it.organiser, it.progress?.toProgress()) },
            current = current?.let {
                CurrentBook(it.id, book(it.book, it.id), it.finishBy?.let(LocalDate::parse), it.opened, it.copy, it.excluded, it.shown, it.mine.toProgress())
            },
            suggestions = suggestions.map { ClubSuggestion(it.id, book(it.book, it.id), it.by?.toPerson(avatarUrl)) },
            earlier = earlier.map { EarlierBook(it.id, book(it.book, it.id)) },
        )
    }
}
