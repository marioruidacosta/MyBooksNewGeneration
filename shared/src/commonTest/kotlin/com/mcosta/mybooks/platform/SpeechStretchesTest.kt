package com.mcosta.mybooks.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class SpeechStretchesTest {
    private val log = mutableListOf<String>()
    private var seconds = 0
    private fun listen(keepGoing: Boolean) = SpeechStretches(
        keepGoing, { afterSilence -> log += if (afterSilence) "again" else "begin" }, { seconds * 1_000L }, { text, final -> log += if (final) "final $text" else text }, { log += "end ${it?.name}" },
    ).also { it.start() }

    @Test
    fun oneStretchEndsWithItsWords() {
        listen(false).apply { heard("I finished"); heard("I finished Emma"); ended(null) }
        assertEquals(listOf("begin", "I finished", "I finished Emma", "final I finished Emma", "end null"), log)
    }

    @Test
    fun aPhraseNotUnderstoodCanBeSaidAgain() {
        listen(false).apply { ended(SpeechProblem.NOTHING_HEARD); ended(null); heard("Emma"); ended(null) }
        assertEquals(listOf("begin", "again", "again", "Emma", "final Emma", "end null"), log)
    }

    @Test
    fun tenSecondsWithoutWordsEndASearch() {
        listen(false).apply { seconds = 9; ended(SpeechProblem.NOTHING_HEARD); seconds = 10; ended(SpeechProblem.NOTHING_HEARD) }
        assertEquals(listOf("begin", "again", "end NOTHING_HEARD"), log)
    }

    @Test
    fun silenceIsNotSaidWhenAskedToStop() {
        listen(false).apply { stop(); ended(SpeechProblem.NOTHING_HEARD) }
        assertEquals(listOf("begin", "end null"), log)
    }

    @Test
    fun aNoteGoesOnAfterAPauseAndAPhraseNotUnderstood() {
        listen(true).apply { heard("one"); ended(null); ended(SpeechProblem.NOTHING_HEARD); heard("two"); ended(null) }
        assertEquals(listOf("begin", "one", "final one", "begin", "again", "two", "final two", "begin"), log)
    }

    @Test
    fun halfAMinuteWithoutWordsEndsANoteAndIsSaid() {
        listen(true).apply {
            seconds = 20; heard("one"); ended(null)
            seconds = 49; ended(SpeechProblem.NOTHING_HEARD)
            seconds = 50; ended(SpeechProblem.NOTHING_HEARD)
        }
        assertEquals(listOf("begin", "one", "final one", "begin", "again", "end QUIET"), log)
    }

    @Test
    fun aProblemAfterWordsIsSaidInANote() {
        listen(true).apply { heard("one"); ended(SpeechProblem.NETWORK) }
        assertEquals(listOf("begin", "one", "final one", "end NETWORK"), log)
    }

    @Test
    fun stoppingANoteKeepsTheLastWords() {
        listen(true).apply { heard("one"); stop(); ended(null); ended(null) }
        assertEquals(listOf("begin", "one", "final one", "end null"), log)
    }

    @Test
    fun aBusyPhoneIsTriedAgainThenSaid() {
        listen(true).apply { ended(SpeechProblem.BUSY); seconds = 30; ended(SpeechProblem.BUSY) }
        assertEquals(listOf("begin", "again", "end BUSY"), log)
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
