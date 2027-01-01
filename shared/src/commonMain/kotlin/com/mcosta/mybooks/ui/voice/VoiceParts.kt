package com.mcosta.mybooks.ui.voice

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mcosta.mybooks.platform.Listening
import com.mcosta.mybooks.platform.SpeechInput
import com.mcosta.mybooks.platform.SpeechProblem
import com.mcosta.mybooks.platform.SpokenLanguage
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.segmentShape
import com.mcosta.mybooks.data.Look

/** The phone's speech to text; null where it has none: there is no microphone then. */
val LocalSpeechInput = staticCompositionLocalOf<SpeechInput?> { null }

/** Listening as a screen needs it: on or off, in which language, and what went wrong. */
@Stable
class ListeningState internal constructor(private val speech: SpeechInput, private val onText: (String, Boolean) -> Unit, private val onDone: () -> Unit) {
    var on by mutableStateOf(false)
        private set
    var problem by mutableStateOf<SpeechProblem?>(null)
        private set
    var language by mutableStateOf(speech.language)
        private set
    private var session: Listening? = null

    /** Nobody ended it: after a pause it listens again. */
    private var goesOn = false

    fun start() {
        session?.abandon()
        problem = null
        on = true
        goesOn = true
        language = speech.language
        session = speech.listen(onText) { wrong ->
            session = null
            goesOn = false
            on = false
            problem = wrong
            onDone()
        }
    }

    fun stop() {
        goesOn = false
        session?.stop()
    }

    /** Stops at once, and forgets what was being said. */
    fun cancel() {
        goesOn = false
        pause()
    }

    /** As [cancel], until [resume]. */
    fun pause() {
        session?.abandon()
        session = null
        on = false
        problem = null
    }

    /** Listens again after [pause], unless it was ended. */
    fun resume() {
        if (goesOn && !on) start()
    }

    /** Another language starts again at once: nothing said in it was understood. */
    fun speak(next: SpokenLanguage) {
        speech.language = next
        language = next
        if (on) start()
    }
}

