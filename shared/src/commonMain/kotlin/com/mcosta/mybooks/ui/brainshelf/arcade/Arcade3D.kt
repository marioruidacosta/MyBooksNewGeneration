package com.mcosta.mybooks.ui.brainshelf.arcade

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

private const val SHADOW_DP = 5
private const val PRESS_DP = 3

/** A chunky button standing on a 5 dp shadow of its own colour; it sinks 3 dp while pressed. Marks are drawn only. */
@Composable
fun Button3D(
    text: String,
    onClick: () -> Unit,
    color: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: String? = null,
    trailing: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shadow = lerp(color, Color.Black, 0.35f)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(bottom = SHADOW_DP.dp)
            .drawBehind {
                drawRoundRect(shadow, topLeft = Offset(0f, SHADOW_DP.dp.toPx()), size = size, cornerRadius = CornerRadius(14.dp.toPx()))
            }
            .offset { IntOffset(0, if (pressed && enabled) PRESS_DP.dp.roundToPx() else 0) }
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(color)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) Text("$leading ", Modifier.clearAndSetSemantics {}, color = ink)
            Text(text, color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (trailing != null) Text(" $trailing", Modifier.clearAndSetSemantics {}, color = ink)
        }
    }
}

/** The gold power-up button (Hint, 50:50); [cost] shows beside the label, e.g. "−30%". */
@Composable
fun PowerUp(label: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier, cost: String? = null) {
    val p = LocalBrainshelfPalette.current
    Button3D(if (cost == null) label else "$label $cost", onClick, p.goldFill, p.onGold, modifier, enabled, leading = "💡")
}

/** A small rounded chip on the stronger surface (the points pot, the timer). */
@Composable
fun Pill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(LocalBrainshelfPalette.current.surfaceStrong)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A 2 dp dashed outline (open answer slots, the bridge gap); drawn only. */
fun Modifier.dashedBorder(color: Color, radius: Dp = 12.dp): Modifier = drawBehind {
    val w = 2.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
    )
}
