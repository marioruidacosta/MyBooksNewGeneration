package com.mcosta.mybooks.ui.detail

import kotlin.test.Test
import kotlin.test.assertEquals

class ProgressInputTest {
    @Test
    fun pagesAndPercentages() {
        assertEquals(ProgressInput.Page(120), parseProgress(" 120 ", byPages = true))
        assertEquals(ProgressInput.Percent(100), parseProgress("100", byPages = false))
        assertEquals(ProgressInput.Invalid("Enter a page number"), parseProgress("", byPages = true))
        assertEquals(ProgressInput.Invalid("Enter a page number"), parseProgress("-3", byPages = true))
        // Past the end is the end: 110% is typed by someone who has finished.
        assertEquals(ProgressInput.Percent(100), parseProgress("110", byPages = false))
        assertEquals(ProgressInput.Invalid("Enter a percentage"), parseProgress("-1", byPages = false))
        assertEquals(ProgressInput.Invalid("Enter a percentage"), parseProgress("half", byPages = false))
    }
}
