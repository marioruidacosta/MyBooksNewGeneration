package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.LookStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.graphics.isSpecified
import com.mcosta.mybooks.ui.theme.StatusBarOn

/** How far Libravio's bars are rounded. */
val BarRound = 22.dp

/** Azulejo's band of tiles under the top bar. */
private val TILE_BAND = 22.dp

/** Reading Room's walnut: darker towards the bottom, with a fine grain. */
internal fun DrawScope.walnut() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF4A2B1B), Color(0xFF331C11))))
    var x = 0f
    while (x < size.width) {
        drawRect(Color.Black.copy(alpha = 0.10f), Offset(x, 0f), Size(1.5.dp.toPx(), size.height))
        drawRect(Color(0x08FFDCAA), Offset(x + 7.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        x += 17.dp.toPx()
    }
}

/** One tile, 60 by 60, as on the website (looks.css --tile): four petals, a quarter of a flower at each corner. */
internal object Tile {
    const val SIZE = 60f
    val petals: Path by lazy {
        PathParser().parsePathString(
            "M30 30C20 22 20 10 30 3c10 7 10 19 0 27zM30 30c10 8 10 20 0 27-10-7-10-19 0-27zM30 30C22 40 10 40 3 30c7-10 19-10 27 0zM30 30c8-10 20-10 27 0-7 10-19 10-27 0z" +
                "M0 0h14A14 14 0 0 1 0 14zM60 0v14A14 14 0 0 1 46 0zM0 60V46a14 14 0 0 1 14 14zM60 60H46a14 14 0 0 1 14-14z",
        ).toPath()
    }
    val arcs: Path by lazy { PathParser().parsePathString("M19 0A19 19 0 0 1 0 19M41 0a19 19 0 0 0 19 19M0 41a19 19 0 0 1 19 19M60 41a19 19 0 0 0-19 19").toPath() }
}

/** Tiles of [side] over the whole area, [petals] painted on white. They start in the middle where [centred]. */
internal fun DrawScope.tiles(side: Float, petals: Color, dots: Color = Color(0xFFF0A91B), centred: Boolean = false) {
    drawRect(Color.White)
    val scale = side / Tile.SIZE
    var x = if (centred) ((size.width - side) / 2).mod(side) - side else 0f
    while (x < size.width) {
        var y = 0f
        while (y < size.height) {
            withTransform({ translate(x, y); scale(scale, scale, Offset.Zero) }) {
                drawPath(Tile.petals, petals)
                drawPath(Tile.arcs, petals, style = Stroke(1.6f))
                drawCircle(dots, 5f, Offset(30f, 30f))
                for (cx in listOf(0f, 60f)) for (cy in listOf(0f, 60f)) drawCircle(dots, 6f, Offset(cx, cy))
            }
            y += side
        }
        x += side
    }
}

@Composable
private fun TileBand(style: LookStyle) = Spacer(
    Modifier.fillMaxWidth().height(TILE_BAND).clip(RoundedCornerShape(0.dp)).drawBehind {
        tiles(TILE_BAND.toPx(), style.bar)
        val line = 2.dp.toPx()
        drawRect(style.bar, size = Size(size.width, line))
        drawRect(style.bar, Offset(0f, size.height - line), Size(size.width, line))
    },
)

/**
 * A screen's top bar in the look: its colour, its line, and in Azulejo the tiles under it. What stands in it takes the bar's
 * colours, whatever it is. [colors] are Classic's and the wallpaper's only.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopAppBar(
    title: @Composable () -> Unit, modifier: Modifier = Modifier, navigationIcon: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {},
    expandedHeight: Dp = TopAppBarDefaults.TopAppBarExpandedHeight, windowInsets: WindowInsets = TopAppBarDefaults.windowInsets, colors: TopAppBarColors? = null,
    /** Whether this bar is the page's top, which Paperback prints in the page's colour. Home's and a book's aren't: their block is under it. */
    block: Boolean = true,
    /** What shows behind Libravio's rounded corners, where it isn't the page's paper: a book's cloth. */
    behind: () -> Color = { Color.Unspecified },
) {
    val look = LocalLookStyle.current
        ?: return androidx.compose.material3.TopAppBar(title, modifier, navigationIcon, actions, expandedHeight, windowInsets, colors ?: TopAppBarDefaults.topAppBarColors())
    val printed = block && look.look == Look.PAPERBACK
    val style = if (printed) look.asBlock() else look
    if (printed) StatusBarOn(style.bar)
    InBar(style) {
        Column(modifier.drawBehind { behind().let { if (it.isSpecified) drawRect(it) } }.barBack(style)) {
            androidx.compose.material3.TopAppBar(
                if (printed) ({ ProvideTextStyle(MaterialTheme.typography.headlineMedium, title) }) else title, Modifier, navigationIcon, actions, expandedHeight, windowInsets,
                TopAppBarDefaults.topAppBarColors(Color.Transparent, Color.Transparent, style.onBar, style.word, style.onBar),
            )
            if (style.barLine > 0.dp) Spacer(Modifier.fillMaxWidth().height(style.barLine).background(style.barLineColour))
            if (style.look == Look.AZULEJO) TileBand(style)
        }
    }
}

