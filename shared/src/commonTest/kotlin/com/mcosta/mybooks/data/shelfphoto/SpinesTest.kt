package com.mcosta.mybooks.data.shelfphoto

import com.mcosta.mybooks.data.authors.AuthorBook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpinesTest {
    private fun book(title: String, authors: String) = AuthorBook(title, authors, null, null, null, null, null, null)

    @Test
    fun uprightBooksHaveTheirSpinesUpThePhotoLeftToRight() {
        // Text runs up the spines: each line is tall and narrow.
        val reading = listOf(
            PhotoLine("Ensaio sobre a Cegueira", left = 95, top = 100, right = 145, bottom = 900, order = 0),
            PhotoLine("SARAMAGO", left = 100, top = 950, right = 140, bottom = 1200, order = 1),
            PhotoLine("Middlemarch", left = 10, top = 200, right = 60, bottom = 800, order = 2),
        )
        assertEquals(listOf("Middlemarch", "Ensaio sobre a Cegueira SARAMAGO"), spinesOfPhoto(listOf(reading)).map { it.text })
    }

    @Test
    fun booksLyingInAPileHaveTheirSpinesAcrossThePhotoTopToBottom() {
        // As in a photo of a pile on a shelf: each spine across the photo, its title and author side by side, the lines
        // long and low. Read as upright books, their lengths overlapped and every book ran into one "spine".
        val reading = listOf(
            PhotoLine("O CONDE DE MONTE CRISTO volume II", left = 440, top = 140, right = 1570, bottom = 200, order = 0),
            PhotoLine("ALEXANDRE DUMAS", left = 1740, top = 120, right = 2180, bottom = 170, order = 1),
            PhotoLine("THE INNOVATOR'S DNA", left = 860, top = 720, right = 1970, bottom = 800, order = 2),
            PhotoLine("DYER GREGERSEN CHRISTENSEN", left = 2190, top = 580, right = 2600, bottom = 780, order = 3),
            PhotoLine("O NOME DA ROSA", left = 1020, top = 1080, right = 1360, bottom = 1130, order = 4),
            PhotoLine("UMBERTO ECO", left = 1460, top = 1070, right = 1760, bottom = 1110, order = 5),
        )
        assertEquals(
            listOf("O CONDE DE MONTE CRISTO volume II ALEXANDRE DUMAS", "THE INNOVATOR'S DNA DYER GREGERSEN CHRISTENSEN", "O NOME DA ROSA UMBERTO ECO"),
            spinesOfPhoto(listOf(reading)).map { it.text },
        )
    }

    @Test
    fun linesOnTheSameSpineAreReadTogetherAndSpinesGoLeftToRight() {
        val lines = listOf(
            ShelfLine("SARAMAGO", start = 100, end = 140, order = 1),
            ShelfLine("Ensaio sobre a Cegueira", start = 95, end = 145, order = 0),
            ShelfLine("George Eliot", start = 15, end = 55, order = 3),
            ShelfLine("Middlemarch", start = 10, end = 60, order = 2),
        )
        assertEquals(
            listOf(Spine("Middlemarch George Eliot", 10, 60), Spine("Ensaio sobre a Cegueira SARAMAGO", 95, 145)),
            spinesOf(lines),
        )
    }

    @Test
    fun readingsOfTheSameSpineShareItsPlaceOnTheShelf() {
        // The photo is read turned both ways: each spine is read twice, once upside down (nonsense).
        val spines = listOf(
            Spine("Middlemarch George Eliot", 10, 60),
            Spine("toil3 a6roa9", 12, 58),
            Spine("Ensaio sobre a Cegueira", 95, 145),
            Spine("eriau9a3", 97, 141),
            Spine("Solaris Lem", 160, 190),
        )
        assertEquals(
            listOf(
                listOf("Middlemarch George Eliot", "toil3 a6roa9"),
                listOf("Ensaio sobre a Cegueira", "eriau9a3"),
                listOf("Solaris Lem"),
            ),
            placesOf(spines).map { place -> place.map { it.text } },
        )
    }

    @Test
    fun theSearchKeepsTheWordsAndDropsTheRest() {
        assertEquals("Ensaio sobre a Cegueira Saramago", spineQuery("  Ensaio  sobre a\nCegueira | Saramago 12 "))
        assertNull(spineQuery("12 | ."))
        assertNull(spineQuery("ab"))
    }

    @Test
    fun aCatalogueBookMatchesOnlyWhenItsWordsAreOnTheSpine() {
        val blindness = book("Ensaio sobre a Cegueira", "José Saramago")
        assertTrue(spineMatches("ENSAIO SOBRE A CEGUEIRA JOSE SARAMAGO CAMINHO", blindness))
        // A title of several words is enough on its own; the author is often on the spine in small print.
        assertTrue(spineMatches("Ensaio sobre a Cegueira", blindness))
        assertFalse(spineMatches("SARAMAGO CAMINHO", blindness))
        assertFalse(spineMatches("Ensaio sobre a Lucidez Saramago", blindness))
        // A one-word title needs its author too.
        val solaris = book("Solaris", "Stanisław Lem")
        assertTrue(spineMatches("SOLARIS STANISLAW LEM", solaris))
        assertFalse(spineMatches("Solaris", solaris))
        // A subtitle in the catalogue isn't needed on the spine.
        assertTrue(spineMatches("Piranesi Susanna Clarke", book("Piranesi: A Novel", "Susanna Clarke")))
    }
}
