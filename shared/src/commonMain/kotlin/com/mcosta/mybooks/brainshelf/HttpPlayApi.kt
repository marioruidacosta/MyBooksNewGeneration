package com.mcosta.mybooks.brainshelf

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.io.IOException

/**
 * Calls the `brainshelf-play` Edge Function. The client is derived from [client] with a request
 * timeout of [REQUEST_TIMEOUT_MS]; a timeout maps to [GameError.Network] like any I/O failure.
 */
class HttpPlayApi(
    baseUrl: String,
    private val publishableKey: String,
    private val token: suspend (forceRefresh: Boolean) -> String,
    client: HttpClient,
    timeoutMillis: Long = REQUEST_TIMEOUT_MS,
) : PlayApi {
    private val client: HttpClient = client.config { install(HttpTimeout) { requestTimeoutMillis = timeoutMillis } }
    companion object {
        const val REQUEST_TIMEOUT_MS = 15_000L
    }

    private val url = baseUrl.trimEnd('/') + "/functions/v1/brainshelf-play"

    override suspend fun today(): DayView = decoded(request("today")) { PlayJson.day(it) }

    override suspend fun day(date: String): DayView =
        decoded(request("day", "date" to JsonPrimitive(date))) { PlayJson.day(it) }

    override suspend fun ruleTest(date: String, item: String) =
        act("rule_test", Kind.SECRET_RULE, "date" to JsonPrimitive(date), "item" to JsonPrimitive(item))

    override suspend fun ruleClassify(date: String, answers: List<Boolean>) =
        act("rule_classify", Kind.SECRET_RULE, "date" to JsonPrimitive(date), "answers" to JsonArray(answers.map(::JsonPrimitive)))

    override suspend fun glyphSubmit(date: String, tokens: List<String>) =
        act("glyph_submit", Kind.GLYPH, "date" to JsonPrimitive(date), "tokens" to JsonArray(tokens.map(::JsonPrimitive)))

    override suspend fun bridgeLink(date: String, from: String, to: String) =
        act("bridge_link", Kind.BRIDGE, "date" to JsonPrimitive(date), "from" to JsonPrimitive(from), "to" to JsonPrimitive(to))

    override suspend fun bridgeSubmit(date: String, chain: List<String>) =
        act("bridge_submit", Kind.BRIDGE, "date" to JsonPrimitive(date), "chain" to JsonArray(chain.map(::JsonPrimitive)))

    override suspend fun firstLineGuess(date: String, book: String) =
        act("first_line_guess", Kind.FIRST_LINE, "date" to JsonPrimitive(date), "book" to JsonPrimitive(book))

    override suspend fun shelfSubmit(date: String, order: List<String>) =
        act("shelf_submit", Kind.SHELF_ORDER, "date" to JsonPrimitive(date), "order" to JsonArray(order.map(::JsonPrimitive)))

    override suspend fun quizNext(date: String) =
        act("quiz_next", Kind.BOOKS_QUIZ, "date" to JsonPrimitive(date))

    override suspend fun quizAnswer(date: String, index: Int, choice: Int) =
        act("quiz_answer", Kind.BOOKS_QUIZ, "date" to JsonPrimitive(date), "index" to JsonPrimitive(index), "choice" to JsonPrimitive(choice))

    override suspend fun hint(date: String, kind: Kind) =
        act("hint", kind, "date" to JsonPrimitive(date), "kind" to kindJson(kind))

    override suspend fun giveUp(date: String, kind: Kind) =
        act("give_up", kind, "date" to JsonPrimitive(date), "kind" to kindJson(kind))

    private fun kindJson(kind: Kind): JsonElement =
        PlayJson.json.encodeToJsonElement(Kind.serializer(), kind)

    private suspend fun act(action: String, kind: Kind, vararg fields: Pair<String, JsonElement>): ActionResult =
        decoded(request(action, *fields)) { PlayJson.action(it, kind, action) }

    private inline fun <T> decoded(reply: Reply, decode: (String) -> T): T = try {
        decode(reply.text)
    } catch (e: SerializationException) {
        throw GameError.Unknown(reply.status, "bad_reply")
    }

    private class Reply(val status: Int, val text: String)

    private suspend fun request(action: String, vararg fields: Pair<String, JsonElement>): Reply {
        val body = JsonObject(mapOf("action" to JsonPrimitive(action)) + fields).toString()
        var response = send(body, token(false))
        if (response.status.value == 401) response = send(body, token(true))
        val status = response.status.value
        val text = try {
            response.bodyAsText()
        } catch (e: IOException) {
            throw GameError.Network
        }
        if (status in 200..299) return Reply(status, text)
        throw mapError(status, text)
    }

    private suspend fun send(body: String, bearer: String): HttpResponse = try {
        client.post(url) {
            header("apikey", publishableKey)
            header(HttpHeaders.Authorization, "Bearer $bearer")
            setBody(TextContent(body, ContentType.Application.Json))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpRequestTimeoutException) {
        throw GameError.Network
    } catch (e: IOException) {
        throw GameError.Network
    }

    private fun mapError(status: Int, text: String): GameError {
        val code = try {
            PlayJson.json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.contentOrNull
        } catch (e: IllegalArgumentException) {
            null
        }
        return when {
            status == 400 && code == "invalid_item" -> GameError.InvalidItem
            status == 400 && code == "bad_request" -> GameError.BadRequest
            status == 400 && code == "no_puzzle" -> GameError.NoPuzzle
            status == 400 && code == "future_day" -> GameError.FutureDay
            status == 400 && code == "finished" -> GameError.Finished
            status == 401 -> GameError.Unauthorized
            status == 409 -> GameError.Conflict
            status == 503 && code == "not_generated" -> GameError.NotGenerated
            status == 503 && code == "auth_unavailable" -> GameError.AuthUnavailable
            else -> GameError.Unknown(status, code)
        }
    }
}
