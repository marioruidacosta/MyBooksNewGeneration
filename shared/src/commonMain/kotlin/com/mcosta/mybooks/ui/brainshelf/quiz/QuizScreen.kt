package com.mcosta.mybooks.ui.brainshelf.quiz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.brainshelf.Explanation
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.QuizAnswered
import com.mcosta.mybooks.brainshelf.QuizCurrent
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.ui.brainshelf.arcade.ArcadeNav
import com.mcosta.mybooks.ui.brainshelf.arcade.Button3D
import com.mcosta.mybooks.ui.brainshelf.arcade.DarkInk
import com.mcosta.mybooks.ui.brainshelf.arcade.FinishInfo
import com.mcosta.mybooks.ui.brainshelf.arcade.FinishScreen
import com.mcosta.mybooks.ui.brainshelf.arcade.GameFrame
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalArcadeDay
import com.mcosta.mybooks.ui.brainshelf.arcade.LocalBrainshelfPalette
import com.mcosta.mybooks.ui.brainshelf.arcade.Pill
import com.mcosta.mybooks.ui.brainshelf.arcade.PowerUp
import com.mcosta.mybooks.ui.brainshelf.arcade.RightColor
import com.mcosta.mybooks.ui.brainshelf.arcade.WrongColor
import com.mcosta.mybooks.ui.brainshelf.arcade.finishDetail
import com.mcosta.mybooks.ui.brainshelf.arcade.game
import com.mcosta.mybooks.ui.brainshelf.arcade.potFor
import com.mcosta.mybooks.ui.brainshelf.common.ErrorBanner
import com.mcosta.mybooks.ui.brainshelf.common.ExplanationText
import com.mcosta.mybooks.ui.brainshelf.common.GiveUpButton
import com.mcosta.mybooks.ui.brainshelf.common.PracticeBanner
import com.mcosta.mybooks.ui.brainshelf.common.politeLive

private val LETTERS = listOf("A", "B", "C", "D")

@Composable
fun QuizScreen(viewModel: QuizViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nav = LocalArcadeDay.current
    val attempt = state.view?.attempt
    // The day behind the finish screen's bar and Next button follows this game.
    LaunchedEffect(attempt) { if (attempt != null) nav?.day?.apply(Kind.BOOKS_QUIZ, attempt) }
    QuizContent(state, viewModel::next, viewModel::answer, viewModel::fiftyFifty, viewModel::giveUp, viewModel::retry, modifier)
}

/** What TalkBack hears as the clock runs down: only at 10 and at 5 seconds. */
private fun announcement(seconds: Int): String = when {
    seconds in 1..5 -> "5 seconds left"
    seconds in 6..10 -> "10 seconds left"
    else -> ""
}