/** Null where the phone can't listen. Leaving the screen or the app stops it. */
@Composable
fun rememberListening(onDone: () -> Unit = {}, onText: (text: String, final: Boolean) -> Unit): ListeningState? {
    val speech = LocalSpeechInput.current ?: return null
    val heard by rememberUpdatedState(onText)
    val done by rememberUpdatedState(onDone)
    val state = remember(speech) { ListeningState(speech, { text, final -> heard(text, final) }, { done() }) }
    DisposableEffect(state) { onDispose { state.cancel() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { state.stop() }
    return state
}

@Composable
fun MicButton(on: Boolean, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    IconButton(
        onClick, modifier,
        colors = if (on) IconButtonDefaults.iconButtonColors(scheme.primary, scheme.onPrimary) else IconButtonDefaults.iconButtonColors(contentColor = scheme.primary),
    ) { Icon(if (on) Icons.Filled.Mic else Icons.Outlined.Mic, if (on) "Stop listening" else label) }
}

private val bars = listOf(10, 18, 30, 22, 40, 46, 28, 38, 24, 34, 16, 26, 12)

/** The sound's shape, moving while it listens. */
@Composable
private fun Wave(height: Dp, bar: Dp, gap: Dp) {
    val style = LocalLookStyle.current
    val colour = style?.progress ?: MaterialTheme.colorScheme.primary
    val shape = if (style?.look == Look.INK) RectangleShape else RoundedCornerShape(bar / 2)
    val still = LocalReduceMotion.current
    val moving = rememberInfiniteTransition()
    Row(Modifier.height(height).clearAndSetSemantics {}, Arrangement.spacedBy(gap), Alignment.CenterVertically) {
        bars.forEachIndexed { i, tall ->
            val scale = moving.animateFloat(
                0.35f, 1f,
                infiniteRepeatable(tween(1_100), RepeatMode.Reverse, StartOffset(i * 130, StartOffsetType.FastForward)),
            )
            Box(
                Modifier.width(bar).height(height * (tall / 46f))
                    .graphicsLayer { scaleY = if (still) 1f else scale.value }
                    .background(colour, shape),
            )
        }
    }
}

@Composable
private fun LanguageChoice(language: SpokenLanguage, onChange: (SpokenLanguage) -> Unit) {
    SingleChoiceSegmentedButtonRow {
        SpokenLanguage.entries.forEachIndexed { i, l ->
            SegmentedButton(l == language, { onChange(l) }, segmentShape(i, SpokenLanguage.entries.size), icon = {}) { Text(l.label) }
        }
    }
}

private val examples = mapOf(
    SpokenLanguage.ENGLISH to listOf("I’m on page 150 of Emma", "I finished Emma", "Add Dune to read", "Where is Piranesi?"),
    SpokenLanguage.PORTUGUESE to listOf("Estou na página 150 de Emma", "Acabei Emma", "Adiciona Dune para ler", "Onde está Piranesi?"),
)

/** Listening, in one line: for a text, and for a search with its results. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListeningStrip(listening: ListeningState, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Wave(24.dp, 3.dp, 2.dp)
        Text("Listening…", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        LanguageChoice(listening.language, listening::speak)
        OutlinedButton(onClick = listening::stop) { Text("Stop") }
    }
}

/** What the search shows until something is said: what can be said, the language and Stop. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListeningPanel(listening: ListeningState, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Wave(48.dp, 5.dp, 4.dp)
        Text(
            "Listening…", Modifier.padding(top = 12.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleLarge,
        )
        Text("Say a title or an author, or:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.padding(top = 8.dp, bottom = 20.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            for (example in examples.getValue(listening.language)) {
                Text("“$example”", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), itemVerticalAlignment = Alignment.CenterVertically) {
            LanguageChoice(listening.language, listening::speak)
            OutlinedButton(onClick = listening::stop) { Text("Stop") }
        }
    }
}

/** What was asked for aloud, to confirm. */
@Composable
fun VoiceCardView(card: VoiceCard, onChoose: (Long) -> Unit, onAct: (VoiceAct) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(card.title, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLarge)
        when (card) {
            is VoiceCard.Pick -> Column(Modifier.padding(top = 8.dp)) {
                for ((book, note) in card.books) {
                    HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().clickable { onChoose(book.id) }.heightIn(min = 56.dp).padding(vertical = 8.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        BookCover(book.coverUrl, Modifier.width(36.dp).height(54.dp), title = book.title, authors = book.authors)
                        Text(book.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        if (note.isNotEmpty()) Text(
                            note, Modifier.weight(0.5f), textAlign = TextAlign.End,
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            is VoiceCard.Ask -> {
                card.text?.let { Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge) }
                card.book?.let { book ->
                    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        BookCover(book.coverUrl, Modifier.width(56.dp).height(84.dp), title = book.title, authors = book.authors)
                        Column(Modifier.weight(1f)) {
                            Text(book.title, style = MaterialTheme.typography.titleMedium)
                            if (book.authors.isNotBlank()) Text(book.authors, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            card.line?.let { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) }
                            card.more?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                if (card.buttons.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
                    card.buttons.forEachIndexed { i, button ->
                        val fill = Modifier.weight(1f).heightIn(min = 48.dp)
                        if (i == card.buttons.lastIndex) Button(onClick = { onAct(button.act) }, modifier = fill) { Text(button.label, textAlign = TextAlign.Center) }
                        else OutlinedButton(onClick = { onAct(button.act) }, modifier = fill) { Text(button.label, textAlign = TextAlign.Center) }
                    }
                }
            }
        }
    }
}

private val sentenceEnd = Regex("(^|[.!?…]\\s*|\\n)$")

/** [said] after what is there: a space between, and a capital to start a sentence. */
internal fun joined(before: String, said: String): String {
    val words = if (sentenceEnd.containsMatchIn(before)) said.replaceFirstChar { it.uppercaseChar() } else said
    return if (before.isEmpty() || before.last().isWhitespace()) before + words else "$before $words"
}

/** What a [SpokenField] remembers between words: what was there before them, and what it last wrote. */
private class Spoken {
    var before = ""
    var written: String? = null
}

/**
 * A text box ([field]) with a microphone: what is said is added at the end, as it is heard. [field] gets what keeps its
 * end free for the microphone (a trailing icon), or null where the phone can't listen.
 */
@Composable
fun SpokenField(
    /** What the text is, for the microphone's name: "Speak your notes". */
    label: String,
    value: String,
    onChange: (String) -> Unit,
    limit: Int = Int.MAX_VALUE,
    /** The speaking is over: what is there can be saved. */
    onDone: () -> Unit = {},
    /** The height of what the field shows under its box. */
    below: Dp = 0.dp,
    field: @Composable (trailing: (@Composable () -> Unit)?) -> Unit,
) {
    val now by rememberUpdatedState(value)
    val spoken = remember { Spoken() }
    val listening = rememberListening(onDone = onDone) { said, final ->
        // Typed in meanwhile: the words go after that.
        val typed = now
        if (spoken.written != typed && typed != spoken.before) spoken.before = typed
        val text = joined(spoken.before, said).take(limit)
        spoken.written = text
        onChange(text)
        if (final) spoken.before = text
    }
    if (listening == null) return field(null)
    Column {
        Box {
            field { Spacer(Modifier.size(48.dp)) }
            MicButton(listening.on, label, Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp + below)) {
                if (listening.on) listening.stop() else {
                    spoken.before = value
                    spoken.written = value
                    listening.start()
                }
            }
        }
        if (listening.on) ListeningStrip(listening)
        SpeechProblemText(listening.problem)
    }
}

/** Why listening ended by itself. */
@Composable
fun SpeechProblemText(problem: SpeechProblem?, modifier: Modifier = Modifier) {
    if (problem != null) Text(
        problem.message, modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Assertive },
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
    )
}
