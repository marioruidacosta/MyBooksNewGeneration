package com.mcosta.mybooks.notifications

import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.ReviewCardData
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.BookSuggestion
import com.mcosta.mybooks.social.model.ClubNews
import com.mcosta.mybooks.social.model.CommunityNews
import com.mcosta.mybooks.social.model.CoverBook
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// The same cases as the webapp's notices.test.ts.
class NoticesTest {
    private val zone = TimeZone.UTC
    private fun at(text: String): Instant = LocalDateTime.parse(text).toInstant(zone)
    private val ana = Person("ana", "ana", "Ana", null)
    private val rui = Person("rui", "rui", "Rui", null)
    private val eva = Person("eva", "eva", "Eva", null)
    private val me = Person("me", "me", "Me", null)
    private val read2026 = Book(id = 1, title = "Stoner", status = ReadingStatus.READ, dateRead = at("2026-03-01T12:00").toEpochMilliseconds())
    private fun inputs(
        library: List<Book> = emptyList(), suggestions: List<BookSuggestion> = emptyList(), requests: List<Person> = emptyList(),
        news: List<CommunityNews> = emptyList(), feed: List<FeedEntry> = emptyList(), releases: Map<String, List<ReleaseBook>> = emptyMap(),
        favourites: List<String> = emptyList(), publishers: List<String> = emptyList(),
    ) = NoticeInputs(library, suggestions, requests, news, feed, "me", releases, favourites, publishers)
    private val empty = NoticeState()

    @Test
    fun theYearInReviewComesInItsLastWeek() {
        val lib = inputs(library = listOf(read2026))
        assertTrue(notices(lib, empty, at("2026-12-24T23:00"), zone).none { it.kind == NoticeKind.YEAR_REVIEW })
        val n = notices(lib, empty, at("2026-12-25T08:00"), zone).single { it.kind == NoticeKind.YEAR_REVIEW }
        assertEquals(Triple("year:2026", "Your 2026 in review is ready", NoticeTarget.YearReview(2026)), Triple(n.id, n.text, n.target))
        assertTrue(n.phone)
        // A year with no books read: nothing to review.
        assertTrue(notices(inputs(), empty, at("2026-12-28T08:00"), zone).isEmpty())
    }

    @Test
    fun whatHappensInMyClubs() {
        val invited = ClubNews(ClubNews.Kind.INVITED, 3, "Tuesday readers", "Rui", null, null, null, at("2026-12-04T10:00"))
        val solaris = CoverBook("Solaris", "Stanisław Lem", "https://c/s.jpg")
        val suggested = invited.copy(kind = ClubNews.Kind.SUGGESTED, bookId = 6, book = solaris, at = at("2026-12-03T10:00"))
        val news = listOf(
            suggested.copy(kind = ClubNews.Kind.STARTED, bookId = 5, book = solaris.copy(title = "Emma"), at = at("2026-12-02T10:00")), suggested, invited,
            invited.copy(club = 4, person = null, at = at("2026-12-01T10:00")),
        )
        val all = notices(inputs().copy(clubNews = news), empty, at("2026-12-06T10:00"), zone)
        fun ms(text: String) = at(text).toEpochMilliseconds()
        assertEquals(
            listOf(
                Triple("club-invite:3:${ms("2026-12-04T10:00")}", NoticeKind.CLUB_INVITE, "Rui invited you to Tuesday readers"),
                Triple("club-suggested:6", NoticeKind.CLUB_SUGGESTED, "Rui suggested \"Solaris\" in Tuesday readers"),
                Triple("club-started:5:${ms("2026-12-02T10:00")}", NoticeKind.CLUB_STARTED, "Tuesday readers started \"Emma\""),
                Triple("club-invite:4:${ms("2026-12-01T10:00")}", NoticeKind.CLUB_INVITE, "You're invited to Tuesday readers"),
            ),
            all.map { Triple(it.id, it.kind, it.text) },
        )
        assertEquals(listOf(NoticeTarget.Clubs, NoticeTarget.Club(3), NoticeTarget.Club(3), NoticeTarget.Clubs), all.map { it.target })
        assertTrue(all.all { it.phone })
        // A reading that starts is the club's news, not a person's.
        assertEquals(listOf("Rui", "Rui", null, null), all.map { it.who?.name })
        assertEquals(listOf(null, "Solaris", "Emma", null), all.map { it.book?.title })
        assertEquals("https://c/s.jpg", all[1].book?.cover)
        fun parts(n: Notice) = noticeParts(n.text, n.who, n.book, n.club)
        assertEquals(
            listOf(listOf("Rui", "Tuesday readers"), listOf("Rui", "Solaris", "Tuesday readers"), listOf("Tuesday readers", "Emma"), listOf("Tuesday readers")),
            all.map { n -> parts(n).filter { it.strong }.map { it.text } },
        )
        assertEquals(
            listOf("Rui invited you to Tuesday readers", "Rui suggested Solaris in Tuesday readers", "Tuesday readers started Emma", "You're invited to Tuesday readers"),
            all.map { n -> parts(n).joinToString("") { it.text } },
        )
        // On the phone the club's name stands above the text.
        assertEquals(
            listOf("Rui invited you to this book club", "Rui suggested Solaris", "The club started Emma", "You're invited to this book club").map { "Tuesday readers" to it },
            all.map { it.phoneWords() },
        )
    }

