package com.mcosta.mybooks.quotes

import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.lookup.getOrNull
import io.ktor.client.HttpClient
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlin.time.Clock

private const val DAY_MS = 86_400_000L
/** How long a portrait's address is kept, and how long "no portrait" is (so a failure isn't asked again every start). */
private const val HIT_MS = 30 * DAY_MS
private const val MISS_MS = DAY_MS

/**
 * The authors' portraits for the quote at start: the Wikipedia lead image of the quote's `wiki` article at 500px, its
 * address kept in [prefs] for 30 days (a miss for a day), as the webapp does. [cached] never asks the network.
 */
class QuotePortraits(
    private val http: HttpClient,
    private val prefs: Preferences?,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Saved(val url: String? = null, val at: Long = 0)

    @Serializable
    private data class Summary(val thumbnail: Image? = null)

    @Serializable
    private data class Image(val source: String? = null)

    /** The fresh entry: a saved address, or a remembered miss (url null); null when nothing fresh is saved. */
    private fun saved(wiki: String): Saved? {
        val saved = try {
            prefs?.get(key(wiki))?.let { json.decodeFromString<Saved>(it) }
        } catch (e: Exception) {
            null
        } ?: return null
        val age = now() - saved.at
        return saved.takeIf { age >= 0 && age < (if (it.url == null) MISS_MS else HIT_MS) }
    }

    /** The portrait's address when it is already saved on this device. */
    fun cached(wiki: String): String? = saved(wiki)?.url

    /** Looks the portrait up and saves its address (or the miss), unless a fresh answer is saved. Never throws. */
    suspend fun refresh(wiki: String) {
        if (saved(wiki) != null) return
        val url = try {
            val lang = wiki.substringBefore(':')
            val title = wiki.substringAfter(':').encodeURLPathPart()
            http.getOrNull("https://$lang.wikipedia.org/api/rest_v1/page/summary/$title")
                ?.let { json.decodeFromString<Summary>(it).thumbnail?.source }
                ?.takeIf { it.startsWith("https://") }
                ?.replace("/330px-", "/500px-")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        prefs?.set(key(wiki), json.encodeToString(Saved.serializer(), Saved(url, now())))
    }

    private fun key(wiki: String) = "quote.portrait.v2.$wiki"
}

/** The quote shown at each start: at random, never the one shown at the last start (remembered in [prefs]). */
class StartQuotes(
    private val prefs: Preferences?,
    val portraits: QuotePortraits?,
    private val random: Random = Random.Default,
) {
    fun pick(): BookQuote {
        val last = prefs?.get(LAST_KEY)?.toIntOrNull()?.takeIf { QUOTES.size > 1 && it in QUOTES.indices }
        // Drawn among the others, each as likely, then stepped over the last one.
        var i = random.nextInt(QUOTES.size - if (last == null) 0 else 1)
        if (last != null && i >= last) i++
        prefs?.set(LAST_KEY, i.toString())
        return QUOTES[i]
    }

    private companion object {
        const val LAST_KEY = "quote.start.last"
    }
}
