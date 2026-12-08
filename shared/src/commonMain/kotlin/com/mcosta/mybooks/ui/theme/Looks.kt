package com.mcosta.mybooks.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.mcosta.mybooks.data.Look

/** Whether [this] look is dark: some always are, some never; Classic, Paper and the wallpaper's follow the phone. */
fun Look.isDark(systemDark: Boolean): Boolean = when (this) {
    Look.NIGHT, Look.CLASSIC_DARK -> true
    Look.SEPIA, Look.INK, Look.OCEAN, Look.CLASSIC_LIGHT -> false
    Look.CLASSIC, Look.PAPER, Look.WALLPAPER -> systemDark
}

/** A website look's colours, by the names web/src/theme.css gives them (its "teal" is each look's accent). */
private class Palette(
    val paper: Long, val paperLow: Long, val paperDeep: Long, val paperDeeper: Long, val field: Long,
    val ink: Long, val inkSoft: Long, val rule: Long, val ruleStrong: Long,
    val accent: Long, val onAccent: Long, val accentSoft: Long, val onAccentSoft: Long, val gold: Long, val error: Long,
    /** The top and bottom bars: the paper, except where a look gives them their own (Classic's warm grey). */
    val bar: Long = paper,
)

private val PALETTES = mapOf(
    Look.NIGHT to Palette(
        0xFF0F1C18, 0xFF13241F, 0xFF172B25, 0xFF1E362E, 0xFF0B1512,
        0xFFEFE6D2, 0xFFB9B09C, 0xFF263A33, 0xFF5B6E65,
        0xFFD9A54A, 0xFF1B1305, 0xFF3B2F15, 0xFFF3DCA6, 0xFFE8C06A, 0xFFF2A39B,
    ),
    Look.SEPIA to Palette(
        0xFFF3E9D2, 0xFFEDE1C6, 0xFFE8DABD, 0xFFDFCFAE, 0xFFFBF5E6,
        0xFF3A2A1C, 0xFF6B5843, 0xFFCDBB98, 0xFF8A7558,
        0xFF8B2E2A, 0xFFFFF7EC, 0xFFE9D3A6, 0xFF3A2612, 0xFFA07C1C, 0xFFA3241C,
    ),
    Look.INK to Palette(
        0xFFFFFFFF, 0xFFF7F7F7, 0xFFF2F2F2, 0xFFE6E6E6, 0xFFFFFFFF,
        0xFF000000, 0xFF3D3D3D, 0xFFCCCCCC, 0xFF767676,
        0xFFC62828, 0xFFFFFFFF, 0xFFF6D4D4, 0xFF5C0E0E, 0xFF8C6D00, 0xFFB00020,
    ),
    Look.OCEAN to Palette(
        0xFFEEF6F8, 0xFFE6F1F4, 0xFFDCEBEF, 0xFFCFE2E8, 0xFFF8FCFD,
        0xFF0D2A3A, 0xFF3F5A68, 0xFFB9D0D8, 0xFF6A8794,
        0xFF00695C, 0xFFFFFFFF, 0xFFC3E5E0, 0xFF004D43, 0xFF8C6D00, 0xFFB3261E,
    ),
)

/** Classic: Goodreads' app in its light theme, colour for colour (its page, bars, text, lines and links). */
private val CLASSIC_LIGHT_PALETTE = Palette(
        0xFFFFFFFF, 0xFFF3F1EB, 0xFFEBEBEB, 0xFFD5D0C5, 0xFFFFFFFF,
        0xFF333333, 0xFF4F4F4D, 0xFFE9E9E9, 0xFF707070,
        0xFF29615D, 0xFFFFFFFF, 0xFFE3EDEC, 0xFF29615D, 0xFFEDAB41, 0xFFB3261E,
        bar = 0xFFF3F1EB,
    )
/** Classic in Goodreads' dark theme. */
private val CLASSIC_DARK_PALETTE = Palette(
        0xFF1D1915, 0xFF424242, 0xFF33362E, 0xFF4F4F4D, 0xFF33362E,
        0xFFF2F2F2, 0xFFC3C7CB, 0xFF4F4F4D, 0xFFCECCC9,
        0xFF8AB0AD, 0xFF1D1915, 0xFF2E4644, 0xFFD3E4E2, 0xFFEDAB41, 0xFFF2B8B5,
        bar = 0xFF33362E,
    )

