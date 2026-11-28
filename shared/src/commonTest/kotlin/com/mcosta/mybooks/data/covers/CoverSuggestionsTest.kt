package com.mcosta.mybooks.data.covers

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoverSuggestionsTest {
    private val asked = mutableListOf<String>()
    private val saved = mutableListOf<ByteArray>()

    private fun suggestions(
        reader: String? = null,
        catalogue: String? = null,
        readerFails: Boolean = false,
        picture: ByteArray? = byteArrayOf(1, 2),
    ) = CoverSuggestions(
        readerCover = { isbn -> asked += isbn; if (readerFails) error("offline") else reader },
        catalogueCover = { catalogue },
        download = { picture },
        savePhoto = { bytes -> saved += bytes; "cover:new.jpg" },
    )

    @Test
    fun aReadersSharedPhotoComesFirst() = runTest {
        val s = suggestions(reader = "https://x/storage/v1/object/public/shared-covers/u2/b2.jpg", catalogue = "https://covers.openlibrary.org/b/id/1-L.jpg")
        assertEquals(CoverSuggestion(CoverSuggestion.Kind.READER, "https://x/storage/v1/object/public/shared-covers/u2/b2.jpg"), s.suggest("978-972-0-04714-4"))
        assertEquals(listOf("9789720047144"), asked)
    }

    @Test
    fun otherwiseTheCatalogueCoverAndAFailingSourceIsSkipped() = runTest {
        val url = "https://covers.openlibrary.org/b/id/1-L.jpg"
        assertEquals(CoverSuggestion(CoverSuggestion.Kind.CATALOGUE, url), suggestions(catalogue = url).suggest("9789720047144"))
        assertEquals(CoverSuggestion(CoverSuggestion.Kind.CATALOGUE, url), suggestions(readerFails = true, catalogue = url).suggest("9789720047144"))
    }

    @Test
    fun noIsbnOrNothingFoundSuggestsNothing() = runTest {
        assertNull(suggestions(reader = "https://x/a.jpg").suggest(null))
        assertNull(suggestions(reader = "https://x/a.jpg").suggest("not an isbn"))
        assertNull(suggestions().suggest("9789720047144"))
        assertNull(suggestions(catalogue = "http://example.com/c.jpg").suggest("9789720047144"))
    }

    @Test
    fun aCatalogueCoverIsUsedAsItsLinkAndAReadersPhotoIsCopied() = runTest {
        val s = suggestions()
        assertEquals("https://covers.openlibrary.org/b/id/1-L.jpg", s.coverFor(CoverSuggestion(CoverSuggestion.Kind.CATALOGUE, "https://covers.openlibrary.org/b/id/1-L.jpg")))
        assertEquals(0, saved.size)
        // Kept on the phone as the book's own photo, so it stays when they stop sharing the book.
        assertEquals("cover:new.jpg", s.coverFor(CoverSuggestion(CoverSuggestion.Kind.READER, "https://x/a.jpg")))
        assertEquals(1, saved.size)
        assertNull(suggestions(picture = null).coverFor(CoverSuggestion(CoverSuggestion.Kind.READER, "https://x/a.jpg")))
    }
}
