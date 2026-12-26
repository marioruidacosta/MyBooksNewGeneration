package com.mcosta.mybooks.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The same cases as the webapp's reviewCard.test.ts.
class ReviewCardDataTest {
    private val utc = TimeZone.UTC
    private fun day(text: String) = LocalDate.parse(text).atStartOfDayIn(utc).toEpochMilliseconds()
    private fun read(id: Long, title: String, date: String, rating: Int? = null, pages: Int? = null, cover: String? = null) =
        Book(id = id, title = title, authors = "Someone", status = ReadingStatus.READ, dateRead = day(date), rating = rating, pageCount = pages, coverUrl = cover)

    private val books = listOf(
        read(1, "Memorial do Convento", "2026-03-01", rating = 5, pages = 1200, cover = "https://covers.example/m.jpg"),
        read(2, "Os Maias", "2026-03-20", rating = 4, pages = 200, cover = "/data/covers/2.jpg"),
        read(3, "A Cidade e as Serras", "2026-07-09", cover = "http://insecure.example/c.jpg"),
    )

    @Test
    fun holdsWhatTheCardShows() {
        val c = cardData(yearReview(books, 2026, utc, goal = 10))
        assertEquals(listOf(2026, 3, 1400, 10), listOf(c.year, c.books, c.pages, c.goal))
        assertEquals(4.5, c.average)
        assertEquals(CardBook("Memorial do Convento", "https://covers.example/m.jpg", 5, 1200, 1), c.longest)
        assertEquals("Os Maias", c.shortest?.title)
        assertEquals(CardMonth(3, 2), c.busiestMonth)
        assertEquals(CardAuthor("Someone", 3), c.topAuthor)
        assertEquals("Memorial do Convento" to "A Cidade e as Serras", c.first to c.latest)
        assertEquals(listOf("Memorial do Convento" to 5, "Os Maias" to 4), c.favourites.map { it.title to it.rating })
        assertEquals(books.map { it.title }, c.mosaic.map { it.title })
    }

    @Test
    fun forFriendsDropsPhotoCovers() {
        val f = cardData(yearReview(books, 2026, utc)).forFriends()
        assertEquals(listOf("https://covers.example/m.jpg", null, null), f.mosaic.map { it.cover })
        assertTrue(f.mosaic.all { it.bookId == null })
        assertNull(f.longest?.bookId)
    }

    @Test
    fun forFriendsSendsThePublicCopiesOfSharedPhotos() {
        val f = cardData(yearReview(books, 2026, utc)).forFriends(mapOf(2L to "shared-covers/ana/s2.jpg"))
        assertEquals(listOf("https://covers.example/m.jpg", "shared-covers/ana/s2.jpg", null), f.mosaic.map { it.cover })
        assertEquals("shared-covers/ana/s2.jpg", f.shortest?.cover)
        assertEquals(listOf("https://covers.example/m.jpg", "shared-covers/ana/s2.jpg"), f.favourites.map { it.cover })
    }

    @Test
    fun aFriendsCardLinksTheSharedCopies() {
        val f = cardData(yearReview(books, 2026, utc)).forFriends(mapOf(2L to "shared-covers/ana/s2.jpg"))
        val linked = f.withCoverLinks { u -> if (u != null && u.startsWith("shared-covers/")) "https://server/$u" else u }
        assertEquals(listOf("https://covers.example/m.jpg", "https://server/shared-covers/ana/s2.jpg", null), linked.mosaic.map { it.cover })
        assertEquals("https://server/shared-covers/ana/s2.jpg", linked.shortest?.cover)
        assertEquals("https://server/shared-covers/ana/s2.jpg", linked.favourites[1].cover)
    }

    @Test
    fun thePictureShowsTwoFactsAndTwoRowsOfCovers() {
        val c = cardData(yearReview(books, 2026, utc))
        assertEquals(listOf(ReviewFact.LONGEST, ReviewFact.BUSIEST_MONTH), c.pictureFacts())
        assertEquals(listOf(ReviewFact.TOP_AUTHOR, ReviewFact.SHORTEST), c.copy(longest = null, busiestMonth = null).pictureFacts())
        assertEquals(listOf(ReviewFact.FIRST), c.copy(longest = null, busiestMonth = null, topAuthor = null, shortest = null).pictureFacts())
        assertEquals(14 to 7, PICTURE_MOSAIC to PICTURE_ROW)
    }

