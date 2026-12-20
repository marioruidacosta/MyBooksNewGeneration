package com.mcosta.mybooks.ui.brainshelf.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.brainshelf.PuzzleView

val PuzzleView.kind: Kind
    get() = when (this) {
        is PuzzleView.SecretRule -> Kind.SECRET_RULE
        is PuzzleView.Glyph -> Kind.GLYPH
        is PuzzleView.Bridge -> Kind.BRIDGE
        is PuzzleView.FirstLine -> Kind.FIRST_LINE
        is PuzzleView.ShelfOrder -> Kind.SHELF_ORDER
    }

/** The value used for the kind in routes and on the wire. */
val Kind.wire: String
    get() = when (this) {
        Kind.SECRET_RULE -> "secret_rule"
        Kind.GLYPH -> "glyph"
        Kind.BRIDGE -> "bridge"
        Kind.FIRST_LINE -> "first_line"
        Kind.SHELF_ORDER -> "shelf_order"
    }

fun kindFromWire(value: String?): Kind? = Kind.entries.firstOrNull { it.wire == value }

val Kind.title: String
    get() = when (this) {
        Kind.SECRET_RULE -> "Secret Rule"
        Kind.GLYPH -> "Glyph"
        Kind.BRIDGE -> "Bridge"
        Kind.FIRST_LINE -> "First Line"
        Kind.SHELF_ORDER -> "Shelf Order"
    }

/** Two bold quote marks; material-icons-core has no quote icon and the extended set is not a dependency. */
private val QuoteIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Quote",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(fill = SolidColor(Color.Black)) {
        moveTo(6f, 17f)
        horizontalLineToRelative(3f)
        lineToRelative(2f, -4f)
        verticalLineTo(7f)
        horizontalLineTo(5f)
        verticalLineToRelative(6f)
        horizontalLineToRelative(3f)
        close()
        moveTo(14f, 17f)
        horizontalLineToRelative(3f)
        lineToRelative(2f, -4f)
        verticalLineTo(7f)
        horizontalLineToRelative(-6f)
        verticalLineToRelative(6f)
        horizontalLineToRelative(3f)
        close()
    }.build()
}

val Kind.icon: ImageVector
    get() = when (this) {
        Kind.SECRET_RULE -> Icons.Filled.Search
        Kind.GLYPH -> Icons.Filled.Create
        Kind.BRIDGE -> Icons.AutoMirrored.Filled.ArrowForward
        Kind.FIRST_LINE -> QuoteIcon
        Kind.SHELF_ORDER -> Icons.AutoMirrored.Filled.List
    }

/** The kind's fixed hue, as on the website. */
private val Kind.hue: Color
    get() = when (this) {
        Kind.SECRET_RULE -> Color(0xFF1F9A92)
        Kind.GLYPH -> Color(0xFF8E55A0)
        Kind.BRIDGE -> Color(0xFFC97A14)
        Kind.FIRST_LINE -> Color(0xFF4A6FC4)
        Kind.SHELF_ORDER -> Color(0xFF6A8F24)
    }

/** The kind's accent: its hue mixed 35% toward the look's text colour, readable in light and dark looks alike. */
@Composable
fun Kind.accent(): Color = lerp(hue, MaterialTheme.colorScheme.onSurface, 0.35f)

/** The kind's card tint: its hue at 16% over the look's surface. */
@Composable
fun Kind.container(): Color = lerp(hue, MaterialTheme.colorScheme.surface, 0.84f)

val Kind.hint: String
    get() = when (this) {
        Kind.SECRET_RULE -> "Find the hidden rule"
        Kind.GLYPH -> "Decode the alien writing"
        Kind.BRIDGE -> "Connect two words through related ones"
        Kind.FIRST_LINE -> "Name the book from its opening line"
        Kind.SHELF_ORDER -> "Put five books in the order they were first published"
    }
