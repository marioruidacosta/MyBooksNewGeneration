package com.mcosta.mybooks.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LookFonts
import com.mcosta.mybooks.ui.theme.lookColors
import kotlin.test.Test
import kotlin.test.assertEquals

class WordmarkTest {
    @Test
    fun theNameIsSetAsTheWebappsWordmark() {
        assertEquals(FontFamily.Serif, Wordmark.fontFamily)
        assertEquals(FontWeight(650), Wordmark.fontWeight)
        assertEquals(22.sp, Wordmark.fontSize)
        assertEquals((-0.02).em, Wordmark.letterSpacing)
    }

    @Test
    fun theNameTakesTheLooksWordmarkColour() {
        assertEquals(Color(0xFF1D1915), wordmarkColor(Look.CLASSIC_LIGHT, lookColors(Look.CLASSIC_LIGHT, false)))
        assertEquals(Color(0xFFF2F2F2), wordmarkColor(Look.CLASSIC, lookColors(Look.CLASSIC, true)))
        for (look in listOf(Look.LIBRAVIO, Look.READING_ROOM, Look.INK)) lookColors(look, false).let { assertEquals(it.onBackground, wordmarkColor(look, it)) }
    }

    @Test
    fun theNameIsInTheLooksTypeface() {
        val fonts = LookFonts(FontFamily.Serif, FontFamily.Serif, FontFamily.SansSerif, poster = FontFamily.Cursive)
        assertEquals(Wordmark, wordmark(Look.CLASSIC, null))
        assertEquals(Wordmark.copy(fontFamily = FontFamily.Cursive), wordmark(Look.LIBRAVIO, fonts))
        assertEquals(26.sp to 0.em, wordmark(Look.READING_ROOM, fonts).let { it.fontSize to it.letterSpacing })
        assertEquals(26.sp to (-0.045).em, wordmark(Look.PAPERBACK, fonts).let { it.fontSize to it.letterSpacing })
    }
}
