package com.mcosta.mybooks.sync

import com.mcosta.mybooks.data.db.BookEntity
import com.mcosta.mybooks.data.db.BookmarkEntity
import com.mcosta.mybooks.data.db.ChallengeEntity
import com.mcosta.mybooks.data.db.EbookEntity
import com.mcosta.mybooks.data.db.QuoteEntity
import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.domain.EbookFormat
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.searchKey
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.contentOrNull

class SyncCodecTest {
    private fun book(cover: String? = "https://x/y.jpg") = BookEntity(
        id = 42, isbn = "9781234567890", title = "Les Misérables", authors = "Victor Hugo", publisher = "Pub",
        publishedYear = 1862, pageCount = 1200, coverUrl = cover, description = "Long", status = ReadingStatus.READ,
        rating = 5, notes = "n", dateAdded = 1000, dateRead = 2000, searchText = searchKey("Les Misérables\nVictor Hugo"),
        dateStarted = 1500, currentPage = 7, progressPercent = 50, review = "great", tags = "a\nb", series = "S",
        seriesNumber = "2", lentTo = "Ann", lentOn = 3000, edition = "2ª ed", translator = "Ana Lopes", uuid = "book-uuid", fieldTimes = """{"deleted":10,"title":10}""",
        deleted = false,
    )

    @Test
    fun bookRoundTripsEveryField() {
        val b = book()
        val row = b.toRow(null)
        assertEquals("book-uuid", row.id)
        assertEquals(SyncTable.BOOKS, row.table)
        assertEquals(JsonPrimitive(1862), row.fields["published_year"])
        assertEquals(JsonPrimitive("a\nb"), row.fields["tags"])
        assertEquals(b, row.toBookEntity(b, null))
        assertEquals(b.copy(id = 0), row.toBookEntity(null, null))
    }

    @Test
    fun deletedBookRoundTrips() {
        val b = book().copy(deleted = true)
        assertEquals(JsonPrimitive(true), b.toRow(null).fields["deleted"])
        assertEquals(b, b.toRow(null).toBookEntity(b, null))
    }

    @Test
    fun coverPhotoTravelsAsMarker() {
        val row = book("cover:abc.jpg").toRow(null)
        assertEquals(JsonPrimitive("photo"), row.fields["cover_url"])
        assertEquals("cover:book-uuid.jpg", row.toBookEntity(null, null).coverUrl)
        assertEquals(JsonPrimitive("https://x/y.jpg"), book().toRow(null).fields["cover_url"])
    }

    @Test
    fun quoteCarriesBookUuid() = runTest {
        val q = QuoteEntity(id = 3, bookId = 42, text = "t", page = 9, dateAdded = 5, position = "p", uuid = "q-uuid")
        val row = q.toRow("book-uuid")!!
        assertEquals(JsonPrimitive("book-uuid"), row.fields["book_id"])
        assertEquals(q, row.toQuoteEntity(q) { if (it == "book-uuid") 42L else null })
        assertNull(row.toQuoteEntity(null) { null })
    }

    @Test
    fun bookmarkEbookChallengeAndPrefRoundTrip() = runTest {
        val bm = BookmarkEntity(id = 4, bookId = 42, position = "pos", label = "l", dateAdded = 8, uuid = "bm-uuid")
        assertEquals(bm, bm.toRow("book-uuid")!!.toBookmarkEntity(bm) { 42L })

        val e = EbookEntity(bookId = 42, format = EbookFormat.PDF, fileName = "f.pdf", size = 123456789012, dateAdded = 1,
            position = "p", lastOpened = 2, uuid = "book-uuid")
        val er = e.toRow("book-uuid")!!
        assertEquals("book-uuid", er.id)
        assertEquals(JsonPrimitive(123456789012), er.fields["size"])
        assertEquals(e, er.toEbookEntity(e) { 42L })

        val c = ChallengeEntity(2026, 30, """{"goal":5}""", false)
        assertEquals("2026", c.toRow().id)
        assertEquals(c, c.toRow().toChallengeEntity())

        val p = prefRow("theme", "dark", 77)
        assertEquals("dark", p.prefValue())
        assertEquals(mapOf("value" to 77L, "deleted" to 77L), p.times)
        assertNull(prefRow("theme", null, 78).prefValue())
    }

    @Test
    fun editionAndTranslatorTravel() {
        val row = book().toRow(null)
        assertEquals(JsonPrimitive("2ª ed"), row.fields["edition"])
        assertEquals(JsonPrimitive("Ana Lopes"), row.fields["translator"])
    }

    @Test
    fun aRowFromAnOlderAppHasNoEditionOrTranslator() {
        val row = book().toRow(null)
        val older = row.copy(fields = row.fields - "edition" - "translator")
        val local = older.toBookEntity(null, null)
        assertNull(local.edition)
        assertNull(local.translator)
    }

    @Test
    fun paperOrEbookTravels() {
        for (medium in listOf(BookMedium.PAPER, BookMedium.EBOOK, null)) {
            val row = book().copy(medium = medium).toRow(null)
            assertEquals(medium?.name, (row.fields.getValue("medium") as JsonPrimitive).contentOrNull)
            assertEquals(medium, row.toBookEntity(null, null).medium)
        }
        val row = book().toRow(null)
        // A value this version doesn't know, and a row from an older app, are no choice.
        assertNull(row.copy(fields = row.fields + ("medium" to JsonPrimitive("CD"))).toBookEntity(null, null).medium)
        assertNull(row.copy(fields = row.fields - "medium").toBookEntity(null, null).medium)
    }

    @Test
    fun theTimeOfAFieldThisVersionDoesNotKnowIsNotKept() {
        // Kept, a later version that knows the field would take its own missing value for the newer one.
        val row = book().toRow(null)
        val newer = row.copy(fields = row.fields + ("someday" to JsonPrimitive("x")), times = mapOf("title" to 5L, "someday" to 9L, "deleted" to 3L))
        assertEquals(mapOf("title" to 5L, "deleted" to 3L), parseTimes(newer.toBookEntity(null, null).fieldTimes))
    }
}
