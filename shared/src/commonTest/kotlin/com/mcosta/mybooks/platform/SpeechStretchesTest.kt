package com.mcosta.mybooks.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class SpeechStretchesTest {
    private val log = mutableListOf<String>()
    private fun listen(keepGoing: Boolean) = SpeechStretches(
        keepGoing, { log += "begin" }, { text, final -> log += if (final) "final $text" else text }, { log += "end ${it?.name}" },
    ).also { it.start() }

    @Test
    fun oneStretchEndsWithItsWords() {
        listen(false).apply { heard("I finished"); heard("I finished Emma"); ended(null) }
        assertEquals(listOf("begin", "I finished", "I finished Emma", "final I finished Emma", "end null"), log)
    }

    @Test
    fun silenceIsSaidOnlyWhenNothingWasAskedToStop() {
        listen(false).ended(SpeechProblem.NOTHING_HEARD)
        listen(false).apply { stop(); ended(SpeechProblem.NOTHING_HEARD) }
        assertEquals(listOf("begin", "end NOTHING_HEARD", "begin", "end null"), log)
    }

    @Test
    fun aNoteGoesOnAfterAPauseUntilSilence() {
        listen(true).apply { heard("one"); ended(null); heard("two"); ended(SpeechProblem.NOTHING_HEARD); ended(SpeechProblem.NOTHING_HEARD) }
        assertEquals(listOf("begin", "one", "final one", "begin", "two", "final two", "begin", "end null"), log)
    }

    @Test
    fun stoppingANoteKeepsTheLastWords() {
        listen(true).apply { heard("one"); stop(); ended(null); ended(null) }
        assertEquals(listOf("begin", "one", "final one", "end null"), log)
    }

    @Test
    fun aProblemIsSaid() {
        listen(true).ended(SpeechProblem.NETWORK)
        assertEquals(listOf("begin", "end NETWORK"), log)
    }

    @Test
    fun nothingIsSaidAfterLeaving() {
        listen(true).apply { abandon(); heard("one"); ended(null) }
        assertEquals(listOf("begin"), log)
    }
}