    @Test
    fun onThePhoneOtherNoticesStandUnderTheAppsName() {
        val request = notices(inputs(requests = listOf(ana)), empty, at("2026-12-06T10:00"), zone).single()
        assertEquals("Libravio" to "Ana wants to be friends", request.phoneWords())
    }

    @Test
    fun suggestionsRequestsLikesAndAcceptedRequests() {
        val s = BookSuggestion(9, rui, FeedBook("s", null, "Ensaio sobre a Cegueira", "José Saramago", null), "", at("2026-12-01T10:00"), seen = false)
        val news = listOf(
            CommunityNews(CommunityNews.Kind.LIKE, ana, 7, ActivityKind.FINISHED, "Os Maias", null, at("2026-12-02T10:00")),
            CommunityNews(CommunityNews.Kind.LIKE, rui, 8, ActivityKind.YEAR_REVIEW, null, 2026, at("2026-12-03T10:00")),
            CommunityNews(CommunityNews.Kind.ACCEPTED, eva, null, null, null, null, at("2026-12-04T10:00")),
        )
        val state = NoticeState(firstSeen = mapOf("request:ana" to at("2026-12-05T10:00")))
        val all = notices(inputs(suggestions = listOf(s), requests = listOf(ana), news = news), state, at("2026-12-06T10:00"), zone)
        assertEquals(
            listOf(
                "request:ana" to "Ana wants to be friends",
                "accepted:eva" to "Eva accepted your friend request",
                "like:8:rui" to "Rui liked your 2026 in review",
                "like:7:ana" to "Ana liked your activity on \"Os Maias\"",
                "suggestion:9" to "Rui suggested \"Ensaio sobre a Cegueira\"",
            ),
            all.map { it.id to it.text },
        )
        assertEquals(listOf(true, true, true, true, false), all.map { it.phone })
        assertEquals(listOf(NoticeTarget.People, NoticeTarget.Person("eva"), NoticeTarget.Activity(8), NoticeTarget.Activity(7), NoticeTarget.Suggestions), all.map { it.target })
    }

    @Test
    fun aFriendFromMyLinkNeverHadARequest() {
        val news = listOf(CommunityNews(CommunityNews.Kind.ACCEPTED, eva, null, null, null, null, at("2026-12-04T10:00"), fromLink = true))
        val n = notices(inputs(news = news), empty, at("2026-12-06T10:00"), zone).single()
        assertEquals("accepted:eva" to "Eva is your friend now, from your link", n.id to n.text)
    }

