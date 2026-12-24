package com.mcosta.mybooks.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mcosta.mybooks.quotes.BookQuote
import com.mcosta.mybooks.quotes.StartQuotes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val START_QUOTE_TAG = "start-quote"
const val START_QUOTE_PORTRAIT_TAG = "start-quote-portrait"

/** The quote's fade when it leaves (the intro's). */
private const val FADE_MS = 350

/**
 * A writer's quote after the intro: the text, "— Author" and the work in italics, over the author's portrait when it
 * is already saved ([portraitUrl]). It stays until a tap ("Tap to continue"), then fades and calls [onDone]; with
 * animations off it just goes. While [held] (under the intro) a tap doesn't reach it.
 */
@Composable
fun StartQuote(quote: BookQuote, portraitUrl: String?, reduceMotion: Boolean, held: Boolean = false, onDone: () -> Unit) {
    val shown = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val leave = {
        if (!leaving) {
            leaving = true
            scope.launch {
                if (!reduceMotion) shown.animateTo(0f, tween(FADE_MS))
                onDone()
            }
        }
    }
    val colors = introColors()
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = shown.value }
            .background(colors.background)
            .pointerInput(held) { detectTapGestures { if (!held) leave() } }
            // The tap, for TalkBack too.
            .semantics { onClick(label = "Continue") { if (!held) leave(); true } }
            .testTag(START_QUOTE_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            // Scrolls when a long quote doesn't fit (large text on a small phone).
            Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (portraitUrl != null) {
                // Above the quote, never behind it (as the web's .start-quote__portrait): faded and grey.
                var loaded by remember { mutableStateOf(false) }
                val alpha by animateFloatAsState(if (loaded) 0.3f else 0f, tween(if (reduceMotion) 0 else 600))
                AsyncImage(
                    model = portraitUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
                    onSuccess = { loaded = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally).height(160.dp).testTag(START_QUOTE_PORTRAIT_TAG)
                        .graphicsLayer { this.alpha = alpha },
                )
            }
            Text(
                quote.text,
                color = colors.ink,
                style = MaterialTheme.typography.headlineSmall.copy(localeList = LocaleList(quote.lang)),
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
            )
            Column {
                Text("— ${quote.author}", color = colors.soft, style = MaterialTheme.typography.bodyLarge)
                Text(quote.work, color = colors.soft, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
            }
        }
        Text(
            "Tap to continue",
            color = colors.soft.copy(alpha = 0.75f),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
        )
    }
}

/**
 * Opening the app when [show]: the intro, then the quote, which waits under the intro so the intro's fade shows it.
 * [onIntroGone] is called between the two, [onDone] at the end.
 * Once the quote is on screen its author's portrait is looked up on [scope] (the app's), for the next time.
 */
@Composable
fun Opening(
    show: Boolean,
    quotes: StartQuotes,
    reduceMotion: Boolean,
    scope: CoroutineScope,
    onIntroGone: () -> Unit = {},
    onDone: () -> Unit,
) {
    var intro by remember { mutableStateOf(show) }
    var quoting by remember { mutableStateOf(show) }
    if (quoting) {
        val quote = remember { quotes.pick() }
        val portrait = remember { quotes.portraits?.cached(quote.wiki) }
        LaunchedEffect(quote) { scope.launch { quotes.portraits?.refresh(quote.wiki) } }
        StartQuote(quote, portrait, reduceMotion, held = intro) {
            quoting = false
            onDone()
        }
    }
    if (intro) {
        LaunchIntro(reduceMotion) {
            intro = false
            onIntroGone()
        }
    }
}
