package com.mcosta.mybooks.ui.home

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals

class SectionHeadingTest {
    @Test
    fun homeHeadingsAreTheWebsHeadings() {
        // web/src/theme.css: h2 in the serif, weight 600, letter-spacing -0.01em; Home's at 1.125rem.
        assertEquals(FontFamily.Serif, SectionHeading.fontFamily)
        assertEquals(FontWeight.SemiBold, SectionHeading.fontWeight)
        assertEquals(18.sp, SectionHeading.fontSize)
        assertEquals((-0.01).em, SectionHeading.letterSpacing)
    }
}
