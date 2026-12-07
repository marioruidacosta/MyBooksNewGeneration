package com.mcosta.mybooks.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.mcosta.mybooks.data.Look

/** Whether [this] look is dark: some always are, some never; Paper and the wallpaper's follow the phone. */
fun Look.isDark(systemDark: Boolean): Boolean = when (this) {
    Look.NIGHT, Look.MIDNIGHT, Look.GRAPHITE -> true
    Look.SEPIA, Look.INK, Look.OCEAN, Look.DUSK -> false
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
    Look.GRAPHITE to Palette(
        0xFF000000, 0xFF0B0B0B, 0xFF161616, 0xFF222222, 0xFF0A0A0A,
        0xFFFFFFFF, 0xFFB5B5B5, 0xFF333333, 0xFF8A8A8A,
        0xFF4DD0E1, 0xFF00262B, 0xFF0E3A40, 0xFFC8F4FA, 0xFFE8C06A, 0xFFF2A39B,
    ),
    Look.OCEAN to Palette(
        0xFFEEF6F8, 0xFFE6F1F4, 0xFFDCEBEF, 0xFFCFE2E8, 0xFFF8FCFD,
        0xFF0D2A3A, 0xFF3F5A68, 0xFFB9D0D8, 0xFF6A8794,
        0xFF00695C, 0xFFFFFFFF, 0xFFC3E5E0, 0xFF004D43, 0xFF8C6D00, 0xFFB3261E,
    ),
    Look.DUSK to Palette(
        0xFFF6F2FA, 0xFFF0EAF6, 0xFFEAE2F3, 0xFFDED3EC, 0xFFFCFAFE,
        0xFF2A1B3D, 0xFF5D4E70, 0xFFD3C6E3, 0xFF857899,
        0xFF6A3FB5, 0xFFFFFFFF, 0xFFE0D2F5, 0xFF45207F, 0xFF8C6D00, 0xFFB3261E,
    ),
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
    background = Color(paper), onBackground = Color(ink), surface = Color(paper), onSurface = Color(ink),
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
fun lookColors(look: Look, systemDark: Boolean): ColorScheme =
    (PALETTES[look] ?: if (systemDark) PAPER_DARK else PAPER_LIGHT).toColorScheme(look.isDark(systemDark))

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
