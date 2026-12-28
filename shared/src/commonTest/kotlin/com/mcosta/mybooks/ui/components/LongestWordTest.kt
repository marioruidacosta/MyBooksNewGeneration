package com.mcosta.mybooks.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

/** As the website measures (web/src/covers/longestWord.ts): a cover is drawn alike on both. */
class LongestWordTest {
    private fun assertLong(expected: Double, title: String) = assertEquals(expected, longestWord(title).toDouble(), 0.051, title)

    @Test
    fun theLongestWordCountsInOrdinaryLetters() {
        assertLong(1.0, "")
        assertLong(1.0, "a")
        assertLong(4.8, "Dune, e o")
        assertLong(4.6, "o verde")
    }

    @Test
    fun narrowLettersCountLessAndWideOnesMore() {
        assertLong(1.8, "ill")
        assertLong(3.0, "mm")
        assertLong(2.4, "19")
    }

    @Test
    fun aLineMayEndAfterAHyphenSoThatEndsAWord() = assertLong(5.6, "verde-verde")
}
