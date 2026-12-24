package com.mcosta.mybooks.ui

import com.mcosta.mybooks.ui.components.OwlMove
import com.mcosta.mybooks.ui.components.frameAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which of a clip's frames shows when; 0 is the still owl. web/src/brand/owlClips.test.ts has the same numbers. */
class OwlMoveTest {
    @Test
    fun theTurnBeginsAndEndsOnTheStillOwl() {
        assertEquals(0, OwlMove.TURN.frameAt(-1))
        assertEquals(1, OwlMove.TURN.frameAt(0))
        assertEquals(1, OwlMove.TURN.frameAt(39))
        assertEquals(2, OwlMove.TURN.frameAt(40))
        assertEquals(0, OwlMove.TURN.frameAt(1_199))
        assertNull(OwlMove.TURN.frameAt(1_200))
    }

    @Test
    fun theReadingOwlRestsBetweenPlaysAndStopsAfterThree() {
        assertEquals(1, OwlMove.PAGE.frameAt(0))
        assertEquals(0, OwlMove.PAGE.frameAt(1_160))
        assertEquals(0, OwlMove.PAGE.frameAt(7_159))
        assertEquals(1, OwlMove.PAGE.frameAt(7_160))
        assertEquals(1, OwlMove.PAGE.frameAt(14_320))
        assertEquals(0, OwlMove.PAGE.frameAt(15_479))
        assertNull(OwlMove.PAGE.frameAt(15_480))
    }

    @Test
    fun theHopPlaysOnce() {
        assertEquals(1, OwlMove.HOP.frameAt(0))
        assertEquals(27, OwlMove.HOP.frameAt(1_040))
        assertEquals(0, OwlMove.HOP.frameAt(1_119))
        assertNull(OwlMove.HOP.frameAt(1_120))
    }
}
