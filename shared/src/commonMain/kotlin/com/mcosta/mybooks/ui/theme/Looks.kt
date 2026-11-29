package com.mcosta.mybooks.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.mcosta.mybooks.data.Look

/** Whether [this] look is dark: some always are, some never; Paper and the wallpaper's follow the phone. */
fun Look.isDark(systemDark: Boolean): Boolean = when (this) {
    Look.NIGHT, Look.MIDNIGHT, Look.BORDEAUX -> true
    Look.SEPIA, Look.SAGE, Look.POP_ART -> false
    Look.PAPER, Look.WALLPAPER -> systemDark
}

/** A website look's colours, by the names web/src/theme.css gives them (its "teal" is each look's accent). */
private class Palette(
    val paper: Long, val paperLow: Long, val paperDeep: Long, val paperDeeper: Long, val field: Long,
    val ink: Long, val inkSoft: Long, val rule: Long, val ruleStrong: Long,
    val accent: Long, val onAccent: Long, val accentSoft: Long, val onAccentSoft: Long, val gold: Long, val error: Long,
)

private val PALETTES = mapOf(
    Look.NIGHT to Palette(
        0xFF0F1C18, 0xFF13241F, 0xFF172B25, 0xFF1E362E, 0xFF0B1512,
        0xFFEFE6D2, 0xFFB9B09C, 0xFF263A33, 0xFF5B6E65,
        0xFFD9A54A, 0xFF1B1305, 0xFF3B2F15, 0xFFF3DCA6, 0xFFE8C06A, 0xFFF2A39B,
    ),
    Look.MIDNIGHT to Palette(
        0xFF0E1522, 0xFF121B2B, 0xFF172236, 0xFF1D2A42, 0xFF0A101B,
        0xFFE9ECF2, 0xFFA3AEC0, 0xFF24314A, 0xFF5A6782,
        0xFFD9A54A, 0xFF1B1305, 0xFF2B3448, 0xFFF0D9A0, 0xFFE8C06A, 0xFFF2A39B,
    ),
    Look.BORDEAUX to Palette(
        0xFF1C0F13, 0xFF22131A, 0xFF27151B, 0xFF321B23, 0xFF150A0E,
        0xFFF3E6E2, 0xFFBFA6A6, 0xFF3A222A, 0xFF7A5A63,
        0xFFD6A757, 0xFF1C0F05, 0xFF46291F, 0xFFEBC9A8, 0xFFE2B866, 0xFFF2A39B,
    ),
    Look.SEPIA to Palette(
        0xFFF3E9D2, 0xFFEDE1C6, 0xFFE8DABD, 0xFFDFCFAE, 0xFFFBF5E6,
        0xFF3A2A1C, 0xFF6B5843, 0xFFCDBB98, 0xFF8A7558,
        0xFF8B2E2A, 0xFFFFF7EC, 0xFFE9D3A6, 0xFF3A2612, 0xFFA07C1C, 0xFFA3241C,
    ),
    Look.SAGE to Palette(
        0xFFEEF1E6, 0xFFE8ECDF, 0xFFE4E9D9, 0xFFD9E0CB, 0xFFF8FAF3,
        0xFF22302A, 0xFF56645B, 0xFFC3CDB6, 0xFF77846F,
        0xFFA44A26, 0xFFFFF8F2, 0xFFD3E0C6, 0xFF1F3326, 0xFF8C7A2B, 0xFFA3241C,
    ),
    Look.POP_ART to Palette(
        0xFFFFF4D1, 0xFFFFF8E2, 0xFFFFEAA8, 0xFFFFD84A, 0xFFFFFFFF,
        0xFF111111, 0xFF3D3D3D, 0xFF111111, 0xFF111111,
        0xFFC8102E, 0xFFFFFFFF, 0xFFFFD400, 0xFF111111, 0xFFF2A900, 0xFFB00020,
    ),
)

/** Material's dark or light defaults with the website's colours in the roles they play. */
private fun Palette.toColorScheme(dark: Boolean): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = Color(accent), onPrimary = Color(onAccent), primaryContainer = Color(accentSoft), onPrimaryContainer = Color(onAccentSoft),
    secondary = Color(accent), onSecondary = Color(onAccent), secondaryContainer = Color(accentSoft), onSecondaryContainer = Color(onAccentSoft),
    // Gold reads on the dark looks; on the light ones it is too pale for text, so the accent takes its place.
    tertiary = Color(if (dark) gold else accent), onTertiary = Color(onAccent), tertiaryContainer = Color(accentSoft), onTertiaryContainer = Color(onAccentSoft), error = Color(error),
    background = Color(paper), onBackground = Color(ink), surface = Color(paper), onSurface = Color(ink),
    surfaceVariant = Color(paperDeep), onSurfaceVariant = Color(inkSoft), outline = Color(ruleStrong), outlineVariant = Color(rule),
    surfaceContainerLowest = Color(field), surfaceContainerLow = Color(paperLow), surfaceContainer = Color(paperDeep),
    surfaceContainerHigh = Color(paperDeeper), surfaceContainerHighest = Color(paperDeeper),
    // Pop-ups (snackbars) are the look's ink with its paper as text, and its soft accent for the action.
    inverseSurface = Color(ink), inverseOnSurface = Color(paper), inversePrimary = Color(accentSoft), surfaceTint = Color(accent),
)

/**
 * [look]'s colours. Paper is the book colours, light or dark as the phone is; the wallpaper's look falls back to them
 * here (its own colours come from the platform, in [MyBooksTheme]).
 */
fun lookColors(look: Look, systemDark: Boolean): ColorScheme =
    PALETTES[look]?.toColorScheme(look.isDark(systemDark)) ?: if (systemDark) BookDark else BookLight

/** The colours shown for [look]: the [platform]'s (the wallpaper's) for the wallpaper look when there are some, else [lookColors]. */
fun themeColors(look: Look, systemDark: Boolean, platform: ColorScheme?): ColorScheme =
    (if (look == Look.WALLPAPER) platform else null) ?: lookColors(look, systemDark)

/** The looks Settings offers: all of them, without the wallpaper's where the phone has no wallpaper colours. */
fun offeredLooks(supportsWallpaper: Boolean): List<Look> = if (supportsWallpaper) Look.entries.toList() else Look.entries - Look.WALLPAPER

/** The look Settings shows as chosen: the wallpaper's, where it isn't offered, shows as Paper (what the app shows). */
fun shownLook(look: Look, supportsWallpaper: Boolean): Look = if (look == Look.WALLPAPER && !supportsWallpaper) Look.PAPER else look

/**
 * The colour of bars that show data (the statistics chart, a book's score bars): on Paper the chart teal validated for
 * its light and [dark] surfaces; on any other look its accent.
 */
fun dataBarColor(look: Look, dark: Boolean, colors: ColorScheme): Color = when (look) {
    Look.PAPER -> if (dark) Color(0xFF2BA89C) else Color(0xFF0A8F84)
    else -> colors.primary
}