private fun Modifier.barBack(style: LookStyle): Modifier = when (style.look) {
    Look.LIBRAVIO -> clip(RoundedCornerShape(bottomStart = BarRound, bottomEnd = BarRound)).background(style.bar)
    Look.READING_ROOM -> drawBehind { walnut() }
    else -> background(style.bar)
}

/** The bar of tabs at the bottom, in a look with a style of its own. */
@Composable
fun LookTabs(style: LookStyle, modifier: Modifier = Modifier, tabs: @Composable RowScope.() -> Unit) {
    val back = when (style.look) {
        Look.LIBRAVIO -> Modifier.background(style.tabs, RoundedCornerShape(topStart = BarRound, topEnd = BarRound))
        Look.READING_ROOM -> Modifier.drawBehind { walnut() }
        else -> Modifier.background(style.tabs)
    }
    Column(back) {
        // Paperback's black bar needs no line of its own.
        if (style.barLine > 0.dp && style.barLineColour != style.tabs) Spacer(Modifier.fillMaxWidth().height(style.barLine).background(style.barLineColour))
        Row(modifier.navigationBarsPadding().fillMaxWidth().height(56.dp), content = tabs)
    }
}

/** The rims of the owl's glasses. */
internal val GlassesRim = Color(0xFF15100E)

/** One tab. The open one is on its own colour, or in Libravio looks through the owl's glasses. */
@Composable
fun RowScope.LookTab(style: LookStyle, selected: Boolean, onClick: () -> Unit, label: String, icon: @Composable (Modifier) -> Unit) {
    val glasses = selected && style.look == Look.LIBRAVIO
    Column(
        Modifier.weight(1f).fillMaxHeight().background(if (selected) style.tabOnBack else Color.Transparent.copy(alpha = 0f))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        CompositionLocalProvider(LocalContentColor provides if (glasses) Color(0xFF17120F) else if (selected) style.tabOn else style.onTabs) {
            if (glasses) {
                Box(Modifier.height(24.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.offset(y = 1.dp).size(38.dp).background(GlassesRim, CircleShape).padding(3.5.dp).background(Color(0xFFFFFAF0), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { icon(Modifier.size(19.dp)) }
                }
            } else {
                icon(Modifier.size(24.dp))
            }
        }
        Text(
            label, color = if (selected) style.tabOn else style.onTabs, maxLines = 1, style = MaterialTheme.typography.labelSmall,
            fontSize = if (style.look == Look.READING_ROOM || style.look == Look.CARD_CATALOGUE) 12.sp else 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}
