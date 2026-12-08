package com.mcosta.mybooks.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLook
import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.domain.currentOccasion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val LAUNCH_INTRO_TAG = "launch-intro"

/** Whether the intro has played since the app started: kept as long as the app runs, not across restarts. */
object LaunchIntroShown {
    var value = false
}

/** The owl appears, then the name rises beside it: when each starts, and for how long. */
private const val OWL_MS = 600
private const val WORD_MS = 750
private const val WORD_DELAY_MS = 500L
private const val SHELF_DELAY_MS = 1350L
private const val SHELF_MS = 720
/** The whole intro before it fades: the owl, the name and the shelf line, then a moment to read it. */
private const val SHOW_MS = 2500L
private const val BRIEF_MS = 500L
private const val FADE_MS = 350

/**
 * The opening's colours, the chosen look's as on the web: its paper, the name in its ink (gold on Night and Midnight,
 * burgundy on Sepia, as the web's wordmark), soft ink for the greeting and the quote's caption, the accent for the
 * shelf. The launch screen before it has the same paper (on Android 13+; launch_background before), so starting the
 * app doesn't flash.
 */
internal class IntroColors(val background: Color, val word: Color, val ink: Color, val soft: Color, val shelf: Color)

/** The opening's colours in the current look; the quote after the intro uses them too. */
@Composable
internal fun introColors(): IntroColors {
    val c = MaterialTheme.colorScheme
    val word = when (LocalLook.current) {
        Look.NIGHT -> Color(0xFFF3DCA6)
        Look.MIDNIGHT -> Color(0xFFF0D9A0)
        Look.SEPIA -> Color(0xFF6E2420)
        else -> c.onBackground
    }
    return IntroColors(c.background, word, c.onBackground, c.onSurfaceVariant, c.primary)
}

/**
 * Opening the app, as on the website: the owl (dressed for [occasion]) appears, the name rises in beside it, a shelf
 * line draws under them with the day's greeting, then it all fades into the app and [onDone] is called. A tap skips it; with animations off it all just shows briefly.
 * It says nothing to screen readers that the app doesn't.
 */
@Composable
fun LaunchIntro(reduceMotion: Boolean, occasion: Occasion = currentOccasion(), onDone: () -> Unit) {
    val owl = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val word = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val shelf = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val shown = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val leave = {
        if (!leaving) {
            leaving = true
            scope.launch {
                shown.animateTo(0f, tween(FADE_MS))
                onDone()
            }
        }
    }
    LaunchedEffect(Unit) {
        if (reduceMotion) {
            delay(BRIEF_MS)
        } else {
            coroutineScope {
                launch { owl.animateTo(1f, tween(OWL_MS, easing = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f))) }
                launch {
                    delay(WORD_DELAY_MS)
                    word.animateTo(1f, tween(WORD_MS, easing = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f)))
                }
                launch {
                    delay(SHELF_DELAY_MS)
                    shelf.animateTo(1f, tween(SHELF_MS, easing = FastOutSlowInEasing))
                }
                launch { delay(SHOW_MS) }
            }
        }
        leave()
    }
    val colors = introColors()
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = shown.value }
            .background(colors.background)
            .pointerInput(Unit) { detectTapGestures { leave() } }
            .clearAndSetSemantics { testTag = LAUNCH_INTRO_TAG },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.width(IntrinsicSize.Max)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    occasion.owlFace,
                    contentDescription = null,
                    modifier = Modifier.size(88.dp).graphicsLayer {
                        val p = owl.value
                        alpha = p
                        scaleX = 0.8f + 0.2f * p
                        scaleY = 0.8f + 0.2f * p
                    },
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    APP_NAME,
                    color = colors.word,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    // In dp, not sp, and on one line: with the owl beside it, a large font scale would break the name.
                    fontSize = with(LocalDensity.current) { 52.dp.toSp() },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        val p = word.value
                        alpha = p
                        translationY = (1f - p) * size.height * 0.3f
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().height(3.dp)
                    .graphicsLayer {
                        scaleX = shelf.value
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(colors.shelf, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                occasion.greeting,
                color = colors.soft,
                fontSize = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = word.value },
            )
        }
    }
}
