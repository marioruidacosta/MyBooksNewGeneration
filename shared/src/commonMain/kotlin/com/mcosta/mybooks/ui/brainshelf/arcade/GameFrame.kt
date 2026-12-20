package com.mcosta.mybooks.ui.brainshelf.arcade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.ui.brainshelf.common.icon
import com.mcosta.mybooks.ui.brainshelf.common.title

/** The life a game counts in, one per try. */
val Kind.life: String
    get() = when (this) {
        Kind.SECRET_RULE -> "🧪"
        Kind.GLYPH -> "❤️"
        Kind.BRIDGE -> "🔗"
        Kind.FIRST_LINE -> "📖"
        Kind.SHELF_ORDER -> "📚"
        Kind.BOOKS_QUIZ -> "❓"
    }

/** The page behind Brainshelf: a soft glow at the top fading into the page colour. */
fun Modifier.arcadePage(p: BrainshelfPalette): Modifier = drawBehind {
    drawRect(p.page)
    drawRect(Brush.radialGradient(listOf(p.glow, p.page), center = Offset(size.width / 2, 0f), radius = maxOf(size.width, 1f)))
}

/**
 * The frame every game shares: Back, lives and the points pot on top ([topRight] replaces lives and pot, for the
 * quiz timer), then the game's badge, then the game.
 */
@Composable
fun GameFrame(
    kind: Kind,
    lives: Lives?,
    pot: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    topRight: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalBrainshelfPalette.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("‹ ", Modifier.clearAndSetSemantics {}, color = p.ink)
                Text("Back", color = p.ink)
            }
            Spacer(Modifier.weight(1f))
            if (topRight != null) {
                topRight()
            } else {
                if (lives != null) {
                    Row(Modifier.clearAndSetSemantics { contentDescription = lives.label }) {
                        repeat(lives.total) { i -> Text(kind.life, Modifier.alpha(if (i < lives.left) 1f else 0.25f)) }
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Pill(Modifier.clearAndSetSemantics { contentDescription = "$pot points possible" }) {
                    Text("⭐ $pot", color = p.goldInk, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        val badge = if (p.solidTiles) {
            Modifier.background(kind.game.copy(alpha = 0.14f))
        } else {
            Modifier.background(Brush.radialGradient(listOf(kind.deep, Color.Transparent)))
        }
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).then(badge).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(kind.game), contentAlignment = Alignment.Center) {
                Icon(kind.icon, contentDescription = null, tint = DarkInk, modifier = Modifier.size(20.dp))
            }
            Text(
                kind.title,
                Modifier.padding(start = 12.dp).semantics { heading() },
                color = p.ink,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
