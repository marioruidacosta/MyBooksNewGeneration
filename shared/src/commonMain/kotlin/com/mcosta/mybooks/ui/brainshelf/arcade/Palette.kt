package com.mcosta.mybooks.ui.brainshelf.arcade

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.data.BrainshelfLook

/** Every colour a Brainshelf screen uses; the two looks fill it in, so they cannot drift apart. */
@Immutable
data class BrainshelfPalette(
    val page: Color,
    /** The top of the page's radial. */
    val glow: Color,
    val surface: Color,
    val surfaceStrong: Color,
    val line: Color,
    val lineStrong: Color,
    val ink: Color,
    val inkSoft: Color,
    val accent: Color,
    val onAccent: Color,
    val goldInk: Color,
    val goldFill: Color,
    val onGold: Color,
    val goldDeep: Color,
    val error: Color,
    /** Follow look: tiles are solid game colours with dark ink; arcade tiles are deep gradients with white ink. */
    val solidTiles: Boolean,
    val tileInk: Color,
    val dark: Boolean,
)

/** Dark ink on game colours. */
val DarkInk = Color(0xFF1A1033)

/** A right answer (and the right step); wrong is red. Both carry dark ink. */
val RightColor = Color(0xFF1FB59A)
val WrongColor = Color(0xFFE5484D)

private val ArcadePage = Color(0xFF17123A)
private val ArcadeGold = Color(0xFFFFD23F)

private fun white(alpha: Float) = Color.White.copy(alpha = alpha).compositeOver(ArcadePage)

val ArcadePalette = BrainshelfPalette(
    page = ArcadePage,
    glow = Color(0xFF3B2A8F),
    surface = white(0.08f),
    surfaceStrong = white(0.12f),
    line = white(0.14f),
    lineStrong = white(0.25f),
    ink = Color.White,
    inkSoft = Color.White.copy(alpha = 0.74f),
    accent = ArcadeGold,
    onAccent = DarkInk,
    goldInk = ArcadeGold,
    goldFill = ArcadeGold,
    onGold = DarkInk,
    goldDeep = Color(0xFFB8890B),
    error = Color(0xFFFF8A8F),
    solidTiles = false,
    tileInk = Color.White,
    dark = true,
)

/** Material roles for fields and dialogs inside the arcade, so they are dark too. */
private val ArcadeScheme = darkColorScheme(
    primary = ArcadeGold, onPrimary = DarkInk, secondary = ArcadeGold, onSecondary = DarkInk,
    tertiary = ArcadeGold, onTertiary = DarkInk,
    background = ArcadePage, onBackground = Color.White, surface = ArcadePage, onSurface = Color.White,
    surfaceVariant = ArcadePalette.surfaceStrong, onSurfaceVariant = Color.White.copy(alpha = 0.74f).compositeOver(ArcadePage),
    surfaceContainerLowest = ArcadePage, surfaceContainerLow = ArcadePalette.surface, surfaceContainer = ArcadePalette.surface,
    surfaceContainerHigh = ArcadePalette.surfaceStrong, surfaceContainerHighest = ArcadePalette.line,
    outline = ArcadePalette.lineStrong, outlineVariant = ArcadePalette.line,
    error = ArcadePalette.error, onError = DarkInk,
)

/** WCAG contrast ratio; a see-through [a] is first laid over [b]. */
fun contrast(a: Color, b: Color): Double {
    val fg = if (a.alpha < 1f) a.compositeOver(b) else a
    val l1 = fg.luminance() + 0.05
    val l2 = b.luminance() + 0.05
    return if (l1 > l2) l1 / l2 else l2 / l1
}

/** [fg] when it reads on [bg]; otherwise whichever of dark ink and white reads better. */
fun readable(fg: Color, bg: Color, min: Double = 4.5): Color = readableOn(fg, listOf(bg), min)

