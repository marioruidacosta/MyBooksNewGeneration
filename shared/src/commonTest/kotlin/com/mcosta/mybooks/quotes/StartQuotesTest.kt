package com.mcosta.mybooks.quotes

import com.mcosta.mybooks.library.MemoryPreferences
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StartQuotesTest {
    /** Always draws the first choice. */
    private val first = object : Random() {
        override fun nextBits(bitCount: Int) = 0
    }

    private val day = 86_400_000L
    private var now = 1_800_000_000_000L
    private var requests = 0

    private fun portraits(prefs: MemoryPreferences, status: HttpStatusCode = HttpStatusCode.OK) = QuotePortraits(
        HttpClient(MockEngine { request ->
            requests++
            assertTrue(request.url.toString().startsWith("https://en.wikipedia.org/api/rest_v1/page/summary/Herman_Melville"))
            respond(
                """{"thumbnail":{"source":"https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/M.jpg/330px-M.jpg"}}""",
                status,
                headersOf("Content-Type", "application/json"),
            )
        }),
        prefs,
        now = { now },
    )

    @Test
    fun neverTheSameTwiceInARow() {
        val quotes = StartQuotes(MemoryPreferences(), portraits = null, random = first)
        val a = quotes.pick()
        val b = quotes.pick()
        assertEquals(QUOTES[0], a)
        assertNotEquals(a, b)
    }

    @Test
    fun theLastIsRememberedAcrossStarts() {
        val prefs = MemoryPreferences()
        prefs.set("quote.start.last", "0")
        assertEquals(QUOTES[1], StartQuotes(prefs, portraits = null, random = first).pick())
        assertEquals("1", prefs.get("quote.start.last"))
    }

    @Test
    fun worksWithoutPreferences() {
        val quote = StartQuotes(null, portraits = null).pick()
        assertTrue(quote in QUOTES)
    }

    @Test
    fun refreshStoresThe500pxAddress() = runTest {
        val p = portraits(MemoryPreferences())
        assertNull(p.cached("en:Herman_Melville"))
        p.refresh("en:Herman_Melville")
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/M.jpg/500px-M.jpg", p.cached("en:Herman_Melville"))
        // Saved: not asked again.
        p.refresh("en:Herman_Melville")
        assertEquals(1, requests)
    }

    @Test
    fun cachedPortraitExpires() = runTest {
        val p = portraits(MemoryPreferences())
        p.refresh("en:Herman_Melville")
        now += 29 * day
        assertTrue(p.cached("en:Herman_Melville") != null)
        now += 2 * day
        assertNull(p.cached("en:Herman_Melville"))
    }

    @Test
    fun aMissIsRememberedForADay() = runTest {
        val p = portraits(MemoryPreferences(), HttpStatusCode.NotFound)
        p.refresh("en:Herman_Melville")
        assertNull(p.cached("en:Herman_Melville"))
        p.refresh("en:Herman_Melville")
        assertEquals(1, requests)
        now += day + 1
        p.refresh("en:Herman_Melville")
        assertEquals(2, requests)
    }

    @Test
    fun aFailedLookupNeverThrows() = runTest {
        val p = QuotePortraits(HttpClient(MockEngine { error("offline") }), MemoryPreferences(), now = { now })
        p.refresh("en:Herman_Melville")
        assertNull(p.cached("en:Herman_Melville"))
    }
}
