package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.social.ClubsService
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MyClubs
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.result.PostgrestResult
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** The book clubs on the server. */
internal class SupabaseClubs(
    private val client: SupabaseClient,
    private val avatarUrl: (String?) -> String?,
    private val coverLink: (String?) -> String?,
    private val coverToSend: (String?) -> String?,
) : ClubsService {
    private suspend fun rpc(function: String, args: JsonObjectBuilder.() -> Unit = {}): PostgrestResult =
        client.postgrest.rpc(function, buildJsonObject(args))

    private fun ids(people: List<String>) = JsonArray(people.map(::JsonPrimitive))

    override suspend fun mine(): MyClubs = socialCall { rpc("my_clubs").decodeAs<MyClubsRow>().toMyClubs(avatarUrl, coverLink) }

    override suspend fun page(id: Long): Club = socialCall {
        rpc("club_page") { put("p_club", id) }.decodeAs<ClubRow>().toClub(avatarUrl, coverLink)
    }

    override suspend fun start(name: String, friends: List<String>): Long = socialCall {
        rpc("start_club") {
            put("p_name", name.trim())
            put("p_friends", ids(friends))
        }.decodeAs<Long>()
    }

    override suspend fun invite(id: Long, friends: List<String>): Int = socialCall {
        rpc("invite_to_club") {
            put("p_club", id)
            put("p_friends", ids(friends))
        }.decodeAs<Int>()
    }

    override suspend fun answer(id: Long, join: Boolean) = act("answer_club_invitation") {
        put("p_club", id)
        put("p_join", join)
    }

    override suspend fun rename(id: Long, name: String) = act("rename_club") {
        put("p_club", id)
        put("p_name", name.trim())
    }

    override suspend fun remove(id: Long, personId: String) = act("remove_from_club") {
        put("p_club", id)
        put("p_person", personId)
    }

    override suspend fun leave(id: Long) = act("leave_club") { put("p_club", id) }

    override suspend fun close(id: Long) = act("close_club") { put("p_club", id) }

    override suspend fun suggest(id: Long, book: FeedBook): Boolean = socialCall {
        rpc("suggest_club_book") {
            put("p_club", id)
            put("p_book", book.toBookArg(coverToSend))
        }.decodeAs<Boolean>()
    }

    override suspend fun removeSuggestion(bookId: Long) = act("remove_club_suggestion") { put("p_book", bookId) }

    override suspend fun vote(bookId: Long, like: Boolean?) = act("vote_club_suggestion") {
        put("p_book", bookId)
        put("p_like", like)
    }

    override suspend fun startBook(id: Long, what: ClubPick, finish: LocalDate?): Long = socialCall {
        rpc("start_club_book") {
            put("p_club", id)
            put("p_suggestion", (what as? ClubPick.Suggested)?.id)
            put("p_book", (what as? ClubPick.Other)?.book?.toBookArg(coverToSend) ?: JsonNull)
            put("p_finish", finish?.toString())
        }.decodeAs<Long>()
    }

    override suspend fun finishBook(bookId: Long) = act("finish_club_book") { put("p_book", bookId) }

    override suspend fun readLater(bookId: Long) = act("read_club_book_later") { put("p_book", bookId) }

    override suspend fun setFinish(bookId: Long, finish: LocalDate?) = act("set_club_finish_date") {
        put("p_book", bookId)
        put("p_finish", finish?.toString())
    }

    override suspend fun openBook(bookId: Long, copy: String?) = act("open_club_book") {
        put("p_book", bookId)
        put("p_copy", copy)
    }

    override suspend fun showProgress(bookId: Long, show: Boolean) = act("show_club_progress") {
        put("p_book", bookId)
        put("p_show", show)
    }

    override suspend fun news(since: Instant): List<ClubNews> = socialCall {
        rpc("club_news") { put("p_since", since.toString()) }.decodeList<ClubNewsRow>().mapNotNull { it.toNews(avatarUrl, coverLink) }
    }

    /** A call whose answer says nothing. */
    private suspend fun act(function: String, args: JsonObjectBuilder.() -> Unit) = socialCall {
        rpc(function, args)
        Unit
    }
}
