package com.mcosta.mybooks.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.data.Look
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
        assertEquals(Color(0xFFF3DCA6), wordmarkColor(Look.NIGHT, lookColors(Look.NIGHT, false)))
        assertEquals(Color(0xFFF0D9A0), wordmarkColor(Look.MIDNIGHT, lookColors(Look.MIDNIGHT, false)))
        assertEquals(Color(0xFF6E2420), wordmarkColor(Look.SEPIA, lookColors(Look.SEPIA, false)))
        val ink = lookColors(Look.INK, false)
        assertEquals(ink.onBackground, wordmarkColor(Look.INK, ink))
    }

    @Test
    fun theBarsLineIsFaintGoldAtNightElseTheRule() {
        val gold = Color(217, 165, 74, alpha = (0.18f * 255).toInt())
        assertEquals(gold, headerRuleColor(Look.NIGHT, lookColors(Look.NIGHT, false)))
        assertEquals(gold, headerRuleColor(Look.MIDNIGHT, lookColors(Look.MIDNIGHT, false)))
        val paper = lookColors(Look.PAPER, false)
        assertEquals(paper.outlineVariant, headerRuleColor(Look.PAPER, paper))
    }
}
