package com.mcosta.mybooks.platform

enum class SpokenLanguage(val label: String) { ENGLISH("English"), PORTUGUESE("Português") }

/** Why listening ended without words. */
enum class SpeechProblem(val message: String) {
    NOTHING_HEARD("Nothing was heard. Try again."),
    NOT_ALLOWED("The microphone isn’t allowed. Allow it for Libravio in the phone’s settings, then try again."),
    NETWORK("Speaking needs an internet connection. Check it and try again."),
    LANGUAGE("This phone can’t listen in that language."),
    OTHER("Couldn’t listen. Try again."),
}

/** The phone's own speech to text. Its maker may get the sound; Libravio only gets the words. */
interface SpeechInput {
    /** The language last chosen on this device. */
    var language: SpokenLanguage

    /**
     * Starts listening (asking for the microphone the first time) in [language]. [keepGoing] goes on after a pause, until
     * stopped or nothing more is said. [onText] gets the words so far, then once more when they are final; [onEnd] what
     * went wrong, or null. Both are called on the main thread.
     */
    fun listen(keepGoing: Boolean, onText: (text: String, final: Boolean) -> Unit, onEnd: (SpeechProblem?) -> Unit): Listening
}

interface Listening {
    /** Stops, keeping what was said. */
    fun stop()

    /** Stops, and says nothing more. */
    fun abandon()
}

/**
 * The rules of listening, whatever does the recognising: [begin] starts one stretch of speech, which reports to [heard] and
 * then to [ended]. As the website's `voice/speech.ts`.
 */
class SpeechStretches(
    private val keepGoing: Boolean,
    private val begin: () -> Unit,
    private val onText: (text: String, final: Boolean) -> Unit,
    private val onEnd: (SpeechProblem?) -> Unit,
) {
    var over = false
        private set
    private var stopping = false
    private var words = ""

    fun start() {
        words = ""
        begin()
    }

    fun heard(text: String) {
        if (over || text.isBlank()) return
        words = text.trim()
        onText(words, false)
    }

    /** The stretch is over; words already heard count, whatever [problem] came after them. */
    fun ended(problem: SpeechProblem?) {
        if (over) return
        if (words.isNotEmpty()) {
            onText(words, true)
            if (keepGoing && !stopping && (problem == null || problem == SpeechProblem.NOTHING_HEARD)) start() else finish(null)
            return
        }
        val silence = problem == null || problem == SpeechProblem.NOTHING_HEARD
        finish(if (silence && (stopping || keepGoing)) null else problem ?: SpeechProblem.NOTHING_HEARD)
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
