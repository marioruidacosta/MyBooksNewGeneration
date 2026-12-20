package com.mcosta.mybooks.brainshelf

import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.Verdict
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HttpPlayApiTest {
    private val ok = """{"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":false},"verdict":{"item":"apple","fits":true}}"""
    private val correct = """{"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":false},"verdict":{"correct":false}}"""
    private val shelf = """{"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":false},"verdict":{"correct":false,"positions":[true,false]}}"""
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun MockRequestHandleScope.reply(status: HttpStatusCode, body: String): HttpResponseData =
        respond(body, status, json)

    private fun api(
        tokens: MutableList<Boolean> = mutableListOf(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ) = HttpPlayApi(
        "https://x.supabase.co/", "sb_publishable_k",
        { refresh -> tokens += refresh; if (refresh) "fresh" else "old" },
        HttpClient(MockEngine(handler)),
    )

    @Test fun `sends action body and both headers`() = runTest {
        var seen: HttpRequestData? = null
        val r = api { seen = it; reply(HttpStatusCode.OK, ok) }.ruleTest("2026-12-14", "apple")
        val req = seen!!
        assertEquals("https://x.supabase.co/functions/v1/brainshelf-play", req.url.toString())
        assertEquals("sb_publishable_k", req.headers["apikey"])
        assertEquals("Bearer old", req.headers[HttpHeaders.Authorization])
        assertEquals("""{"action":"rule_test","date":"2026-12-14","item":"apple"}""", (req.body as TextContent).text)
        assertEquals(Verdict.RuleTested("apple", true), r.verdict)
    }

    @Test fun `hint body carries the wire kind`() = runTest {
        var body = ""
        api { body = (it.body as TextContent).text; reply(HttpStatusCode.OK, ok) }.hint("2026-12-14", Kind.SECRET_RULE)
        assertEquals("""{"action":"hint","date":"2026-12-14","kind":"secret_rule"}""", body)
    }

    @Test fun `quiz requests carry their fields`() = runTest {
        val bodies = mutableListOf<String>()
        val reply = """{"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":false},"verdict":{"correct":true,"timedOut":false,"answer":3,"fact":"F",""" +
            """"question":{"index":3,"prompt":"P","choices":["a","b","c","d"],"secondsLeft":20,"removed":[]}}}"""
        val play = api { bodies += (it.body as TextContent).text; reply(HttpStatusCode.OK, reply) }
        play.quizAnswer("2026-12-20", 2, 3)
        assertEquals("""{"action":"quiz_answer","date":"2026-12-20","index":2,"choice":3}""", bodies[0])
        play.quizNext("2026-12-20")
        assertEquals("""{"action":"quiz_next","date":"2026-12-20"}""", bodies[1])
    }

    @Test fun `retries once with a refreshed token on 401`() = runTest {
        val tokens = mutableListOf<Boolean>()
        val auths = mutableListOf<String?>()
        val r = api(tokens) {
            auths += it.headers[HttpHeaders.Authorization]
            if (auths.size == 1) reply(HttpStatusCode.Unauthorized, """{"error":"unauthorized"}""") else reply(HttpStatusCode.OK, ok)
        }.ruleTest("2026-12-14", "apple")
        assertEquals(listOf(false, true), tokens)
        assertEquals(listOf<String?>("Bearer old", "Bearer fresh"), auths)
        assertEquals(Verdict.RuleTested("apple", true), r.verdict)
    }

    @Test fun `second 401 becomes Unauthorized`() = runTest {
        var calls = 0
        val api = api { calls++; reply(HttpStatusCode.Unauthorized, "{}") }
        assertFailsWith<GameError.Unauthorized> { api.today() }
        assertEquals(2, calls)
    }

    @Test fun `maps each error code`() = runTest {
        val table = listOf<Triple<Int, String, GameError>>(
            Triple(400, "invalid_item", GameError.InvalidItem),
            Triple(400, "bad_request", GameError.BadRequest),
            Triple(400, "no_puzzle", GameError.NoPuzzle),
            Triple(400, "future_day", GameError.FutureDay),
            Triple(400, "finished", GameError.Finished),
            Triple(409, "conflict", GameError.Conflict),
            Triple(503, "not_generated", GameError.NotGenerated),
            Triple(503, "auth_unavailable", GameError.AuthUnavailable),
            Triple(400, "weird", GameError.Unknown(400, "weird")),
            Triple(500, "boom", GameError.Unknown(500, "boom")),
        )
        for ((status, code, expected) in table) {
            val e = assertFailsWith<GameError> {
                api { reply(HttpStatusCode.fromValue(status), """{"error":"$code"}""") }.today()
            }
            assertEquals(expected, e, "$status $code")
        }
    }

    @Test fun `non json error body keeps the status`() = runTest {
        val e = assertFailsWith<GameError.Unknown> { api { reply(HttpStatusCode.BadGateway, "<html>") }.today() }
        assertEquals(GameError.Unknown(502, null), e)
    }

    @Test fun `io failure becomes Network`() = runTest {
        assertFailsWith<GameError.Network> { api { throw IOException("down") }.today() }
    }

    @Test fun `malformed verdict becomes bad_reply`() = runTest {
        val bad = """{"attempt":{"status":"playing","practice":false,"score":0,"hintUsed":false},"verdict":{"item":"apple"}}"""
        val e = assertFailsWith<GameError.Unknown> {
            api { reply(HttpStatusCode.OK, bad) }.ruleTest("2026-12-14", "apple")
        }
        assertEquals(GameError.Unknown(200, "bad_reply"), e)
        assertFailsWith<GameError.Unknown> { api { reply(HttpStatusCode.OK, "[]") }.today() }
    }

    @Test fun `request timeout becomes Network`() {
        val slow = HttpPlayApi(
            "https://x.supabase.co", "k", { "t" },
            HttpClient(MockEngine { delay(3_000); reply(HttpStatusCode.OK, ok) }),
            timeoutMillis = 100,
        )
        assertFailsWith<GameError.Network> { runBlocking { slow.today() } }
        assertEquals(15_000L, HttpPlayApi.REQUEST_TIMEOUT_MS)
    }

    @Test fun `first line guess body`() = runTest {
        var body = ""
        api { body = (it.body as TextContent).text; reply(HttpStatusCode.OK, correct) }.firstLineGuess("2026-12-14", "Q1")
        assertEquals("""{"action":"first_line_guess","date":"2026-12-14","book":"Q1"}""", body)
    }

    @Test fun `shelf submit body`() = runTest {
        var body = ""
        api { body = (it.body as TextContent).text; reply(HttpStatusCode.OK, shelf) }.shelfSubmit("2026-12-14", listOf("a", "b"))
        assertEquals("""{"action":"shelf_submit","date":"2026-12-14","order":["a","b"]}""", body)
    }
}
