package com.mcosta.mybooks.ui.brainshelf.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import com.mcosta.mybooks.brainshelf.game.GlyphGeometry

/** A glyph on its 3x3 dot grid: faint dots, drawn edges as round-capped strokes. */
@Composable
fun GlyphView(glyph: Int, size: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val pad = this.size.minDimension * 0.15f
        val step = (this.size.minDimension - 2 * pad) / 2f
        fun at(i: Int): Offset {
            val (col, row) = GlyphGeometry.dot(i)
            return Offset(pad + col * step, pad + row * step)
        }
        val stroke = this.size.minDimension * 0.09f
        for (i in 0 until 9) drawCircle(color.copy(alpha = 0.25f), radius = stroke * 0.6f, center = at(i))
        for ((a, b) in GlyphGeometry.segments(glyph)) {
            drawLine(color, at(a), at(b), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}
