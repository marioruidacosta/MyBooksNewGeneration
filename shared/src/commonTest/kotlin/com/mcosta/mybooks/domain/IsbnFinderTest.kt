package com.mcosta.mybooks.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The same cases as the website's isbnFinder.test.ts. */
class IsbnFinderTest {
    @Test
    fun readsAPrintedIsbn13WithHyphensOrSpaces() {
        assertEquals("9789720047144", findIsbn("ISBN 978-972-0-04714-4"))
        // The price add-on printed after it doesn't get in the way.
        assertEquals("9789720047144", findIsbn("I5BN 978 972 0 04714 4 5 99"))
    }

    @Test
    fun readsAPrintedIsbn10WithAFinalX() {
        assertEquals("9720047143", findIsbn("ISBN 972-0-04714-3"))
        assertEquals("080442957X", findIsbn("ISBN 0-8044-2957-x"))
        // A letter O read where a zero is printed.
        assertEquals("9720047143", findIsbn("ISBN 972-O-04714-3"))
    }

    @Test
    fun aPartlyReadBarcodeNumberIsNoIsbn() {
        // 978-972-564494-2 with its first or last digit missed: no ISBN-10 is made out of what is left.
        assertNull(findIsbn("789725644942"))
        assertNull(findIsbn("978972564494"))
        assertNull(findIsbn("9 789896 66356"))
        assertNull(findIsbn("ISBN 789725644942"))
    }

    @Test
    fun anIsbn10NeedsItsLabel() {
        assertNull(findIsbn("972-0-04714-3"))
        assertEquals("9720047143", findIsbn("ISBN: 972-0-04714-3"))
        assertEquals("9720047143", findIsbn("1SBN 972-0-04714-3"))
    }

    @Test
    fun aWrongCheckDigitOrOtherNumbersAreNoIsbn() {
        assertNull(findIsbn("ISBN 978-972-0-04714-5"))
        assertNull(findIsbn("Preço € 12,90 · Tel. 21 123 4567"))
        assertNull(findIsbn(""))
    }

    @Test
    fun onlyBookBarcodesCount() {
        assertTrue(isBookBarcode("9789720047144"))
        assertFalse(isBookBarcode("9789720047145"))
        assertFalse(isBookBarcode("5601234567890"))
        assertFalse(isBookBarcode("51299"))
    }

    @Test
    fun checksBothLengths() {
        assertTrue(isbnCheckOk("9789720047144"))
        assertTrue(isbnCheckOk("9720047143"))
        assertTrue(isbnCheckOk("080442957X"))
        assertFalse(isbnCheckOk("9720047144"))
        assertFalse(isbnCheckOk("12345"))
    }
}
