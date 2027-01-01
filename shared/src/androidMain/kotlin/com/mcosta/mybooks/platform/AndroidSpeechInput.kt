package com.mcosta.mybooks.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** How long the phone may take to hand over the last words after Stop. */
private const val LAST_WORDS_MS = 2_000L

/** Before listening again after a stretch without words: the phone may still be closing the last one. */
private const val RESTART_MS = 250L

/** Android's [SpeechRecognizer]: the phone's own, usually Google's. */
class AndroidSpeechInput(private val activity: ComponentActivity, private val results: ActivityResults) : SpeechInput {
    private val kept = activity.getSharedPreferences("voice", Context.MODE_PRIVATE)

    override var language: SpokenLanguage
        get() = SpokenLanguage.entries.find { it.name == kept.getString("language", null) }
            ?: if (Locale.getDefault().language == "pt") SpokenLanguage.PORTUGUESE else SpokenLanguage.ENGLISH
        set(value) = kept.edit { putString("language", value.name) }

    override fun listen(keepGoing: Boolean, onText: (String, Boolean) -> Unit, onEnd: (SpeechProblem?) -> Unit): Listening {
        val session = Session(keepGoing, onText, onEnd)
        session.open()
        return session
    }

    private inner class Session(keepGoing: Boolean, onText: (String, Boolean) -> Unit, onEnd: (SpeechProblem?) -> Unit) : Listening, RecognitionListener {
        private val spoken = language
        private var recognizer: SpeechRecognizer? = null
        private var waiting: Job? = null
        private val stretches = SpeechStretches(keepGoing, ::begin, SystemClock::elapsedRealtime, onText) { problem ->
            close()
            onEnd(problem)
        }

        fun open() {
            waiting = activity.lifecycleScope.launch {
                val allowed = ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ||
                    results.launch(ActivityResultContracts.RequestPermission(), Manifest.permission.RECORD_AUDIO)
                if (allowed) stretches.start() else stretches.ended(SpeechProblem.NOT_ALLOWED)
            }
        }

        /** Between two stretches: nothing is listening. */
        private var pausing = false

        private fun begin(afterSilence: Boolean) {
            if (!afterSilence) return listen()
            pausing = true
            waiting = activity.lifecycleScope.launch {
                delay(RESTART_MS)
                pausing = false
                listen()
            }
        }

        private fun listen() {
            val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(activity).also {
                it.setRecognitionListener(this)
                recognizer = it
            }
            try {
                r.startListening(request())
            } catch (_: SecurityException) {
                // The permission was taken back meanwhile.
                stretches.ended(SpeechProblem.NOT_ALLOWED)
            }
        }

        private fun request() =
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag(spoken, Locale.getDefault()))
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

        override fun stop() {
            if (stretches.over) return
            stretches.stop()
            val listening = recognizer
            // Not listening (the phone is still asking for the microphone, or between two stretches).
            if (listening == null || pausing) {
                waiting?.cancel()
                return stretches.ended(null)
            }
            listening.stopListening()
            waiting = activity.lifecycleScope.launch {
                delay(LAST_WORDS_MS)
                stretches.ended(null)
            }
        }

        override fun abandon() {
            stretches.abandon()
            waiting?.cancel()
            close()
        }

        private fun close() {
            recognizer?.destroy()
            recognizer = null
        }

        private fun hear(results: Bundle?) {
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(stretches::heard)
        }

        override fun onPartialResults(partialResults: Bundle?) = hear(partialResults)
        override fun onResults(results: Bundle?) {
            waiting?.cancel()
            hear(results)
            stretches.ended(null)
        }

        override fun onError(error: Int) {
            waiting?.cancel()
            stretches.ended(speechProblem(error))
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}

/** Portugal's Portuguese, and the phone's own English when it has one. */
internal fun localeTag(language: SpokenLanguage, phone: Locale): String = when (language) {
    SpokenLanguage.PORTUGUESE -> "pt-PT"
    SpokenLanguage.ENGLISH -> if (phone.language == "en" && phone.country.isNotEmpty()) phone.toLanguageTag() else "en-GB"
}

internal fun speechProblem(error: Int): SpeechProblem = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechProblem.NOTHING_HEARD
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SpeechProblem.BUSY
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechProblem.NOT_ALLOWED
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> SpeechProblem.NETWORK
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> SpeechProblem.LANGUAGE
    else -> SpeechProblem.OTHER
}
