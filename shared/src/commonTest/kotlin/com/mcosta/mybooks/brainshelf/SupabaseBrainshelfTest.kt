package com.mcosta.mybooks.brainshelf

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.social.SocialConfig
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.supabase.SupabaseSocial
import com.mcosta.mybooks.social.supabase.supabaseClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SupabaseBrainshelfTest : MainDispatcherTest() {
    private val baseUrl = "https://test.supabase.co"
    private val seen = mutableListOf<Pair<HttpRequestData, String>>()

    private fun api(replies: Map<String, String>, status: HttpStatusCode = HttpStatusCode.OK): BrainshelfApi {
        val engine = MockEngine { request ->
            seen += request to ((request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty())
            respond(replies[request.url.encodedPath] ?: "[]", status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val social = SupabaseSocial(supabaseClient(SocialConfig(baseUrl, "anon-key"), engine, persistSession = false), brainshelfEngine = engine)
        return assertNotNull(social.services.brainshelf)
    }

    @Test fun boardCallsTheRpcAndBuildsAvatarUrls() = runTest {
        val rows = api(mapOf("/rest/v1/rpc/brainshelf_board_today" to """[
            {"rank":1,"user_id":"u1","username":"ana","display_name":"Ana","avatar_path":"u1/a.jpg","score":90,"streak":3,"is_me":false},
            {"rank":2,"user_id":"u2","username":"bo","display_name":"Bo","avatar_path":null,"score":80,"streak":0,"is_me":true}
        ]""")).boardToday()
        val (request, body) = seen.single()
        assertEquals("/rest/v1/rpc/brainshelf_board_today", request.url.encodedPath)
        assertEquals("""{"p_limit":50}""", body)
        assertEquals(BoardRow(1, "u1", "ana", "Ana", "$baseUrl/storage/v1/object/public/avatars/u1/a.jpg", 90, 3, false), rows[0])
        assertNull(rows[1].avatarUrl)
        assertEquals(true, rows[1].isMe)
    }

    @Test fun allTimeUsesItsOwnRpc() = runTest {
        api(emptyMap()).boardAllTime(10)
        assertEquals("/rest/v1/rpc/brainshelf_board_all_time", seen.single().first.url.encodedPath)
        assertEquals("""{"p_limit":10}""", seen.single().second)
    }

    @Test fun myStatsMapsTheRow() = runTest {
        val stats = api(mapOf("/rest/v1/rpc/brainshelf_my_stats" to """[
            {"today_score":40,"total":900,"current_streak":4,"best_streak":9,"today_rank":null,"all_time_rank":12}
        ]""")).myStats()
        assertEquals(MyStats(40, 900, 4, 9, null, 12), stats)
    }

    @Test fun myStatsIsNullWithoutARow() = runTest {
        assertNull(api(emptyMap()).myStats())
    }

    @Test fun publishDayCallsTheFunction() = runTest {
        val id = api(mapOf("/rest/v1/rpc/publish_brainshelf_day" to "41")).publishDay("2026-12-20")
        val (request, body) = seen.single()
        assertEquals("/rest/v1/rpc/publish_brainshelf_day", request.url.encodedPath)
        assertEquals("""{"p_date":"2026-12-20"}""", body)
        assertEquals(41L, id)
    }

    @Test fun publishDayWithSharingOffSaysSo() = runTest {
        val api = api(
            mapOf("/rest/v1/rpc/publish_brainshelf_day" to """{"code":"P0403","message":"sharing_off","details":null,"hint":null}"""),
            HttpStatusCode.BadRequest,
        )
        val e = runCatching { api.publishDay("2026-12-20") }.exceptionOrNull()
        assertEquals(SocialException.Kind.SHARING_OFF, (e as? SocialException)?.kind)
    }

    @Test fun playWithoutASessionIsUnauthorizedAndSendsNothing() = runTest {
        val api = api(emptyMap())
        assertEquals(GameError.Unauthorized, runCatching { api.today() }.exceptionOrNull())
        assertEquals(emptyList(), seen)
    }
}