    private fun entry(id: Long, who: Person, time: String) = FeedEntry(
        id, who, ActivityKind.FINISHED, null, null, at(time), FeedBook("b$id", null, "T$id", "A", null), null, 0, false,
    )

    @Test
    fun friendsActivityIsOneLinePerDayInTheBellOnly() {
        val feed = listOf(
            entry(1, ana, "2026-12-06T20:00"), entry(2, rui, "2026-12-06T18:00"), entry(3, ana, "2026-12-06T09:00"),
            entry(4, eva, "2026-12-06T08:00"), entry(5, me, "2026-12-06T07:00"), entry(6, rui, "2026-12-05T10:00"),
        )
        val all = notices(inputs(feed = feed), empty, at("2026-12-07T10:00"), zone)
        assertEquals(
            listOf("friends:2026-12-06" to "Ana and 2 others: 4 updates", "friends:2026-12-05" to "Rui: 1 update"),
            all.map { it.id to it.text },
        )
        assertTrue(all.none { it.phone })
        // Each day opens the friends' feed at that day's newest entry.
        assertEquals(listOf(NoticeTarget.FriendsDay(1), NoticeTarget.FriendsDay(6)), all.map { it.target })
        val two = notices(inputs(feed = feed.take(2)), empty, at("2026-12-07T10:00"), zone).single()
        assertEquals("Ana and Rui: 2 updates", two.text)
    }

    @Test
    fun aStalledBookRemindsOnceAfterTwoWeeks() {
        val ulysses = Book(id = 3, title = "Ulysses", status = ReadingStatus.READING, currentPage = 120)
        val start = at("2026-12-01T10:00")
        var progress = trackProgress(listOf(ulysses), emptyMap(), start)
        assertEquals(ProgressSeen("120", start), progress["3"])
        val lib = inputs(library = listOf(ulysses))
        assertTrue(notices(lib, NoticeState(progress = progress), start + 13.days, zone).isEmpty())
        val n = notices(lib, NoticeState(progress = progress), start + 16.days, zone).single()
        assertEquals("No progress on \"Ulysses\" for 16 days", n.text)
        assertEquals(NoticeTarget.Book(3), n.target)
        // Moving on resets it: a new stall would be a new notice.
        progress = trackProgress(listOf(ulysses.copy(currentPage = 130)), progress, start + 17.days)
        assertTrue(notices(lib, NoticeState(progress = progress), start + 18.days, zone).isEmpty())
        // No page or percent at all is still tracked.
        assertEquals("-", trackProgress(listOf(ulysses.copy(currentPage = null)), emptyMap(), start)["3"]?.value)
        assertEquals("40%", trackProgress(listOf(ulysses.copy(currentPage = null, progressPercent = 40)), emptyMap(), start)["3"]?.value)
        // Only books being read.
        assertTrue(trackProgress(listOf(read2026), emptyMap(), start).isEmpty())
    }

    @Test
    fun favouriteAuthorsNewBooksIgnoringAccentsAndOrder() {
        fun r(id: String, title: String, vararg authors: String) = ReleaseBook(id = id, isbn = "", title = title, authors = authors.toList())
        val month = listOf(
            r("1", "Novo", "Cruz, Afonso"), r("2", "Outro", "Afonso Cruz"), r("3", "Mãe", "valter hugo mãe"),
            r("4", "Stoner", "Someone"), r("5", "Já tenho", "Afonso Cruz"),
        )
        val owned = Book(id = 9, title = "Já tenho", authors = "Afonso Cruz", status = ReadingStatus.READ)
        val n = notices(
            inputs(library = listOf(owned), releases = mapOf("2026-11" to month), favourites = listOf("Afonso Cruz", "Valter Hugo Mae")),
            empty, at("2026-12-07T10:00"), zone,
        ).single()
        assertEquals("authors:2026-11" to "3 new books by Afonso Cruz and Valter Hugo Mae", n.id to n.text)
        assertEquals(NoticeTarget.Releases("2026-11"), n.target)
        val one = notices(inputs(releases = mapOf("2026-11" to month.take(1)), favourites = listOf("Afonso Cruz")), empty, at("2026-12-07T10:00"), zone).single()
        assertEquals("1 new book by Afonso Cruz", one.text)
        val many = notices(
            inputs(releases = mapOf("2026-11" to month.take(3) + r("6", "X", "Eça de Queirós")), favourites = listOf("Afonso Cruz", "Valter Hugo Mae", "Eca de Queiros")),
            empty, at("2026-12-07T10:00"), zone,
        ).single()
        assertEquals("4 new books by Afonso Cruz, Eca de Queiros and 1 more", many.text)
    }

