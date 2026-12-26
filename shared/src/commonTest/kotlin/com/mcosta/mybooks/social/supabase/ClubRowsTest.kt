package com.mcosta.mybooks.social.supabase

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.social.ClubsService
import com.mcosta.mybooks.social.SocialConfig
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.model.ClubInvitation
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.ClubSummary
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The same answers and arguments as the website's `clubs/api.test.ts`. */
class ClubRowsTest : MainDispatcherTest() {
    private val base = "https://test.supabase.co"
    private var last: Pair<String, String>? = null

    /** A server that answers every call with [json], and keeps the last function called and its arguments. */
    private fun clubs(json: String, status: Int = 200): ClubsService {
        val engine = MockEngine { request ->
            last = request.url.encodedPath.substringAfterLast('/') to (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
            respond(json, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return SupabaseSocial(supabaseClient(SocialConfig(base, "anon-key"), engine, persistSession = false), currentUserId = { "me" }).services.clubs!!
    }

    private fun assertCalled(function: String, args: String) {
        assertEquals(function, last?.first)
        assertEquals(Json.parseToJsonElement(args), Json.parseToJsonElement(last!!.second))
    }

    private val stoner =
        """{"isbn":"9781590171998","title":"Stoner","authors":"John Williams","cover_url":"https://covers/1.jpg","pages":288,"blurb":null}"""
    private fun person(id: String, avatar: String = "\"a/1.jpg\"") = """{"id":"$id","username":"ana","display_name":"Ana","avatar_path":$avatar}"""
    private fun book(id: Long) = FeedBook("club:$id", "9781590171998", "Stoner", "John Williams", "https://covers/1.jpg", null, 288)
    private val ana = Person("a", "ana", "Ana", "$base/storage/v1/object/public/avatars/a/1.jpg")

    @Test
    fun readsMyClubsAndInvitations() = runTest {
        val clubs = clubs(
            """{"clubs":[{"id":1,"name":"Tuesday","members":3,"title":"Stoner","mine":{"kind":"reading","percent":47}},
                {"id":2,"name":"New","members":1,"title":null,"mine":null}],
                "invitations":[{"id":3,"name":"Night","members":2,"inviter":null}]}""",
        )
        val expected = MyClubs(
            listOf(ClubSummary(1, "Tuesday", 3, "Stoner", ClubProgress(ProgressKind.READING, 47)), ClubSummary(2, "New", 1, null, null)),
            listOf(ClubInvitation(3, "Night", 2, null)),
        )
        assertEquals(expected, clubs.mine())
        assertCalled("my_clubs", "{}")
    }

    @Test
    fun readsAClubPageAlsoWithFieldsAddedLater() = runTest {
        val clubs = clubs(
            """{"id":1,"name":"Tuesday","organiser":true,"added_later":{"x":1},
                "members":[
                  {"person":${person("a")},"state":"joined","organiser":true,"progress":{"kind":"finished","percent":100,"added_later":1}},
                  {"person":${person("b", "null")},"state":"joined","organiser":false,"progress":{"kind":"something new","percent":12}},
                  {"person":${person("c")},"state":"invited","organiser":false,"progress":null}],
                "current":{"id":5,"book":$stoner,"finish_by":"2027-01-31","opened":true,"copy":"mine","excluded":true,"shown":false,
                  "mine":{"kind":"finished","percent":100}},
                "suggestions":[{"id":6,"book":$stoner,"by":${person("a")}},{"id":7,"book":$stoner,"by":null}],
                "earlier":[{"id":8,"book":$stoner,"ended_at":"2026-12-01T00:00:00Z"}]}""",
        )
        val club = clubs.page(1)
        assertCalled("club_page", """{"p_club":1}""")
        assertEquals(listOf("a", "b", "c"), club.members.map { it.person.id })
        assertEquals(listOf(true, true, false), club.members.map { it.joined })
        assertEquals(listOf(true, false, false), club.members.map { it.organiser })
        // A kind this version doesn't know must not say more than the server meant.
        assertEquals(listOf(ClubProgress(ProgressKind.FINISHED, 100), ClubProgress(ProgressKind.HIDDEN), null), club.members.map { it.progress })
        assertEquals(ana, club.members[0].person)
        val current = club.current!!
        assertEquals(book(5), current.book)
        assertEquals(LocalDate(2027, 1, 31), current.finishBy)
        assertEquals(listOf(true, true, false), listOf(current.opened, current.excluded, current.shown))
        assertEquals("mine", current.copy)
        assertEquals(ClubProgress(ProgressKind.FINISHED, 100), current.mine)
        assertEquals(listOf(book(6) to ana, book(7) to null), club.suggestions.map { it.book to it.by })
        assertEquals(listOf(book(8)), club.earlier.map { it.book })
    }

    @Test
    fun readsAClubWithoutABook() = runTest {
        val clubs = clubs("""{"id":1,"name":"Tuesday","organiser":false,"members":[],"current":null,"suggestions":[],"earlier":[]}""")
        assertNull(clubs.page(1).current)
    }

    @Test
    fun sendsEachActionAsTheServerExpectsIt() = runTest {
        val clubs = clubs("9")
        assertEquals(9L, clubs.start(" Tuesday ", listOf("a")))
        assertCalled("start_club", """{"p_name":"Tuesday","p_friends":["a"]}""")
        assertEquals(9, clubs.invite(1, listOf("a", "b")))
        assertCalled("invite_to_club", """{"p_club":1,"p_friends":["a","b"]}""")
        clubs.answer(1, false)
        assertCalled("answer_club_invitation", """{"p_club":1,"p_join":false}""")
        clubs.rename(1, " Wednesday")
        assertCalled("rename_club", """{"p_club":1,"p_name":"Wednesday"}""")
        clubs.remove(1, "a")
        assertCalled("remove_from_club", """{"p_club":1,"p_person":"a"}""")
        clubs.leave(1)
        assertCalled("leave_club", """{"p_club":1}""")
        clubs.close(1)
        assertCalled("close_club", """{"p_club":1}""")
        clubs.removeSuggestion(6)
        assertCalled("remove_club_suggestion", """{"p_book":6}""")
        assertEquals(9L, clubs.startBook(1, ClubPick.Suggested(6), LocalDate(2027, 1, 31)))
        assertCalled("start_club_book", """{"p_club":1,"p_suggestion":6,"p_book":null,"p_finish":"2027-01-31"}""")
        clubs.startBook(1, ClubPick.Other(book(1)), null)
        assertCalled("start_club_book", """{"p_club":1,"p_suggestion":null,"p_book":$stoner,"p_finish":null}""")
        clubs.finishBook(5)
        assertCalled("finish_club_book", """{"p_book":5}""")
        clubs.setFinish(5, null)
        assertCalled("set_club_finish_date", """{"p_book":5,"p_finish":null}""")
        clubs.openBook(5, null)
        assertCalled("open_club_book", """{"p_book":5,"p_copy":null}""")
        clubs.showProgress(5, true)
        assertCalled("show_club_progress", """{"p_book":5,"p_show":true}""")
    }

    @Test
    fun suggestsABook() = runTest {
        val clubs = clubs("false")
        assertEquals(false, clubs.suggest(1, book(1)))
        assertCalled("suggest_club_book", """{"p_club":1,"p_book":$stoner}""")
    }

    @Test
    fun saysWhatKindOfFailureItWas() = runTest {
        val gone = clubs("""{"code":"P0002","message":"club not available","details":null,"hint":null}""", 400)
        assertEquals(SocialException.Kind.NOT_AVAILABLE, assertFailsWith<SocialException> { gone.page(1) }.kind)
        val full = clubs("""{"code":"P0429","message":"too many clubs","details":null,"hint":null}""", 400)
        assertEquals(SocialException.Kind.TOO_MANY, assertFailsWith<SocialException> { full.start("x", emptyList()) }.kind)
    }
}
