package com.mcosta.mybooks.brainshelf

import com.mcosta.mybooks.social.supabase.mapSocialError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class BoardRowJson(
    val rank: Int,
    @SerialName("user_id") val userId: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val score: Int,
    val streak: Int,
    @SerialName("is_me") val isMe: Boolean,
)

@Serializable
private data class MyStatsJson(
    @SerialName("today_score") val todayScore: Int? = null,
    val total: Int,
    @SerialName("current_streak") val currentStreak: Int,
    @SerialName("best_streak") val bestStreak: Int,
    @SerialName("today_rank") val todayRank: Int? = null,
    @SerialName("all_time_rank") val allTimeRank: Int? = null,
)

/**
 * Brainshelf on Libravio's Supabase project, signed in as the Libravio player: puzzles through the
 * `brainshelf-play` function with the session's token, the board and stats through the `brainshelf_` RPCs.
 */
internal class SupabaseBrainshelf(
    private val client: SupabaseClient,
    engine: HttpClientEngine,
    private val avatarUrl: (String?) -> String?,
) : BrainshelfApi, PlayApi by HttpPlayApi(
    baseUrl = client.supabaseHttpUrl,
    publishableKey = client.supabaseKey,
    token = { refresh -> sessionToken(client, refresh) },
    client = HttpClient(engine),
) {
    override suspend fun boardToday(limit: Int): List<BoardRow> = board("brainshelf_board_today", limit)

    override suspend fun boardAllTime(limit: Int): List<BoardRow> = board("brainshelf_board_all_time", limit)

    /** Failures come back as [com.mcosta.mybooks.social.SocialException], so sharing off can be told apart. */
    override suspend fun publishDay(date: String): Long = try {
        client.postgrest.rpc("publish_brainshelf_day", buildJsonObject { put("p_date", date) }).decodeAs<Long>()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        throw mapSocialError(e)
    }

    override suspend fun myStats(): MyStats? =
        client.postgrest.rpc("brainshelf_my_stats").decodeList<MyStatsJson>().firstOrNull()
            ?.let { MyStats(it.todayScore, it.total, it.currentStreak, it.bestStreak, it.todayRank, it.allTimeRank) }

    private suspend fun board(function: String, limit: Int): List<BoardRow> =
        client.postgrest.rpc(function, buildJsonObject { put("p_limit", limit) }).decodeList<BoardRowJson>().map {
            BoardRow(it.rank, it.userId, it.username, it.displayName, avatarUrl(it.avatarPath), it.score, it.streak, it.isMe)
        }
}

/** The signed-in session's access token; refreshed first when [refresh]. No session: [GameError.Unauthorized]. */
private suspend fun sessionToken(client: SupabaseClient, refresh: Boolean): String {
    if (refresh) {
        try {
            client.auth.refreshCurrentSession()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A failed refresh leaves the old token; the retry then gets 401 again and reports Unauthorized.
        }
    }
    return client.auth.currentAccessTokenOrNull() ?: throw GameError.Unauthorized
}