    private val december = at("2026-12-07T10:00")
    private fun release(
        id: String, title: String, author: String = "Eça de Queirós", isbn: String = "978000000000$id", publisher: String? = null,
        year: Int? = 2026, cover: String? = null,
    ) = ReleaseBook(id = id, isbn = isbn, title = title, authors = listOf(author).filter { it.isNotEmpty() }, publisher = publisher, year = year, cover = cover)
    private val maias = Book(id = 4, isbn = "9789720000001", title = "Os Maias", authors = "Eça de Queirós", publishedYear = 2001, coverUrl = "https://c/mine.jpg", status = ReadingStatus.WISHLIST)
    private fun told(library: List<Book>, vararg month: ReleaseBook, authors: List<String> = emptyList(), publishers: List<String> = emptyList()) =
        notices(inputs(library = library, releases = mapOf("2026-11" to month.toList()), favourites = authors, publishers = publishers), empty, december, zone)

    @Test
    fun aNewEditionOfABookYouHave() {
        val n = told(listOf(maias), release("1", "Os Maias: episódios da vida romântica", publisher = "[Porto Editora]", cover = "https://c/new.jpg")).single()
        assertEquals(listOf("edition:9780000000001", "New edition of \"Os Maias\" · Porto Editora"), listOf(n.id, n.text))
        assertEquals(NoticeKind.EDITION, n.kind)
        assertEquals(NoticeTarget.Release("2026-11", "1"), n.target)
        assertTrue(n.phone)
        assertEquals(NoticeBook("Os Maias", "Eça de Queirós", "https://c/new.jpg"), n.book)
        // No publisher and no cover: the library copy's own cover.
        val plain = told(listOf(maias), release("2", "Os Maias", publisher = "[s.n.]")).single()
        assertEquals("New edition of \"Os Maias\"", plain.text)
        assertEquals(NoticeBook("Os Maias", "Eça de Queirós", "https://c/mine.jpg", 4), plain.book)
    }

    @Test
    fun anEditionYouHaveIsNotNewAndOneListedTwiceIsToldOnce() {
        val second = maias.copy(id = 5, isbn = "9789720000002")
        assertEquals(emptyList(), told(listOf(maias, second), release("1", "Os Maias", isbn = "9789720000002")))
        // Typed with hyphens on the site's book page: still the same edition.
        assertEquals(emptyList(), told(listOf(maias.copy(isbn = "978-972-0-00000-2")), release("1", "Os Maias", isbn = "9789720000002")))
        assertEquals(1, told(listOf(maias, second), release("1", "Os Maias"), release("2", "Os Maias", isbn = "9780000000001")).size)
    }

    @Test
    fun withoutAnIsbnOnlyALaterYearIsANewEdition() {
        val old = maias.copy(isbn = null)
        assertEquals(1, told(listOf(old), release("1", "Os Maias", year = 2026)).size)
        assertEquals(emptyList(), told(listOf(old), release("1", "Os Maias", year = 2001)))
        assertEquals(emptyList(), told(listOf(old), release("1", "Os Maias", year = null)))
        assertEquals(emptyList(), told(listOf(old.copy(publishedYear = null)), release("1", "Os Maias")))
        assertEquals(emptyList(), told(listOf(old, old.copy(id = 5, publishedYear = 2026)), release("1", "Os Maias")))
    }

