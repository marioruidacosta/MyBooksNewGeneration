package com.mcosta.mybooks

import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.share.ClubGone
import com.mcosta.mybooks.social.ClubsService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.SocialException
import com.mcosta.mybooks.social.model.Club
import com.mcosta.mybooks.social.model.ClubMember
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.ClubPick
import com.mcosta.mybooks.social.model.ClubProgress
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.MyClubs
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.ProgressKind
import com.mcosta.mybooks.social.model.Reading
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.social.clubs.ClubLibrary
import com.mcosta.mybooks.ui.social.clubs.ClubViewModel
import com.mcosta.mybooks.ui.social.clubs.ClubsViewModel
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** A server whose club and list a test can change; it notes what was asked in [calls] and fails what is in [fails]. */
class TestClubs(var club: Club = aClub(), var mine: MyClubs = MyClubs()) : ClubsService {
    val calls = mutableListOf<String>()
    val fails = mutableMapOf<String, SocialException.Kind>()
    var suggested = true

    /** The book last suggested or started, as it was sent. */
    var sent: FeedBook? = null

    private fun note(name: String, vararg what: Any?) {
        calls += (listOf(name) + what).joinToString(" ")
        fails[name]?.let { throw SocialException(it, "") }
    }

    override suspend fun mine(): MyClubs = mine.also { fails["mine"]?.let { throw SocialException(it, "") } }
    override suspend fun page(id: Long): Club = club.also { fails["page"]?.let { throw SocialException(it, "") } }
    override suspend fun start(name: String, friends: List<String>): Long = 9L.also { note("start", name, friends) }
    override suspend fun invite(id: Long, friends: List<String>): Int = friends.size.also { note("invite", friends) }
    override suspend fun answer(id: Long, join: Boolean) = note("answer", id, join)
    override suspend fun rename(id: Long, name: String) = note("rename", name)
    override suspend fun remove(id: Long, personId: String) = note("remove", personId)
    override suspend fun leave(id: Long) = note("leave")
    override suspend fun close(id: Long) = note("close")
    override suspend fun suggest(id: Long, book: FeedBook): Boolean = suggested.also { sent = book; note("suggest", book.title) }
    override suspend fun removeSuggestion(bookId: Long) = note("removeSuggestion", bookId)
    override suspend fun vote(bookId: Long, like: Boolean?) = note("vote", bookId, like)
    override suspend fun news(since: Instant): List<ClubNews> = emptyList()
    override suspend fun startBook(id: Long, what: ClubPick, finish: LocalDate?): Long = 9L.also {
        sent = (what as? ClubPick.Other)?.book
        note("startBook", if (what is ClubPick.Other) what.book.title else (what as ClubPick.Suggested).id, finish)
    }
    override suspend fun finishBook(bookId: Long) = note("finishBook", bookId)
    override suspend fun readLater(bookId: Long) = note("readLater", bookId)
    override suspend fun setFinish(bookId: Long, finish: LocalDate?) = note("setFinish", bookId, finish)
    override suspend fun openBook(bookId: Long, copy: String?) = note("openBook", bookId, copy)
    override suspend fun showProgress(bookId: Long, show: Boolean) = note("showProgress", bookId, show)
}

val me = Person("me", "maria", "Maria", null)
val ana = Person("ana", "ana", "Ana", null)
val rui = Person("rui", "rui", "Rui", null)

fun aBook(title: String, authors: String = "Someone", pages: Int? = null) = FeedBook("", null, title, authors, null, pages = pages)

/** A club I organise unless told otherwise, with Ana in it. */
fun aClub(
    vararg readings: Reading,
    organiser: Boolean = true,
    members: List<ClubMember> = listOf(ClubMember(me, true, organiser), ClubMember(ana, true, !organiser)),
) = Club(1, "Tuesday", organiser, members, readings.toList())

fun reading(
    title: String = "Stoner", id: Long = 5, finishBy: LocalDate? = null, copy: String? = "mine", excluded: Boolean = false, shown: Boolean = false,
    progress: Map<String, ClubProgress> = mapOf("me" to ClubProgress(ProgressKind.READING, 47)), authors: String = "Someone",
) = Reading(id, aBook(title, authors), finishBy, Instant.parse("2025-12-20T12:00:00Z"), opened = true, copy, excluded, shown, progress)

fun emma(copy: String? = "mine", progress: Map<String, ClubProgress> = emptyMap()) = reading("Emma", 6, copy = copy, progress = progress)

/** My library, all saved on the server. */
class TestClubLibrary(private var books: List<Book>) : ClubLibrary {
    /** Books with these [titles], numbered from 1. */
    constructor(vararg titles: String) : this(titles.mapIndexed { i, title -> Book(id = i + 1L, title = title, authors = "Someone") })

    override suspend fun sync() = Unit
    override suspend fun books(): List<Book> = books
    override suspend fun uuidOf(id: Long): String = "uuid$id"
    override suspend fun copyOf(uuid: String): Book? = books.find { "uuid${it.id}" == uuid }
    override suspend fun add(book: FeedBook, status: ReadingStatus): Long = 77L.also {
        books += Book(id = it, title = book.title, authors = book.authors, status = status)
    }

    /** The shared copies of my cover photos, by the book's id; a book marked "Don't share this book" has none. */
    var coverCopies: Map<Long, String> = emptyMap()
    override suspend fun coverCopy(id: Long): String? = coverCopies[id]

    /** Books marked "Don't share this book" whose cover is a photo. */
    var heldBack: Set<Long> = emptySet()
    override suspend fun holdsCoverBack(id: Long): Boolean = id in heldBack
    override suspend fun privateCoverCopy(id: Long, club: Long): String = "shared-covers/me/$id.jpg"
    override suspend fun tidyCovers(account: String, gone: ClubGone) = Unit
}

private fun friends(vararg people: Person) = fake<FriendsService> { name -> if (name == "friends") people.toList() else throw IllegalStateException("offline") }

fun clubsViewModel(clubs: TestClubs, vararg people: Person) =
    ClubsViewModel(clubs, friends(*people), TestSocial(SessionState.SignedIn("me", "me@example.com")).auth)

fun clubViewModel(clubs: TestClubs, library: ClubLibrary = TestClubLibrary(), vararg people: Person) =
    ClubViewModel(clubs, friends(*people), library, search = { listOf(foundBook(it)) }, me = "me", id = 1)

private fun foundBook(query: String) =
    AuthorBook("Found $query", "Someone Else", 1999, null, null, null, null, 200)
