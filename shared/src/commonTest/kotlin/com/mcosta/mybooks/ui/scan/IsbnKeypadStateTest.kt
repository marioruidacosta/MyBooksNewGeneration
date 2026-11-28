package com.mcosta.mybooks.ui.scan

import kotlin.test.Test
import kotlin.test.assertEquals

/** The same cases as the website's keypad.test.ts. */
class IsbnKeypadStateTest {
    private fun s(digits: String) = IsbnKeypadState(digits)

    @Test
    fun thePrefixFillsInOneTapAndReplacesAnother() {
        assertEquals("978", s("").press(KeypadKey.Prefix("978")).digits)
        assertEquals("978123", s("979123").press(KeypadKey.Prefix("978")).digits)
        assertEquals("978972", s("972").press(KeypadKey.Prefix("978")).digits)
    }

    @Test
    fun xOnlyAsTheLastOfTenCharacters() {
        assertEquals("978", s("978").press(KeypadKey.X).digits)
        assertEquals("080442957X", s("080442957").press(KeypadKey.X).digits)
        assertEquals("080442957X", s("080442957X").press(KeypadKey.Digit('1')).digits)
    }

    @Test
    fun stopsAtThirteenAndGoesBack() {
        assertEquals("9789720047144", s("9789720047144").press(KeypadKey.Digit('1')).digits)
        assertEquals("97", s("978").press(KeypadKey.Back).digits)
        assertEquals("", s("").press(KeypadKey.Back).digits)
    }

    @Test
    fun showsTheNumberInGroups() {
        assertEquals("978 972 004714 4", s("9789720047144").grouped)
        assertEquals("978 972 00", s("97897200").grouped)
        assertEquals("9 720 04714 3", s("9720047143").grouped)
    }

    @Test
    fun saysWhenTheNumberIsRightOrWrong() {
        assertEquals(KeypadVerdict.Right, s("9789720047144").verdict)
        assertEquals(KeypadVerdict.Wrong, s("9789720047145").verdict)
        assertEquals(KeypadVerdict.Typing, s("97897200").verdict)
        assertEquals(KeypadVerdict.Right, s("9720047143").verdict)
        assertEquals(KeypadVerdict.Wrong, s("9720047144").verdict)
        // Ten digits starting 978 are on their way to thirteen.
        assertEquals(KeypadVerdict.Typing, s("9789720047").verdict)
    }
}