    @Test
    fun aTitleWithoutAnAuthorIsNeverANewEdition() {
        assertEquals(emptyList(), told(listOf(maias.copy(title = "Poesia", authors = "")), release("1", "Poesia", author = "")))
    }

    @Test
    fun favouritePublishersNewBooksHoweverWritten() {
        val month = arrayOf(
            release("1", "Um", "A", publisher = "Tinta-da-china"), release("2", "Dois", "B", publisher = "[Tinta da China]"),
            release("3", "Três", "C", publisher = "Antígona"), release("4", "Os Maias", isbn = "9789720000001", publisher = "Antígona"),
            release("5", "Quatro", "Afonso Cruz", publisher = "Antígona"), release("6", "Cinco", "D", publisher = "[s.n.]"),
        )
        val all = told(listOf(maias), *month, authors = listOf("Afonso Cruz"), publishers = listOf("Tinta-da-China", "Antigona")).associateBy { it.id }
        assertEquals(setOf("authors:2026-11", "publishers:2026-11"), all.keys)     // a book of both is told under its author
        val n = all.getValue("publishers:2026-11")
        assertEquals("3 new books from Tinta-da-China and Antigona", n.text)
        assertEquals(listOf(NoticeKind.FAVOURITE_PUBLISHER, NoticeTarget.Releases("2026-11"), true, "Um"), listOf(n.kind, n.target, n.phone, n.book?.title))
        assertEquals("1 new book by Afonso Cruz", all.getValue("authors:2026-11").text)
        assertEquals("1 new book from Antigona", told(emptyList(), month[2], publishers = listOf("Antigona")).single().text)
        val more = told(emptyList(), *month.take(3).toTypedArray(), release("7", "Sete", "E", publisher = "Caminho"), publishers = listOf("Tinta-da-China", "Antigona", "Caminho"))
        assertEquals("4 new books from Tinta-da-China, Antigona and 1 more", more.single().text)
    }

    @Test
    fun onlyTheLast7DaysNewestFirstAndRememberedTimes() {
        val old = entry(1, ana, "2026-11-29T10:00")
        val recent = entry(2, ana, "2026-12-06T10:00")
        val now = at("2026-12-07T10:00")
        val all = notices(inputs(feed = listOf(recent, old), requests = listOf(rui)), empty, now, zone)
        assertEquals(listOf("request:rui", "friends:2026-12-06"), all.map { it.id })
        val state = empty.remember(all, now)
        assertEquals(now, state.firstSeen["request:rui"])
        assertEquals(now, state.remember(all, now + 1.hours).firstSeen["request:rui"])
        assertTrue(state.copy(firstSeen = mapOf("x" to now - 8.days)).trimmed(now).firstSeen.isEmpty())
    }

    @Test
    fun aLongPendingRequestStaysSeenInsteadOfComingBackNew() {
        val start = at("2026-11-01T10:00")
        val pending = inputs(requests = listOf(rui))
        var state = empty.remember(allNotices(pending, empty, start, zone), start)
        val later = start + 40.days
        val produced = allNotices(pending, state, later, zone)
        state = state.remember(produced, later).trimmed(later, produced.map { it.id }.toSet())
        assertEquals(start, state.firstSeen["request:rui"])
        assertTrue(notices(pending, state, later, zone).isEmpty())
    }

