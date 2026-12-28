package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLookStyle

/** A card's corners in the look, or [plain] in Classic and the wallpaper's colours. */
@Composable
fun cardShape(plain: Dp): Shape = RoundedCornerShape(LocalLookStyle.current?.card ?: plain)

/** The corners of a field or a small box in the look, or [plain]. */
@Composable
fun fieldShape(plain: Dp): Shape = RoundedCornerShape(LocalLookStyle.current?.corner ?: plain)

/** A button's corners in the look, or [plain]. */
@Composable
fun buttonShape(plain: Dp): Shape = RoundedCornerShape(LocalLookStyle.current?.buttonCorner ?: plain)

/** A book cover's corners in the look, or [plain]: Libravio's are softer at the open side, some looks' are square. */
@Composable
fun coverShape(plain: Dp = 4.dp): Shape = when (LocalLookStyle.current?.look) {
    null -> RoundedCornerShape(plain)
    Look.LIBRAVIO -> RoundedCornerShape(topStartPercent = 4, topEndPercent = 8, bottomEndPercent = 8, bottomStartPercent = 4)
    Look.AZULEJO, Look.PAPERBACK, Look.INK -> RoundedCornerShape(0.dp)
    else -> RoundedCornerShape(topStart = 1.dp, topEnd = 3.dp, bottomEnd = 3.dp, bottomStart = 1.dp)
}

/** How far a cover stands off the page: not at all in the looks that are printed flat. */
@Composable
fun coverLift(plain: Dp): Dp = if (LocalLookStyle.current?.look.let { it == Look.PAPERBACK || it == Look.INK }) 0.dp else plain

/** The round button that adds a book, in the look's main button's colour. */
@Composable
fun FloatingActionButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) androidx.compose.material3.FloatingActionButton(onClick, modifier, content = content)
    else androidx.compose.material3.FloatingActionButton(onClick, modifier, buttonShape(0.dp), style.button, style.onButton, FloatingActionButtonDefaults.elevation(), content = content)
}

/** What casts a cover's shadow: even corners, as [coverShape]'s uneven ones are drawn without blur, as a grey box behind the book. */
@Composable
fun castShape(corner: Dp = 4.dp): Shape = when (LocalLookStyle.current?.look) {
    null -> RoundedCornerShape(corner)
    Look.LIBRAVIO -> RoundedCornerShape(6)
    Look.AZULEJO, Look.PAPERBACK, Look.INK -> RoundedCornerShape(0.dp)
    else -> RoundedCornerShape(2.dp)
}

/** A cover's shadow. */
@Composable
fun Modifier.coverShadow(lift: Dp, corner: Dp = 4.dp): Modifier = shadow(coverLift(lift), castShape(corner), clip = false)
