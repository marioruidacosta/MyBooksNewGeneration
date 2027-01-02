package com.mcosta.mybooks.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class SpeechStretchesTest {
    private val log = mutableListOf<String>()
    private var seconds = 0
    private fun listen() = SpeechStretches(
        { afterSilence -> log += if (afterSilence) "again" else "begin" }, { seconds * 1_000L }, { text, final -> log += if (final) "final $text" else text }, { log += "end ${it?.name}" },
    ).also { it.start() }

    @Test
    fun silenceIsNotSaidWhenAskedToStop() {
        listen().apply { stop(); ended(SpeechProblem.NOTHING_HEARD) }
        assertEquals(listOf("begin", "end null"), log)
    }

    @Test
    fun aNoteGoesOnAfterAPauseAndAPhraseNotUnderstood() {
        listen().apply { heard("one"); ended(null); ended(SpeechProblem.NOTHING_HEARD); heard("two"); ended(null) }
        assertEquals(listOf("begin", "one", "final one", "begin", "again", "two", "final two", "begin"), log)
    }

    @Test
    fun halfAMinuteWithoutWordsEndsItAndIsSaid() {
        listen().apply {
            seconds = 20; heard("one"); ended(null)
            seconds = 49; ended(SpeechProblem.NOTHING_HEARD)
            seconds = 50; ended(SpeechProblem.NOTHING_HEARD)
        }
        assertEquals(listOf("begin", "one", "final one", "begin", "again", "end NOTHING_HEARD"), log)
    }

    @Test
    fun aProblemAfterWordsIsSaid() {
        listen().apply { heard("one"); ended(SpeechProblem.NETWORK) }
        assertEquals(listOf("begin", "one", "final one", "end NETWORK"), log)
    }

    @Test
    fun stoppingANoteKeepsTheLastWords() {
        listen().apply { heard("one"); stop(); ended(null); ended(null) }
        assertEquals(listOf("begin", "one", "final one", "end null"), log)
    }

    @Test
    fun aBusyPhoneIsTriedAgainThenSaid() {
        listen().apply { ended(SpeechProblem.BUSY); seconds = 30; ended(SpeechProblem.BUSY) }
        assertEquals(listOf("begin", "again", "end BUSY"), log)
    }

    @Test
    fun aProblemIsSaid() {
        listen().ended(SpeechProblem.NETWORK)
        assertEquals(listOf("begin", "end NETWORK"), log)
    }

    @Test
    fun leavingAtAPhraseStartsNothing() {
        var listening: SpeechStretches? = null
        listening = SpeechStretches({ log += "begin" }, { 0L }, { text, final -> log += text; if (final) listening?.abandon() }, { log += "end" })
        listening.apply { start(); heard("enough"); ended(null) }
        assertEquals(listOf("begin", "enough", "enough"), log)
    }

    @Test
    fun nothingIsSaidAfterLeaving() {
        listen().apply { abandon(); heard("one"); ended(null) }
        assertEquals(listOf("begin"), log)
    }
}