/** Books Quiz, drawn from [state]: start, a question with its clock, the result of an answer, and the finish. */
@Composable
fun QuizContent(
    state: QuizUiState,
    onNext: () -> Unit,
    onAnswer: (Int) -> Unit,
    onFiftyFifty: () -> Unit,
    onGiveUp: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nav = LocalArcadeDay.current
    val view = state.view
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        if (view == null) {
            val error = state.error
            if (error != null) {
                ErrorBanner(error, onRetry, Modifier.padding(16.dp))
            } else {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@Column
        }
        val attempt = view.attempt
        val answered = attempt.quiz?.answered.orEmpty()
        val current = attempt.quiz?.current
        val playing = attempt.status == Status.PLAYING
        val lastAnswered = answered.lastOrNull()?.takeIf { current == null && playing }
        if (attempt.practice) PracticeBanner()
        GameFrame(
            Kind.BOOKS_QUIZ, lives = null, pot = potFor(view), onBack = { nav?.onBoard?.invoke() },
            topRight = if (current != null) ({ Timer(state.secondsLeft) }) else null,
        ) {
            state.error?.let { ErrorBanner(it, onRetry) }
            if (!playing) Finished(view, state.solvedPulse > 0, nav)
            Steps(answered, view.public.count, playing, showingResult = lastAnswered != null)
            if (playing && state.combo >= 2) Combo(state.combo)
            when {
                current != null -> Question(current, state, onAnswer, onNext)
                lastAnswered != null -> Result(lastAnswered, answered.size, state.busy, onNext)
                playing -> Start(view.public.count, state.busy, onNext)
            }
            if (playing) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (state.canFiftyFifty) PowerUp("50:50", onFiftyFifty, enabled = !state.busy, cost = "−50%")
                    GiveUpButton(attempt.practice, state.busy, onGiveUp)
                }
                Text(
                    if (current != null) announcement(state.secondsLeft) else "",
                    Modifier.testTag("quiz-time-status").semantics { liveRegion = LiveRegionMode.Polite }.size(1.dp),
                    color = Color.Transparent,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The countdown ring and number; drawn only, TalkBack hears the time at 10 and 5 seconds instead. */
@Composable
private fun Timer(seconds: Int) {
    val p = LocalBrainshelfPalette.current
    val color = if (seconds <= 5) p.error else p.goldInk
    Pill(Modifier.clearAndSetSemantics {}) {
        Canvas(Modifier.size(22.dp)) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(p.lineStrong, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            drawArc(color, -90f, 360f * seconds / QUIZ_SECONDS, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Spacer(Modifier.width(6.dp))
        Text("$seconds", color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Steps(answered: List<QuizAnswered>, count: Int, playing: Boolean, showingResult: Boolean) {
    val p = LocalBrainshelfPalette.current
    val step = minOf(count, if (showingResult) answered.size else answered.size + 1)
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Question $step of $count" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(count) { i ->
            val done = answered.getOrNull(i)
            val color = when {
                done?.correct == true -> RightColor
                done != null -> WrongColor
                playing && i == answered.size -> Kind.BOOKS_QUIZ.game
                else -> p.surfaceStrong
            }
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(color))
        }
    }
}

@Composable
private fun Combo(combo: Int) {
    Row {
        Text("🔥 ", Modifier.clearAndSetSemantics {})
        Text("$combo in a row", color = LocalBrainshelfPalette.current.goldInk, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    val p = LocalBrainshelfPalette.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun Start(count: Int, busy: Boolean, onStart: () -> Unit) {
    val p = LocalBrainshelfPalette.current
    Panel {
        Text("$count questions about books, $QUIZ_SECONDS seconds each. The clock starts when you tap Start.", color = p.ink)
        Button3D("Start", onStart, p.goldFill, p.onGold, Modifier.fillMaxWidth(), enabled = !busy)
    }
}

@Composable
private fun Prompt(number: Int, prompt: String) {
    val p = LocalBrainshelfPalette.current
    Panel {
        Text("Question $number", color = p.inkSoft, style = MaterialTheme.typography.labelLarge)
        Text(prompt, Modifier.semantics { heading() }, color = p.ink, style = MaterialTheme.typography.titleLarge)
    }
}

private enum class Tone { PLAIN, RIGHT, WRONG, DIM }

/** One answer with its letter; [onClick] null shows it disabled. */
@Composable
private fun Answer(index: Int, text: String, tone: Tone, onClick: (() -> Unit)?) {
    val p = LocalBrainshelfPalette.current
    val (bg, ink) = when (tone) {
        Tone.RIGHT -> RightColor to DarkInk
        Tone.WRONG -> WrongColor to DarkInk
        else -> p.surfaceStrong to p.ink
    }
    Row(
        Modifier.fillMaxWidth().alpha(if (tone == Tone.DIM) 0.45f else 1f).clip(RoundedCornerShape(14.dp)).background(bg)
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Kind.BOOKS_QUIZ.game), contentAlignment = Alignment.Center) {
            Text(LETTERS[index], color = DarkInk, fontWeight = FontWeight.Bold)
        }
        Text(text, Modifier.padding(start = 12.dp), color = ink, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Question(current: QuizCurrent, state: QuizUiState, onAnswer: (Int) -> Unit, onNext: () -> Unit) {
    val p = LocalBrainshelfPalette.current
    Prompt(current.index + 1, current.prompt)
    current.choices.forEachIndexed { i, choice ->
        val removed = i in current.removed
        val open = !removed && !state.busy && !state.timeUp
        Answer(i, choice, if (removed) Tone.DIM else Tone.PLAIN, if (open) ({ onAnswer(i) }) else null)
    }
    if (state.timeUp) {
        Text("Time's up", Modifier.politeLive(), color = p.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Button3D("Next", onNext, p.accent, p.onAccent, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
}

@Composable
private fun Result(last: QuizAnswered, number: Int, busy: Boolean, onNext: () -> Unit) {
    val p = LocalBrainshelfPalette.current
    Prompt(number, last.prompt)
    last.choices.forEachIndexed { i, choice ->
        val tone = when (i) {
            last.answer -> Tone.RIGHT
            last.choice -> Tone.WRONG
            else -> Tone.DIM
        }
        Answer(i, choice, tone, null)
    }
    val verdict = if (last.correct) "Right!" else if (last.timedOut) "Time's up" else "Not quite"
    Text(verdict, Modifier.politeLive(), color = p.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text(last.fact, color = p.inkSoft)
    Button3D("Next", onNext, p.accent, p.onAccent, Modifier.fillMaxWidth(), enabled = !busy)
}

/** The finish screen, then the solutions once revealed, else the player's own answers. */
@Composable
private fun Finished(view: PuzzleView.BooksQuiz, celebrate: Boolean, nav: ArcadeNav?) {
    val p = LocalBrainshelfPalette.current
    val attempt = view.attempt
    val day = nav?.day?.day?.collectAsStateWithLifecycle()?.value
    val label = if (attempt.practice) "Practice" else "Today"
    val info = (if (day != null) nav.day.finishInfo(attempt.practice) else null) ?: FinishInfo(attempt.score, 100, label, null)
    // Until the day has taken this game's result, it may still name this game as next.
    val next = info.next?.takeIf { it != Kind.BOOKS_QUIZ }
    FinishScreen(
        Kind.BOOKS_QUIZ, attempt.score, finishDetail(attempt), info.label, info.dayScore, info.dayMax, next,
        onNext = { next?.let { nav?.onNext?.invoke(it) } }, onBoard = { nav?.onBoard?.invoke() }, celebrate = celebrate,
    )
    val explanation = attempt.explanation
    val answered = attempt.quiz?.answered.orEmpty()
    if (explanation is Explanation.BooksQuiz) {
        Panel { ExplanationText(explanation) }
    } else if (answered.isNotEmpty()) {
        Text("Your answers", Modifier.semantics { heading() }, color = p.ink, style = MaterialTheme.typography.titleLarge)
        answered.forEach { a ->
            Panel {
                Row {
                    Text(if (a.correct) "✓ " else "✗ ", Modifier.clearAndSetSemantics {}, color = if (a.correct) RightColor else WrongColor)
                    Text(a.prompt, color = p.ink, fontWeight = FontWeight.Bold)
                }
                Text("Answer: ${a.choices[a.answer]}", color = p.ink)
                Text(a.fact, color = p.inkSoft)
            }
        }
    }
}
