package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.social.model.InviteLink
import com.mcosta.mybooks.social.SocialConfig
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedCursor
import com.mcosta.mybooks.social.model.FeedScope
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.PublicBookState
import com.mcosta.mybooks.social.model.Relationship
import com.mcosta.mybooks.social.model.ReportReason
import com.mcosta.mybooks.social.model.Visibility
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.assertNull
import kotlin.time.Instant
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SupabaseSocialTest : MainDispatcherTest() {
    private val baseUrl = "https://test.supabase.co"
    private val requests = mutableListOf<Pair<HttpRequestData, String>>()

    /** Responds by path; each path's responses are used in order. */
    private fun social(routes: Map<String, List<Pair<Int, String>>>): SupabaseSocial {
        val queues = routes.mapValues { ArrayDeque(it.value) }.toMutableMap()
        val engine = MockEngine { request -> respondFor(request, queues) }
        val client = supabaseClient(SocialConfig(baseUrl, "anon-key"), engine, persistSession = false)
        return SupabaseSocial(client, currentUserId = { "me" })
    }

    private fun MockRequestHandleScope.respondFor(
        request: HttpRequestData,
        queues: MutableMap<String, ArrayDeque<Pair<Int, String>>>,
    ) = run {
        val body = (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
        requests += request to body
        val (status, json) = queues[request.url.encodedPath]?.removeFirstOrNull() ?: (200 to "[]")
        respond(json, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json"))
    }

    @Test
    fun sendRequestCallsRpc() = runTest {
        val social = social(mapOf("/rest/v1/rpc/send_friend_request" to listOf(200 to "\"accepted\"")))
        assertEquals(Relationship.FRIENDS, social.services.friends.sendRequest("id-bruno"))
        val (request, body) = requests.single()
        assertEquals("/rest/v1/rpc/send_friend_request", request.url.encodedPath)
        assertTrue(body.replace(" ", "").contains("\"target\":\"id-bruno\""), body)
    }

    @Test
    fun searchMapsRows() = runTest {
        val social = social(
            mapOf(
                "/rest/v1/rpc/search_profiles" to listOf(
                    200 to """[{"id":"id-bruno","username":"bruno","display_name":"Bruno","avatar_path":null,"visibility":"friends"}]""",
                ),
                "/rest/v1/friendships" to listOf(200 to """[{"requester":"me","addressee":"id-bruno","status":"pending"}]"""),
            )
        )
        val result = social.services.friends.search(" ma ").single()
        assertEquals("bruno", result.person.username)
        assertEquals(Relationship.REQUEST_SENT, result.relationship)
        val rpcBody = requests.first { it.first.url.encodedPath.endsWith("search_profiles") }.second.replace(" ", "")
        assertTrue(rpcBody.contains("\"query\":\"ma\"") && rpcBody.contains("\"max\":20"), rpcBody)
    }

    @Test
    fun shortSearchMakesNoRequest() = runTest {
        assertTrue(social(emptyMap()).services.friends.search("m").isEmpty())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun usernameTakenMapsToUsernameTaken() = runTest {
        val social = social(
            mapOf(
                "/rest/v1/profiles" to listOf(
                    409 to """{"code":"23505","message":"duplicate key value violates unique constraint \"profiles_username_key\"","details":null,"hint":null}""",
                ),
            )
        )
        val e = assertFailsWith<SocialException> { social.services.profiles.createProfile("bruno", "Bruno") }
        assertEquals(SocialException.Kind.USERNAME_TAKEN, e.kind)
    }

    @Test
    fun networkFailureIsOffline() = runTest {
        val engine = MockEngine { throw IOException("no route to host") }
        val social = SupabaseSocial(supabaseClient(SocialConfig(baseUrl, "anon-key"), engine, persistSession = false), currentUserId = { "me" })
        val e = assertFailsWith<SocialException> { social.services.friends.friends() }
        assertEquals(SocialException.Kind.OFFLINE, e.kind)
    }

    @Test
    fun avatarUrlBuiltFromPath() = runTest {
        val social = social(
            mapOf(
                "/rest/v1/profiles" to listOf(
                    200 to """[{"id":"id-bruno","username":"bruno","display_name":"Bruno","avatar_path":"id-bruno/avatar-1.jpg","visibility":"public"}]""",
                ),
            )
        )
        assertEquals(
            "$baseUrl/storage/v1/object/public/avatars/id-bruno/avatar-1.jpg",
            social.services.profiles.person("id-bruno")?.avatarUrl,
        )
    }

    @Test
    fun hiddenPersonIsNull() = runTest {
        val social = social(mapOf("/rest/v1/profiles" to listOf(200 to "[]")))
        assertEquals(null, social.services.profiles.person("id-blocker"))
    }

    private fun coverObjects(range: IntRange) = range.joinToString(",", "[", "]") {
        """{"name":"b$it.jpg","id":"id-$it","updated_at":"2026-11-09T10:00:00Z","created_at":"2026-11-09T10:00:00Z",""" +
            """"last_accessed_at":"2026-11-09T10:00:00Z","metadata":{}}"""
    }

    @Test
    fun deleteAccountRemovesCoverPhotosBeforeTheAccount() = runTest {
        val social = social(
            mapOf(
                "/rest/v1/profiles" to listOf(200 to """[{"id":"me","username":"ana","display_name":"Ana","avatar_path":"me/avatar-1.jpg","visibility":"friends"}]"""),
                // 103 photos: a full page of 100, then 3.
                "/storage/v1/object/list/covers" to listOf(200 to coverObjects(1..100), 200 to coverObjects(101..103)),
                "/storage/v1/object/covers" to listOf(200 to "[]", 200 to "[]"),
                "/rest/v1/rpc/delete_my_account" to listOf(204 to ""),
            ),
        )

        social.services.profiles.deleteAccount()

        val paths = requests.map { it.first.method.value + " " + it.first.url.encodedPath }
        val rpc = paths.indexOf("POST /rest/v1/rpc/delete_my_account")
        assertTrue(rpc >= 0, paths.toString())
        val lists = paths.indices.filter { paths[it] == "POST /storage/v1/object/list/covers" }
        val removals = paths.indices.filter { paths[it] == "DELETE /storage/v1/object/covers" }
        assertEquals(2, lists.size, paths.toString())
        assertEquals(2, removals.size, paths.toString())
        assertTrue((lists + removals).all { it < rpc }, paths.toString())
        // Listed in the user's folder, removed by full path, at most 100 at a time.
        assertTrue(requests[lists[0]].second.replace(" ", "").contains("\"prefix\":\"me\""), requests[lists[0]].second)
        val removed = removals.flatMap { i ->
            Json.parseToJsonElement(requests[i].second).jsonObject.getValue("prefixes").jsonArray.map { it.jsonPrimitive.content }
        }
        assertEquals((1..103).map { "me/b$it.jpg" }, removed)
        assertEquals(100, Json.parseToJsonElement(requests[removals[0]].second).jsonObject.getValue("prefixes").jsonArray.size)
    }

    @Test
    fun deletingTheAccountRemovesThePublicCopiesToo() = runTest {
        val social = social(
            mapOf(
                "/storage/v1/object/list/covers" to listOf(200 to coverObjects(1..1)),
                "/storage/v1/object/list/shared-covers" to listOf(200 to coverObjects(2..3)),
                "/rest/v1/rpc/delete_my_account" to listOf(204 to ""),
            ),
        )
        social.services.profiles.deleteAccount()
        val paths = requests.map { it.first.method.value + " " + it.first.url.encodedPath }
        val removal = paths.indexOf("DELETE /storage/v1/object/shared-covers")
        assertTrue(removal in 0..<paths.indexOf("POST /rest/v1/rpc/delete_my_account"), paths.toString())
        assertEquals(listOf("me/b2.jpg", "me/b3.jpg"), prefixes(requests[removal].second))
    }

    @Test
    fun theAccountStaysWhenItsPublicCopiesCannotBeRemoved() = runTest {
        val social = social(mapOf("/storage/v1/object/list/shared-covers" to listOf(500 to """{"message":"broken"}""")))
        assertFailsWith<SocialException> { social.services.profiles.deleteAccount() }
        assertTrue(requests.none { it.first.url.encodedPath.endsWith("delete_my_account") })
    }

    private fun prefixes(body: String) =
        Json.parseToJsonElement(body).jsonObject.getValue("prefixes").jsonArray.map { it.jsonPrimitive.content }

    @Test
    fun thePhotosStayWhenTheirPublicCopiesCannotBeRemoved() = runTest {
        val social = social(
            mapOf(
                "/storage/v1/object/list/covers" to listOf(200 to coverObjects(1..1)),
                "/storage/v1/object/list/shared-covers" to listOf(500 to """{"message":"broken"}"""),
            ),
        )
        assertFailsWith<SocialException> { social.services.profiles.deleteAccount() }
        assertTrue(requests.none { it.first.url.encodedPath == "/storage/v1/object/covers" })
    }

    @Test
    fun whetherAPublicCopyIsThere() = runTest {
        val covers = social(
            mapOf("/storage/v1/object/list/shared-covers" to listOf(200 to coverObjects(1..12), 200 to coverObjects(11..12))),
        ).services.sharedCovers!!
        assertTrue(covers.exists("b1"))
        assertTrue(requests.last().second.replace(" ", "").contains("\"search\":\"b1.jpg\""), requests.last().second)
        assertFalse(covers.exists("b1"))
    }

    @Test
    fun outdatedPublicCopiesAreListed() = runTest {
        val covers = social(mapOf("/rest/v1/rpc/my_outdated_photo_copies" to listOf(200 to """["b1"]"""))).services.sharedCovers!!
        assertEquals(listOf("b1"), covers.outdated())
    }

    @Test
    fun publicCopiesNothingUsesAreRemovedAHundredAtATime() = runTest {
        val covers = social(
            mapOf("/rest/v1/rpc/my_unused_shared_covers" to listOf(200 to (1..103).joinToString(",", "[", "]") { "\"me/b$it.jpg\"" }, 200 to "[]")),
        ).services.sharedCovers!!
        covers.removeUnused()
        val removals = requests.filter { it.first.url.encodedPath == "/storage/v1/object/shared-covers" }.map { prefixes(it.second) }
        assertEquals(listOf(100, 3), removals.map { it.size })
        assertEquals((1..103).map { "me/b$it.jpg" }, removals.flatten())
        // Nothing left: nothing is removed.
        requests.clear()
        covers.removeUnused()
        assertEquals(1, requests.size)
    }

    @Test
    fun aFailedCleanUpIsLeftForTheNextStart() = runTest {
        val path = "/rest/v1/rpc/my_unused_shared_covers"
        val covers = social(
            mapOf(
                path to listOf(
                    404 to """{"code":"PGRST202","message":"Could not find the function","details":null,"hint":null}""",
                    500 to """{"code":"XX000","message":"broken","details":null,"hint":null}""",
                    200 to """["me/b1.jpg"]""",
                ),
                "/storage/v1/object/shared-covers" to listOf(500 to """{"message":"broken"}"""),
            ),
        ).services.sharedCovers!!
        repeat(3) { covers.removeUnused() }
        assertEquals(4, requests.size)
    }

    @Test
    fun deleteAccountWithoutCoverPhotosRemovesNothing() = runTest {
        val social = social(mapOf("/rest/v1/rpc/delete_my_account" to listOf(204 to "")))
        social.services.profiles.deleteAccount()
        val paths = requests.map { it.first.method.value + " " + it.first.url.encodedPath }
        assertTrue("POST /storage/v1/object/list/covers" in paths, paths.toString())
        assertTrue(paths.none { it == "DELETE /storage/v1/object/covers" }, paths.toString())
        assertEquals("POST /rest/v1/rpc/delete_my_account", paths.last())
    }

    @Test
    fun disabledConfigMeansNoSocial() {
        assertFalse(SocialConfig("", "").enabled)
        assertFalse(SocialConfig("https://x.supabase.co", " ").enabled)
        assertTrue(SocialConfig("https://x.supabase.co", "key").enabled)
    }

    private fun bodyOf(path: String) = requests.single { it.first.url.encodedPath == path }.second.replace(" ", "")

    private val book = PublicBookState("s1", "9789726084884", "T", "A", null, ReadingStatus.WISHLIST, null, null, "")

    @Test
    fun publishSendsBookAndBefore() = runTest {
        val social = social(mapOf("/rest/v1/rpc/publish_book" to listOf(204 to "")))
        social.services.activity.publish(book.copy(finishedOn = 9), book.copy(status = ReadingStatus.READ, rating = 3))
        val body = Json.parseToJsonElement(bodyOf("/rest/v1/rpc/publish_book"))
        val expected = Json.parseToJsonElement(
            """{"book":{"id":"s1","isbn":"9789726084884","title":"T","authors":"A","cover_url":null,"status":"to_buy",
               |"rating":null,"progress":null,"review":"","blurb":null,"pages":null,"current_page":null,"finished_on":9},
               |"before":{"status":"read","rating":3,"progress":null,"review":""}}""".trimMargin()
        )
        assertEquals(expected, body)
    }

    @Test
    fun publishWithoutBeforeSendsNull() = runTest {
        val social = social(mapOf("/rest/v1/rpc/publish_book" to listOf(204 to "")))
        social.services.activity.publish(book.copy(status = ReadingStatus.READING, progress = 40), null)
        val body = Json.parseToJsonElement(bodyOf("/rest/v1/rpc/publish_book")).jsonObject
        assertEquals(JsonNull, body["before"])
        assertEquals("reading", body["book"]!!.jsonObject["status"]!!.jsonPrimitive.content)
        assertEquals(40, body["book"]!!.jsonObject["progress"]!!.jsonPrimitive.int)
    }

    @Test
    fun unpublishSendsId() = runTest {
        val social = social(mapOf("/rest/v1/rpc/unpublish_book" to listOf(204 to "")))
        social.services.activity.unpublish("s1")
        assertEquals("""{"id":"s1"}""", bodyOf("/rest/v1/rpc/unpublish_book"))
    }

    @Test
    fun feedSendsScopeAndCursor() = runTest {
        val social = social(mapOf("/rest/v1/rpc/feed_v3" to listOf(200 to "[]")))
        val page = social.services.activity.feed(FeedScope.EVERYONE, FeedCursor(Instant.parse("2026-11-02T10:00:00Z"), 7))
        val body = Json.parseToJsonElement(bodyOf("/rest/v1/rpc/feed_v3")).jsonObject
        assertEquals("everyone", body["scope"]!!.jsonPrimitive.content)
        assertEquals(Instant.parse("2026-11-02T10:00:00Z"), Instant.parse(body["before_time"]!!.jsonPrimitive.content))
        assertEquals(7L, body["before_id"]!!.jsonPrimitive.long)
        assertEquals(20, body["max"]!!.jsonPrimitive.int)
        assertTrue(page.entries.isEmpty())
        assertNull(page.next)
    }

    private fun feedRow(id: Long, kind: String = "finished", review: String? = null) =
        """{"id":$id,"kind":"$kind","rating":${if (kind == "rated") 4 else null},"progress":null,
           |"created_at":"2026-11-02T10:${(id % 60).toString().padStart(2, '0')}:00+00:00",
           |"actor_id":"id-bruno","username":"bruno","display_name":"Bruno","avatar_path":"id-bruno/avatar-1.jpg",
           |"book_id":"s$id","isbn":null,"title":"Book $id","authors":"A","cover_url":null,
           |"review":${review?.let { "\"$it\"" }},"like_count":2,"liked_by_me":true}""".trimMargin()

    @Test
    fun feedRowsMapToEntries() = runTest {
        val rows = (40L downTo 21L).map { feedRow(it, kind = if (it == 40L) "reviewed" else "rated", review = if (it == 40L) "Great" else null) }
        val social = social(mapOf("/rest/v1/rpc/feed_v3" to listOf(200 to rows.joinToString(",", "[", "]"))))
        val page = social.services.activity.feed(FeedScope.FRIENDS)
        val first = page.entries.first()
        assertEquals(ActivityKind.REVIEWED, first.kind)
        assertEquals("Great", first.review)
        assertEquals("bruno", first.actor.username)
        assertEquals("$baseUrl/storage/v1/object/public/avatars/id-bruno/avatar-1.jpg", first.actor.avatarUrl)
        assertEquals(FeedBook("s40", null, "Book 40", "A", null), first.book)
        assertEquals(2, first.likeCount)
        assertTrue(first.likedByMe)
        assertEquals(ActivityKind.RATED, page.entries[1].kind)
        assertEquals(4, page.entries[1].rating)
        assertNull(page.entries[1].review)
        assertEquals(FeedCursor(Instant.parse("2026-11-02T10:21:00Z"), 21), page.next)
        assertEquals("friends", Json.parseToJsonElement(bodyOf("/rest/v1/rpc/feed_v3")).jsonObject["scope"]!!.jsonPrimitive.content)
    }

    @Test
    fun publishSendsBlurbAndPages() = runTest {
        val social = social(mapOf("/rest/v1/rpc/publish_book" to listOf(204 to "")))
        social.services.activity.publish(book.copy(status = ReadingStatus.READING, blurb = "Blimunda.", pages = 464, currentPage = 93), null)
        val sent = Json.parseToJsonElement(bodyOf("/rest/v1/rpc/publish_book")).jsonObject["book"]!!.jsonObject
        assertEquals("Blimunda.", sent["blurb"]!!.jsonPrimitive.content)
        assertEquals(464, sent["pages"]!!.jsonPrimitive.int)
        assertEquals(93, sent["current_page"]!!.jsonPrimitive.int)
    }

    @Test
    fun feedReadsBookExtras() = runTest {
        val row = feedRow(5).dropLast(1) + ""","book_blurb":"Uma sátira.","book_pages":344,"book_current_page":182}"""
        val social = social(mapOf("/rest/v1/rpc/feed_v3" to listOf(200 to "[$row]")))
        val book = social.services.activity.feed(FeedScope.FRIENDS).entries.single().book
        assertEquals(FeedBook("s5", null, "Book 5", "A", null, blurb = "Uma sátira.", pages = 344, currentPage = 182), book)
    }

    @Test
    fun friendsReadingParsed() = runTest {
        val row = """{"actor_id":"id-bruno","username":"bruno","display_name":"Bruno","avatar_path":null,"book_id":"s1",
            |"isbn":"9789722036504","title":"A Relíquia","authors":"Eça de Queirós","cover_url":null,"pages":344,
            |"current_page":137,"progress":40,"updated_at":"2026-11-08T10:00:00+00:00"}""".trimMargin()
        val social = social(mapOf("/rest/v1/rpc/friends_reading" to listOf(200 to "[$row]")))
        val reading = social.services.activity.friendsReading().single()
        assertEquals("bruno", reading.person.username)
        assertEquals(FeedBook("s1", "9789722036504", "A Relíquia", "Eça de Queirós", null, pages = 344, currentPage = 137), reading.book)
        assertEquals(40, reading.progress)
        assertEquals(Instant.parse("2026-11-08T10:00:00Z"), reading.updatedAt)
    }

    @Test
    fun friendsWithBookParsed() = runTest {
        val rows = """[{"actor_id":"id-bruno","username":"bruno","display_name":"Bruno","avatar_path":null,"status":"read",
            |"rating":5,"progress":100,"review":"Uma sátira deliciosa"},
            |{"actor_id":"id-dora","username":"dora","display_name":"Dora","avatar_path":null,"status":"did_not_finish",
            |"rating":null,"progress":40,"review":""},
            |{"actor_id":"id-fred","username":"fred","display_name":"Fred","avatar_path":null,"status":"to_buy",
            |"rating":null,"progress":null,"review":""}]""".trimMargin()
        val social = social(mapOf("/rest/v1/rpc/friends_with_book" to listOf(200 to rows)))
        val friends = social.services.activity.friendsWithBook("9789722039994")
        assertEquals(listOf(ReadingStatus.READ, ReadingStatus.DID_NOT_FINISH, ReadingStatus.WISHLIST), friends.map { it.status })
        assertEquals("Uma sátira deliciosa", friends[0].review)
        assertEquals(5, friends[0].rating)
        assertEquals("""{"p_isbn":"9789722039994"}""", bodyOf("/rest/v1/rpc/friends_with_book"))
    }

    @Test
    fun feedKeepsBrainshelfDaysAndDropsUnreadableOnes() = runTest {
        fun day(id: Long, marks: String) =
            """{"id":$id,"kind":"brainshelf_day","created_at":"2026-12-20T21:00:0${id}+00:00","actor_id":"id-bruno",
               |"username":"bruno","display_name":"Bruno","avatar_path":null,"like_count":0,"liked_by_me":false,
               |"review_summary":{"date":"2026-12-20","number":9,"marks":$marks,"score":30,"streak":0}}""".trimMargin()
        val social = social(mapOf("/rest/v1/rpc/feed_v3" to listOf(200 to "[${day(2, "[\"solved\"]")},${day(1, "[\"lucky\"]")}]")))
        val entries = social.services.activity.feed(FeedScope.FRIENDS).entries
        assertEquals(listOf(2L), entries.map { it.id })
        assertEquals(ActivityKind.BRAINSHELF_DAY, entries.single().kind)
    }

    @Test
    fun personActivitySendsPerson() = runTest {
        val social = social(mapOf("/rest/v1/rpc/person_activity_v3" to listOf(200 to "[${feedRow(1)}]")))
        val page = social.services.activity.personActivity("id-bruno")
        assertEquals(1, page.entries.size)
        assertNull(page.next)
        assertEquals("id-bruno", Json.parseToJsonElement(bodyOf("/rest/v1/rpc/person_activity_v3")).jsonObject["person"]!!.jsonPrimitive.content)
    }

    @Test
    fun likeOwnMapsToNotAvailable() = runTest {
        val social = social(
            mapOf("/rest/v1/rpc/like" to listOf(400 to """{"code":"P0002","message":"entry not available","details":null,"hint":null}"""))
        )
        val e = assertFailsWith<SocialException> { social.services.activity.like(12) }
        assertEquals(SocialException.Kind.NOT_AVAILABLE, e.kind)
        assertEquals("""{"activity":12}""", bodyOf("/rest/v1/rpc/like"))
    }

    @Test
    fun unlikeSendsActivity() = runTest {
        val social = social(mapOf("/rest/v1/rpc/unlike" to listOf(204 to "")))
        social.services.activity.unlike(12)
        assertEquals("""{"activity":12}""", bodyOf("/rest/v1/rpc/unlike"))
    }

    @Test
    fun likersMapToPeople() = runTest {
        val social = social(
            mapOf("/rest/v1/rpc/likers" to listOf(200 to """[{"id":"id-ana","username":"ana","display_name":"Ana","avatar_path":null}]"""))
        )
        assertEquals(listOf(Person("id-ana", "ana", "Ana", null)), social.services.activity.likers(12))
    }

    @Test
    fun setShareActivityCallsRpcAndReturnsProfile() = runTest {
        val social = social(
            mapOf(
                "/rest/v1/rpc/set_share_activity" to listOf(204 to ""),
                "/rest/v1/profiles" to listOf(
                    200 to """[{"id":"me","username":"me","display_name":"Me","avatar_path":null,"visibility":"friends","share_activity":false}]""",
                ),
            )
        )
        val profile = social.services.profiles.setShareActivity(false)
        assertFalse(profile.shareActivity)
        assertEquals("""{"enabled":false}""", bodyOf("/rest/v1/rpc/set_share_activity"))
    }

    @Test
    fun personCarriesVisibility() = runTest {
        val social = social(
            mapOf(
                "/rest/v1/profiles" to listOf(
                    200 to """[{"id":"id-carla","username":"carla","display_name":"Carla","avatar_path":null,"visibility":"public"}]""",
                ),
            )
        )
        assertEquals(Visibility.PUBLIC, social.services.profiles.person("id-carla")?.visibility)
    }

    @Test
    fun reportSendsActivity() = runTest {
        val social = social(mapOf("/rest/v1/reports" to listOf(201 to "")))
        social.services.safety.report("id-bruno", ReportReason.SPAM, null, activityId = 12)
        assertTrue(bodyOf("/rest/v1/reports").contains("\"activity\":12"), bodyOf("/rest/v1/reports"))
    }

    @Test
    fun markingSuggestionsSeenSendsTheIdsShown() = runTest {
        val social = social(mapOf("/rest/v1/rpc/mark_book_suggestions_seen" to listOf(200 to "null")))
        social.services.activity.markSuggestionsSeen(listOf(2L, 1L))
        assertTrue(bodyOf("/rest/v1/rpc/mark_book_suggestions_seen").replace(" ", "").contains("\"ids\":[2,1]"))
    }

    private val card = com.mcosta.mybooks.domain.ReviewCardData(
        year = 2026, books = 1, pages = 300, average = null, goal = null, favourites = emptyList(), longest = null,
        shortest = null, busiestMonth = null, topAuthor = null, first = "Ulysses", latest = null, mosaic = emptyList(),
    )

    @Test
    fun publishingAYearInReviewSendsItsCard() = runTest {
        val social = social(mapOf("/rest/v1/rpc/publish_year_review" to listOf(200 to "7")))
        assertEquals(7L, social.services.activity.publishYearReview(card))
        val body = Json.parseToJsonElement(bodyOf("/rest/v1/rpc/publish_year_review")).jsonObject
        assertEquals("2026", body["p_year"]!!.jsonPrimitive.content)
        assertEquals("Ulysses", body["p_summary"]!!.jsonObject["first"]!!.jsonPrimitive.content)
    }

    @Test
    fun publishingWhileNotSharingSaysSo() = runTest {
        val social = social(
            mapOf("/rest/v1/rpc/publish_year_review" to listOf(400 to """{"code":"P0403","message":"sharing_off","details":null,"hint":null}""")),
        )
        val e = assertFailsWith<SocialException> { social.services.activity.publishYearReview(card) }
        assertEquals(SocialException.Kind.SHARING_OFF, e.kind)
    }

    @Test
    fun communityNewsAsksSinceWhen() = runTest {
        val social = social(mapOf("/rest/v1/rpc/community_news" to listOf(200 to "[]")))
        assertEquals(emptyList(), social.services.activity.communityNews(kotlin.time.Instant.parse("2026-12-01T00:00:00Z")))
        assertEquals("2026-12-01T00:00:00Z", Json.parseToJsonElement(bodyOf("/rest/v1/rpc/community_news")).jsonObject["since"]!!.jsonPrimitive.content)
    }

    @Test
    fun communityNewsSaysWhoCameThroughMyLink() = runTest {
        val row = """{"kind":"accepted","person_id":"r","username":"rui","display_name":"Rui","at":"2026-12-28T10:00:00Z","from_link":true}"""
        val social = social(mapOf("/rest/v1/rpc/community_news" to listOf(200 to "[$row]")))
        assertTrue(social.services.activity.communityNews(kotlin.time.Instant.parse("2026-12-01T00:00:00Z")).single().fromLink)
    }

    @Test
    fun myInvitationLinkAndANewOne() = runTest {
        val row = """[{"code":"abc","expires_at":"2027-01-26T12:00:00Z"}]"""
        val social = social(mapOf("/rest/v1/rpc/my_friend_link" to listOf(200 to row)))
        assertEquals(InviteLink("abc", kotlin.time.Instant.parse("2027-01-26T12:00:00Z")), social.services.friends.inviteLink(fresh = true))
        assertEquals("""{"fresh":true}""", bodyOf("/rest/v1/rpc/my_friend_link"))
    }

    @Test
    fun onlyMyOwnLinksFriendsAreMarked() = runTest {
        fun friendship(from: String, to: String, link: Boolean) =
            """{"requester":"$from","addressee":"$to","status":"accepted","responded_at":"2026-12-28T10:00:00Z","from_link":$link}"""
        fun profile(id: String) = """{"id":"$id","username":"$id","display_name":"$id"}"""
        val social = social(
            mapOf(
                "/rest/v1/friendships" to listOf(200 to listOf(friendship("me", "rui", true), friendship("ana", "me", true), friendship("me", "eva", false)).joinToString(",", "[", "]")),
                "/rest/v1/profiles" to listOf(200 to listOf("rui", "ana", "eva").joinToString(",", "[", "]") { profile(it) }),
            ),
        )
        assertEquals(
            listOf("ana" to null, "eva" to null, "rui" to kotlin.time.Instant.parse("2026-12-28T10:00:00Z")),
            social.services.friends.friends().map { it.id to it.fromMyLinkAt },
        )
    }

    @Test
    fun oneActivityByItsIdOrNullWhenNotVisible() = runTest {
        val social = social(mapOf("/rest/v1/rpc/activity_entry_v3" to listOf(200 to "[${feedRow(42)}]", 200 to "[]")))
        assertEquals(42L, social.services.activity.activityEntry(42)?.id)
        assertEquals("42", Json.parseToJsonElement(bodyOf("/rest/v1/rpc/activity_entry_v3")).jsonObject["p_id"]!!.jsonPrimitive.content)
        assertEquals(null, social.services.activity.activityEntry(43))
    }

    @Test
    fun theSuggestionLimitMapsToTooMany() = runTest {
        val social = social(
            mapOf("/rest/v1/rpc/suggest_book" to listOf(400 to """{"code":"P0429","message":"too many","details":null,"hint":null}""")),
        )
        val e = assertFailsWith<SocialException> {
            social.services.activity.suggestBook(com.mcosta.mybooks.social.model.FeedBook("s", null, "T", "A", null), listOf("id-bruno"), "")
        }
        assertEquals(SocialException.Kind.TOO_MANY, e.kind)
    }

    @Test
    fun sharedBooksMissingTheirPhoto() = runTest {
        val path = "/rest/v1/rpc/my_shared_books_missing_photo"
        val covers = social(
            mapOf(
                path to listOf(
                    200 to """["b1","b2"]""",
                    // The server doesn't have the list yet.
                    404 to """{"code":"PGRST202","message":"Could not find the function public.my_shared_books_missing_photo","details":null,"hint":null}""",
                    500 to """{"code":"XX000","message":"broken","details":null,"hint":null}""",
                ),
            )
        ).services.sharedCovers!!
        assertEquals(listOf("b1", "b2"), covers.missing())
        assertEquals(emptyList(), covers.missing())
        assertFailsWith<SocialException> { covers.missing() }
    }

    @Test
    fun invalidDataMapsToRejected() = runTest {
        val social = social(
            mapOf("/rest/v1/rpc/publish_book" to listOf(400 to """{"code":"22023","message":"invalid book","details":null,"hint":null}"""))
        )
        val e = assertFailsWith<SocialException> { social.services.activity.publish(book, null) }
        assertEquals(SocialException.Kind.REJECTED, e.kind)
    }
}