    // The notifications page: who and which book each row is about, bold name and title, when in words.
    @Test
    fun eachRowCarriesWhoAndWhichBook() {
        val kat = Person("kat", "kat", "Kat Almeida", "https://x/kat.png")
        val s = BookSuggestion(9, kat, FeedBook("s", null, "Ensaio sobre a Cegueira", "José Saramago", "https://c/e.jpg"), "", at("2026-12-05T10:00"), seen = false)
        val like = CommunityNews(CommunityNews.Kind.LIKE, ana, 7, ActivityKind.FINISHED, "Os Maias", null, at("2026-12-05T11:00"))
        val ulysses = Book(id = 3, title = "Ulysses", authors = "James Joyce", status = ReadingStatus.READING, currentPage = 120, coverUrl = "https://c/u.jpg")
        val photo = Book(id = 4, title = "Mine", status = ReadingStatus.READING, currentPage = 3, coverUrl = "cover:4.jpg")
        val maias = Book(id = 5, title = "Os Maias", authors = "Eça de Queirós", status = ReadingStatus.READ, coverUrl = "cover:5.jpg")
        val since = at("2026-11-01T10:00")
        val state = NoticeState(progress = mapOf("3" to ProgressSeen("120", since), "4" to ProgressSeen("3", since)))
        val all = allNotices(inputs(suggestions = listOf(s), news = listOf(like), requests = listOf(rui), library = listOf(ulysses, photo, maias)), state, at("2026-12-06T10:00"), zone)
        fun one(prefix: String) = all.single { it.id.startsWith(prefix) }
        assertEquals(NoticePerson("Kat Almeida", "https://x/kat.png"), one("suggestion").who)
        assertEquals(NoticeBook("Ensaio sobre a Cegueira", "José Saramago", "https://c/e.jpg"), one("suggestion").book)
        // A like is on one's own activity: its book is the library's, with its real cover (one's own photo too).
        assertEquals(NoticePerson("Ana", null) to NoticeBook("Os Maias", "Eça de Queirós", "cover:5.jpg", 5), one("like").who to one("like").book)
        assertEquals(NoticePerson("Rui", null) to null, one("request").who to one("request").book)
        assertEquals(null to NoticeBook("Ulysses", "James Joyce", "https://c/u.jpg", 3), one("stalled:3").who to one("stalled:3").book)
        assertEquals(NoticeBook("Mine", "", "cover:4.jpg", 4), one("stalled:4").book)
        // A liked book no longer in the library: its title, with a drawn cover.
        assertEquals(NoticeBook("Os Maias", "", null), allNotices(inputs(news = listOf(like)), empty, at("2026-12-06T10:00"), zone).single().book)
    }

    @Test
    fun aLikeOnABrainshelfDayNamesIt() {
        val like = CommunityNews(CommunityNews.Kind.LIKE, rui, 9, ActivityKind.BRAINSHELF_DAY, null, null, at("2026-12-03T10:00"))
        assertEquals("Rui liked your Brainshelf result", notices(inputs(news = listOf(like)), empty, at("2026-12-06T10:00"), zone).single().text)
    }

    @Test
    fun friendsDaysShowTheirNewestFriend() {
        val n = notices(inputs(feed = listOf(entry(1, rui, "2026-12-06T09:00"), entry(2, ana, "2026-12-06T20:00"))), empty, at("2026-12-07T10:00"), zone).single()
        assertEquals(NoticePerson("Ana", null) to null, n.who to n.book)
    }

    @Test
    fun theNameAndTheTitleAreBold() {
        assertEquals(
            listOf(NoticePart("Kat Almeida", true), NoticePart(" liked your activity on ", false), NoticePart("Os Maias", true)),
            noticeParts("Kat Almeida liked your activity on \"Os Maias\"", NoticePerson("Kat Almeida", null), NoticeBook("Os Maias", "", null)),
        )
        assertEquals(
            listOf(NoticePart("No progress on ", false), NoticePart("Ulysses", true), NoticePart(" for 16 days", false)),
            noticeParts("No progress on \"Ulysses\" for 16 days", null, NoticeBook("Ulysses", "", null)),
        )
        assertEquals(listOf(NoticePart("Your 2026 in review is ready", false)), noticeParts("Your 2026 in review is ready", null, null))
    }

    @Test
    fun whenItHappenedInWords() {
        val now = at("2026-12-07T10:00")
        assertEquals(
            listOf("Just now", "1 minute ago", "59 minutes ago", "1 hour ago", "23 hours ago", "Yesterday", "6 days ago"),
            listOf(now - 20.seconds, now - 1.minutes, now - 59.minutes, now - 1.hours, now - 23.hours, now - 1.days, now - 6.days).map { ago(it, now) },
        )
    }
}
