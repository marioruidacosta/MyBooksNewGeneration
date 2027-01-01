package com.mcosta.mybooks.platform

enum class SpokenLanguage(val label: String) { ENGLISH("English"), PORTUGUESE("Português") }

/** Why listening ended by itself. */
enum class SpeechProblem(val message: String) {
    NOTHING_HEARD("Nothing was heard. Try again."),
    QUIET("Nothing was heard for a while, so the microphone is off."),
    NOT_ALLOWED("The microphone isn’t allowed. Allow it for Libravio in the phone’s settings, then try again."),
    NETWORK("Speaking needs an internet connection. Check it and try again."),
    LANGUAGE("This phone can’t listen in that language."),
    /** Still closing the last stretch, or another app is listening: tried again for a while. */
    BUSY("Couldn’t listen. Try again."),
    OTHER("Couldn’t listen. Try again."),
}

/** The phone's own speech to text. Its maker may get the sound; Libravio only gets the words. */
interface SpeechInput {
    /** The language last chosen on this device. */
    var language: SpokenLanguage

    /**
     * Starts listening (asking for the microphone the first time) in [language]. [keepGoing] goes on after a pause, until
     * stopped or long without words; otherwise it ends with the first phrase. [onText] gets the words so far, then once
     * more when they are final; [onEnd] what went wrong, or null. Both are called on the main thread.
     */
    fun listen(keepGoing: Boolean, onText: (text: String, final: Boolean) -> Unit, onEnd: (SpeechProblem?) -> Unit): Listening
}

interface Listening {
    /** Stops, keeping what was said. */
    fun stop()

    /** Stops, and says nothing more. */
    fun abandon()
}

/** Without any words for this long, the microphone is turned off: a note leaves time to think. */
private const val NOTE_QUIET_MS = 30_000L
private const val PHRASE_QUIET_MS = 10_000L

/**
 * The rules of listening, whatever does the recognising: [begin] starts one stretch of speech (told whether the last one
 * had no words), which reports to [heard] and then to [ended]. A stretch ends whenever the phone likes, often without words
 * though there was speech: that alone isn't the end. [now] is a clock in milliseconds. As the website's `voice/speech.ts`.
 */
class SpeechStretches(
    private val keepGoing: Boolean,
    private val begin: (afterSilence: Boolean) -> Unit,
    private val now: () -> Long,
    private val onText: (text: String, final: Boolean) -> Unit,
    private val onEnd: (SpeechProblem?) -> Unit,
) {
    var over = false
        private set
    private var stopping = false
    private var words = ""
    private var lastWords = 0L

    fun start() {
        lastWords = now()
        begin(false)
    }

    fun heard(text: String) {
        if (over || text.isBlank()) return
        words = text.trim()
        lastWords = now()
        onText(words, false)
    }

    /** The stretch is over; words already heard count, whatever [problem] came after them. */
    fun ended(problem: SpeechProblem?) {
        if (over) return
        val said = words
        words = ""
        if (said.isNotEmpty()) onText(said, true)
        when {
            stopping || (said.isNotEmpty() && !keepGoing) -> finish(null)
            problem != null && problem != SpeechProblem.NOTHING_HEARD && problem != SpeechProblem.BUSY -> finish(problem)
            said.isNotEmpty() -> begin(false)
            now() - lastWords < (if (keepGoing) NOTE_QUIET_MS else PHRASE_QUIET_MS) -> begin(true)
            problem == SpeechProblem.BUSY -> finish(problem)
            else -> finish(if (keepGoing) SpeechProblem.QUIET else SpeechProblem.NOTHING_HEARD)
        }
    }

    fun stop() {
        stopping = true
    }

    fun abandon() {
        over = true
    }

    private fun finish(problem: SpeechProblem?) {
        over = true
        onEnd(problem)
    }
}
