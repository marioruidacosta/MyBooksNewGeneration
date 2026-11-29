package com.mcosta.mybooks.data.covers

import kotlin.test.Test
import kotlin.test.assertEquals

class CoverGuessTest {
    @Test
    fun theTallestLinesAreTheTitleAndANameLikeLineTheAuthor() {
        val lines = listOf(
            CoverLine("O PRIMO", 90),
            CoverLine("BASÍLIO", 88),
            CoverLine("Eça de Queirós", 30),
            CoverLine("Livros do Brasil", 20),
        )
        assertEquals("O Primo Basílio" to "Eça de Queirós", guessTitleAuthor(lines))
    }

    @Test
    fun anAuthorInCapitalsIsWrittenAsAName() {
        val lines = listOf(CoverLine("FRANK HERBERT", 40), CoverLine("DUNE", 120))
        assertEquals("Dune" to "Frank Herbert", guessTitleAuthor(lines))
    }

    @Test
    fun aLineOfMuchSmallerTextIsNotPartOfTheTitle() {
        val lines = listOf(CoverLine("Ensaio sobre a Cegueira", 80), CoverLine("romance", 30))
        assertEquals("Ensaio sobre a Cegueira" to "", guessTitleAuthor(lines))
    }

    @Test
    fun nothingReadableGivesBlanks() {
        assertEquals("" to "", guessTitleAuthor(emptyList()))
        assertEquals("" to "", guessTitleAuthor(listOf(CoverLine("12", 50), CoverLine("%% ~", 40))))
    }
}
