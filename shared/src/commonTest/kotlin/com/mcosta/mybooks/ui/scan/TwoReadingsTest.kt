package com.mcosta.mybooks.ui.scan

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TwoReadingsTest {
    private var now = 0L
    private val readings = TwoReadings(windowMs = 3_000) { now }

    @Test
    fun aPrintedIsbnCountsWhenTwoReadingsInARowAgree() {
        assertFalse(readings.agreed("9789720047144"))
        now += 300
        assertTrue(readings.agreed("9789720047144"))
    }

    @Test
    fun aDifferentReadingInBetweenStartsAgain() {
        readings.agreed("9789720047144")
        readings.agreed("9789725644942")
        assertFalse(readings.agreed("9789720047144"))
    }

    @Test
    fun readingsTooFarApartDontAgree() {
        readings.agreed("9789720047144")
        now += 5_000
        assertFalse(readings.agreed("9789720047144"))
    }
}
