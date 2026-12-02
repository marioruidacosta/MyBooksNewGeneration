package com.mcosta.mybooks.ui.quotes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The website's pictureLayout.test.ts, case for case: both apps draw the same picture. */
class QuotePictureLayoutTest {
    // Every letter half as wide as the type is tall.
    private val measure = PictureMeasure { text, _, size -> text.length * size * 0.5f }

    private fun lay(text: String, title: String = "Sonetos", authors: String = "Luís de Camões", page: Int? = null, m: PictureMeasure = measure) =
        layoutQuotePicture(text, title, authors, page, m)

    @Test
    fun shortQuoteIsFourByFive() {
        val l = lay("Amor é fogo que arde sem se ver.")
        assertEquals(1350, l.height)
        assertEquals(54, l.quoteSize)
    }

    @Test
    fun longerQuoteGrowsBeforeShrinking() {
        val l = lay("abcd ".repeat(100).trim())
        assertEquals(54, l.quoteSize)
        assertTrue(l.height in 1351..1920, "height ${l.height}")
    }

    @Test
    fun veryLongQuoteShrinks() {
        val l = lay("abcd ".repeat(400).trim())
        assertTrue(l.quoteSize < 54)
        assertTrue(l.height <= 1920)
    }

    @Test
    fun atTheFloorItGrowsPastStory() {
        val wide = PictureMeasure { text, font, size -> measure.width(text, font, size) * 4 }
        val l = lay("abcd ".repeat(400).trim(), m = wide)
        assertEquals(30, l.quoteSize)
        assertTrue(l.height > 1920)
    }

    @Test
    fun noWordIsLost() {
        val text = "Sobre a nudez forte da verdade, o manto diáfano da fantasia. ".repeat(20).trim()
        assertEquals(text.split(Regex("\\s+")), lay(text).quoteLines.joinToString(" ").split(Regex("\\s+")))
    }

    @Test
    fun keepsParagraphBreaks() {
        assertEquals(listOf("One.", "Two."), lay("One.\nTwo.").quoteLines)
    }

    @Test
    fun breaksAWordWiderThanTheLine() {
        val l = lay("x".repeat(200))
        assertTrue(l.quoteLines.size > 1)
        assertEquals("x".repeat(200), l.quoteLines.joinToString(""))
        for (line in l.quoteLines) assertTrue(measure.width(line, PictureFont.QUOTE, l.quoteSize.toFloat()) <= QuotePicture.QUOTE_WIDTH)
    }

    @Test
    fun nonBreakingSpacesSplitWordsAsOnTheWeb() {
        val a = "a".repeat(30)
        val b = "b".repeat(30)
        assertEquals(listOf(a, b), lay("$a\u00A0$b").quoteLines)
    }

    @Test
    fun longTitleIsTwoLinesWithEllipsis() {
        val l = lay("Short.", title = (0 until 60).joinToString(" ") { "word$it" })
        assertEquals(2, l.titleLines.size)
        assertTrue(l.titleLines[1].endsWith("…"))
        assertTrue(measure.width(l.titleLines[1], PictureFont.TITLE, QuotePicture.TITLE_SIZE.toFloat()) <= QuotePicture.CREDIT_WIDTH)
    }

    @Test
    fun pageGoesInTheAuthorLine() {
        val l = lay("It is a far, far better thing.", "A Tale of Two Cities", "Charles Dickens", 390)
        assertEquals("Charles Dickens · p. 390", l.authorLines[0])
    }
}