    @Test
    fun travelsAsJsonTheWebappReads() {
        val c = cardData(yearReview(books, 2026, utc, goal = 10)).forFriends().withCoverLinks { u -> u?.let { "https://covers.openlibrary.org/b/id/1-L.jpg" } }
        assertEquals(c, reviewCardData(c.toJson()))
        assertNull(reviewCardData("""{"v":2,"year":2026}"""))
        assertNull(reviewCardData("nonsense"))
        // As the webapp writes it.
        val web = """{"v":1,"year":2026,"books":1,"pages":0,"average":null,"goal":null,"favourites":[],"longest":null,
            "shortest":null,"busiestMonth":null,"topAuthor":null,"first":"Ulysses","latest":null,
            "mosaic":[{"title":"Ulysses","cover":null,"rating":null,"pages":null,"bookId":null}]}"""
        assertEquals("Ulysses", reviewCardData(web)?.mosaic?.single()?.title)
    }

    // Someone's published card is their own words: what no card can hold is left out (the server does the same).
    private val card = ReviewCardData(
        year = 2026, books = 2, pages = 600, average = 4.5, goal = 10, favourites = emptyList(), longest = null, shortest = null,
        busiestMonth = CardMonth(12, 2), topAuthor = null, first = null, latest = null, mosaic = emptyList(),
    )
    private fun cardBook(cover: String?, rating: Int? = 5) = CardBook("T", cover, rating, 1, null)
    private fun received(c: ReviewCardData) = reviewCardData(c.toJson())!!

    @Test
    fun aReceivedCardHasOnlyNumbersThatCanBeDrawn() {
        assertEquals(card, received(card))
        // Each of these stopped the app when the card was opened.
        for (month in listOf(0, 13)) assertEquals(card.copy(busiestMonth = null), received(card.copy(busiestMonth = CardMonth(month, 2))))
        assertEquals(card.copy(goal = null), received(card.copy(goal = 0)))
        assertNull(received(card.copy(favourites = listOf(cardBook(null, 9)))).favourites.single().rating)
    }

    @Test
    fun aReceivedCardLoadsCoversOnlyFromTheCatalogues() {
        val good = listOf(
            "https://covers.openlibrary.org/b/id/1-L.jpg", "https://books.google.com/books/content?id=1", "https://books.googleusercontent.com/x",
            "https://rnod.bnportugal.gov.pt/x.jpg", "shared-covers/a1/s1.jpg",
        )
        val bad = listOf(
            "https://tracker.example/a.gif", "http://covers.openlibrary.org/a.jpg", "https://covers.openlibrary.org.evil.example/a.jpg",
            "https://covers.openlibrary.org@evil.example/a.jpg", "shared-covers/../avatars/a.jpg", "data:image/png;base64,AA",
        )
        val c = received(card.copy(mosaic = (good + bad).map { cardBook(it) }, longest = cardBook(bad[0]), favourites = listOf(cardBook(bad[0]))))
        assertEquals(good + bad.map { null }, c.mosaic.map { it.cover })
        assertEquals(listOf(null, null), listOf(c.longest?.cover, c.favourites.single().cover))
    }

    @Test
    fun aReceivedCardHasNoMoreBooksThanACardShows() {
        val many = (0 until 900).map { cardBook(null).copy(title = "$it") }
        val c = received(card.copy(mosaic = many, favourites = many))
        assertEquals(many.take(24), c.mosaic)
        assertEquals(3, c.favourites.size)
    }

    @Test
    fun keepsTheLast24CoversForTheMosaic() {
        val many = (0 until 30).map { read(it.toLong(), "b$it", "2026-01-01").copy(dateRead = day("2026-01-01") + it) }
        val c = cardData(yearReview(many, 2026, utc))
        assertEquals(24, c.mosaic.size)
        assertEquals("b6", c.mosaic.first().title)
        assertEquals(30, c.books)
    }
}
