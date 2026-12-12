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
        val c = cardData(yearReview(books, 2026, utc, goal = 10)).forFriends()
        assertEquals(c, reviewCardData(c.toJson()))
        assertNull(reviewCardData("""{"v":2,"year":2026}"""))
        assertNull(reviewCardData("nonsense"))
        // As the webapp writes it.
        val web = """{"v":1,"year":2026,"books":1,"pages":0,"average":null,"goal":null,"favourites":[],"longest":null,
            "shortest":null,"busiestMonth":null,"topAuthor":null,"first":"Ulysses","latest":null,
            "mosaic":[{"title":"Ulysses","cover":null,"rating":null,"pages":null,"bookId":null}]}"""
        assertEquals("Ulysses", reviewCardData(web)?.mosaic?.single()?.title)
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
