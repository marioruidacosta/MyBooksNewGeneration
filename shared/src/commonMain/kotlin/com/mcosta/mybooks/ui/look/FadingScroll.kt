package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Scrolls up and down; a line that goes on beyond an edge fades out there instead of being cut. */
@Composable
internal fun Modifier.fadingScroll(scroll: ScrollState = rememberScrollState()): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = 20.dp.toPx()
            if (scroll.canScrollBackward) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, fade), size = Size(size.width, fade), blendMode = BlendMode.DstIn)
            if (scroll.canScrollForward) {
                val from = size.height - fade
                drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), from, size.height), Offset(0f, from), Size(size.width, fade), blendMode = BlendMode.DstIn)
            }
        }
        .verticalScroll(scroll)
