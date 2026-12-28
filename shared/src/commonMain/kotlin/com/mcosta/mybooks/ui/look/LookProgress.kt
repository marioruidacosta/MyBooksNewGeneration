package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.LookStyle

/** How thick a progress bar is in the look (Material's is 4 dp). */
internal val LookStyle.progressHeight: Dp
    get() = when (look) {
        Look.READING_ROOM -> 9.dp
        Look.PAPERBACK -> 12.dp
        Look.INK -> 15.dp
        else -> 8.dp
    }

/** Ink's printed hatching, for what is left to read: fine black lines, never a grey. */
internal fun DrawScope.hatch(from: Offset = Offset.Zero, area: Size = size) {
    drawRect(Color.White, from, area)
    val step = 5.dp.toPx() * 1.4142f
    clipPath(Path().apply { addRect(androidx.compose.ui.geometry.Rect(from, area)) }) {
        var x = from.x - area.height
        while (x < from.x + area.width) {
            drawLine(Color.Black, Offset(x, from.y + area.height), Offset(x + area.height, from.y), 1.4.dp.toPx())
            x += step
        }
    }
}

/** What is read of what there is, from 0 to 1, in the look. */
internal fun DrawScope.drawProgress(style: LookStyle, progress: Float) {
    val done = size.width * progress.coerceIn(0f, 1f)
    if (style.look == Look.INK) {
        hatch()
        if (done > 0f) {
            drawRect(Color.Black, size = Size(done, size.height))
            if (progress < 1f) drawRect(Color.White, Offset(done, 0f), Size(3.dp.toPx(), size.height))
        }
        val line = 2.dp.toPx()
        drawRect(Color.Black, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), style = Stroke(line))
        return
    }
    val round = CornerRadius(
        when (style.look) {
            Look.LIBRAVIO -> size.height / 2
            Look.READING_ROOM, Look.CARD_CATALOGUE -> 1.dp.toPx()
            else -> 0f
        },
    )
    drawRoundRect(style.track, cornerRadius = round)
    if (done > 0f) drawRoundRect(style.progress, size = Size(done.coerceAtLeast(round.x * 2), size.height), cornerRadius = round)
    if (style.look == Look.READING_ROOM) {
        val line = 1.dp.toPx()
        drawRoundRect(style.cardLineColour, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, Stroke(line))
    }
}

@Composable
fun LinearProgressIndicator(progress: () -> Float, modifier: Modifier = Modifier) {
    val style = LocalLookStyle.current
    if (style == null) return androidx.compose.material3.LinearProgressIndicator(progress, modifier)
    Box(modifier.progressSemantics(progress().coerceIn(0f, 1f)).defaultMinSize(minWidth = 40.dp, minHeight = style.progressHeight).drawBehind { drawProgress(style, progress()) })
}

/** While something is being done, for how long isn't known. */
@Composable
fun LinearProgressIndicator(modifier: Modifier = Modifier) {
    val style = LocalLookStyle.current
    androidx.compose.material3.LinearProgressIndicator(
        modifier, color = style?.progress ?: ProgressIndicatorDefaults.linearColor, trackColor = style?.track ?: ProgressIndicatorDefaults.linearTrackColor,
    )
}

/** The height of a bar of data in the look, or [plain]. */
@Composable
fun progressHeight(plain: Dp): Dp = LocalLookStyle.current?.progressHeight ?: plain