/** Paper: warm ivory with charcoal ink and a terracotta accent, light or dark as the phone is. */
private val PAPER_LIGHT = Palette(
        0xFFFBF9F4, 0xFFF6F3EC, 0xFFF0ECE3, 0xFFE8E3D8, 0xFFFFFFFF,
        0xFF222222, 0xFF5A5652, 0xFFD8D2C6, 0xFF8A847B,
        0xFFB3462E, 0xFFFFFFFF, 0xFFF6DDD5, 0xFF7E2E1C, 0xFF9A7400, 0xFFB3261E,
    )
private val PAPER_DARK = Palette(
        0xFF1A1A1A, 0xFF202020, 0xFF262524, 0xFF302E2C, 0xFF141414,
        0xFFEEEAE4, 0xFFB0AAA2, 0xFF45423E, 0xFF8E8880,
        0xFFF08A6E, 0xFF2A0E06, 0xFF4A2A21, 0xFFFAD3C7, 0xFFD7C68C, 0xFFF2B8B5,
    )

/** Material's dark or light defaults with the website's colours in the roles they play. */
private fun Palette.toColorScheme(dark: Boolean): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = Color(accent), onPrimary = Color(onAccent), primaryContainer = Color(accentSoft), onPrimaryContainer = Color(onAccentSoft),
    secondary = Color(accent), onSecondary = Color(onAccent), secondaryContainer = Color(accentSoft), onSecondaryContainer = Color(onAccentSoft),
    // Gold reads on the dark looks; on the light ones it is too pale for text, so the accent takes its place.
    tertiary = Color(if (dark) gold else accent), onTertiary = Color(onAccent), tertiaryContainer = Color(accentSoft), onTertiaryContainer = Color(onAccentSoft), error = Color(error),
    background = Color(paper), onBackground = Color(ink), surface = Color(bar), onSurface = Color(ink),
    surfaceVariant = Color(paperDeep), onSurfaceVariant = Color(inkSoft), outline = Color(ruleStrong), outlineVariant = Color(rule),
    surfaceContainerLowest = Color(field), surfaceContainerLow = Color(paperLow), surfaceContainer = Color(paperDeep),
    surfaceContainerHigh = Color(paperDeeper), surfaceContainerHighest = Color(paperDeeper),
    // Pop-ups (snackbars) are the look's ink with its paper as text, and its soft accent for the action.
    inverseSurface = Color(ink), inverseOnSurface = Color(paper), inversePrimary = Color(accentSoft), surfaceTint = Color(accent),
)

/**
 * [look]'s colours. Paper is warm ivory, light or dark as the phone is; the wallpaper's look falls back to them
 * here (its own colours come from the platform, in [MyBooksTheme]).
 */
fun lookColors(look: Look, systemDark: Boolean): ColorScheme = when (look) {
    Look.CLASSIC, Look.CLASSIC_LIGHT, Look.CLASSIC_DARK -> if (look.isDark(systemDark)) CLASSIC_DARK_PALETTE else CLASSIC_LIGHT_PALETTE
    else -> PALETTES[look] ?: if (systemDark) PAPER_DARK else PAPER_LIGHT
}.toColorScheme(look.isDark(systemDark))

/** The colours shown for [look]: the [platform]'s (the wallpaper's) for the wallpaper look when there are some, else [lookColors]. */
fun themeColors(look: Look, systemDark: Boolean, platform: ColorScheme?): ColorScheme =
    (if (look == Look.WALLPAPER) platform else null) ?: lookColors(look, systemDark)

/** The looks Settings offers: all of them, without the wallpaper's where the phone has no wallpaper colours. */
fun offeredLooks(supportsWallpaper: Boolean): List<Look> =
    (Look.entries - Look.CLASSIC_LIGHT - Look.CLASSIC_DARK).let { if (supportsWallpaper) it else it - Look.WALLPAPER }

/** The look in Settings' list that [look] is: Classic, whichever of its modes. */
fun offeredLook(look: Look): Look = if (look == Look.CLASSIC_LIGHT || look == Look.CLASSIC_DARK) Look.CLASSIC else look

/** Classic's modes, as Goodreads offers them, in its order. */
val CLASSIC_MODES = listOf(Look.CLASSIC_LIGHT to "Light", Look.CLASSIC_DARK to "Dark", Look.CLASSIC to "Use system setting")

/** The look Settings shows as chosen: the wallpaper's, where it isn't offered, shows as Paper (what the app shows). */
fun shownLook(look: Look, supportsWallpaper: Boolean): Look = if (look == Look.WALLPAPER && !supportsWallpaper) Look.PAPER else look