private fun readableOn(fg: Color, bgs: List<Color>, min: Double = 4.5): Color {
    if (bgs.all { contrast(fg, it) >= min }) return fg
    return listOf(DarkInk, Color.White).maxBy { ink -> bgs.minOf { contrast(ink, it) } }
}

/** The Follow look: the app theme's [scheme] in Brainshelf's roles, each text colour checked against its background. */
fun themedPalette(scheme: ColorScheme, dark: Boolean): BrainshelfPalette {
    val page = scheme.background
    val surface = scheme.surfaceContainer
    val surfaceStrong = scheme.surfaceContainerHigh
    return BrainshelfPalette(
        page = page,
        glow = scheme.primary.copy(alpha = 0.12f).compositeOver(page),
        surface = surface,
        surfaceStrong = surfaceStrong,
        line = scheme.outlineVariant,
        lineStrong = scheme.outline,
        ink = readableOn(scheme.onSurface, listOf(page, surface, surfaceStrong)),
        inkSoft = readableOn(scheme.onSurfaceVariant, listOf(page, surface)),
        accent = scheme.primary,
        onAccent = readable(scheme.onPrimary, scheme.primary),
        goldInk = readableOn(scheme.tertiary, listOf(page, surface)),
        goldFill = scheme.tertiaryContainer,
        onGold = readable(scheme.onTertiaryContainer, scheme.tertiaryContainer),
        goldDeep = lerp(scheme.tertiary, Color.Black, 0.4f),
        error = readable(scheme.error, page),
        solidTiles = true,
        tileInk = DarkInk,
        dark = dark,
    )
}

/** Each game's own colour. */
val Kind.game: Color
    get() = when (this) {
        Kind.SECRET_RULE -> Color(0xFF1FB59A)
        Kind.GLYPH -> Color(0xFF9B5DE5)
        Kind.BRIDGE -> Color(0xFFFF9F1C)
        Kind.FIRST_LINE -> Color(0xFF4F8CFF)
        Kind.SHELF_ORDER -> Color(0xFF43AA8B)
        Kind.BOOKS_QUIZ -> Color(0xFFF15BB5)
    }

/** The deep shade of [game], for arcade tiles and 3D shadows. */
val Kind.deep: Color
    get() = when (this) {
        Kind.SECRET_RULE -> Color(0xFF0F5E52)
        Kind.GLYPH -> Color(0xFF4B2580)
        Kind.BRIDGE -> Color(0xFF7A3410)
        Kind.FIRST_LINE -> Color(0xFF1B3A8A)
        Kind.SHELF_ORDER -> Color(0xFF12553F)
        Kind.BOOKS_QUIZ -> Color(0xFF7A1650)
    }

fun BrainshelfPalette.tileTop(kind: Kind): Color =
    if (solidTiles) lerp(kind.game, Color.White, 0.28f) else lerp(kind.deep, kind.game, 0.35f)

fun BrainshelfPalette.tileBottom(kind: Kind): Color =
    if (solidTiles) lerp(kind.game, Color.White, 0.12f) else kind.deep

val LocalBrainshelfPalette = staticCompositionLocalOf { ArcadePalette }

/**
 * Brainshelf's colours for [look]. The arcade also darkens Material's roles (fields, dialogs); the Follow look keeps the
 * app's theme. Both looks take the same call path, so switching keeps the screen's state.
 */
@Composable
fun BrainshelfTheme(look: BrainshelfLook, content: @Composable () -> Unit) {
    val outer = MaterialTheme.colorScheme
    val arcade = look == BrainshelfLook.ARCADE
    val palette = if (arcade) ArcadePalette else themedPalette(outer, outer.background.luminance() < 0.5f)
    MaterialTheme(colorScheme = if (arcade) ArcadeScheme else outer) {
        // Plain text follows the palette, not the app theme's content colour (dark ink on the arcade page otherwise).
        CompositionLocalProvider(LocalBrainshelfPalette provides palette, LocalContentColor provides palette.ink, content = content)
    }
}
