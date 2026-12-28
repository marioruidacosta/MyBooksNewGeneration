package com.mcosta.mybooks.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.mcosta.mybooks.data.Look

/** Whether [this] look is dark: some always are, some never; Libravio, Classic and the wallpaper's follow the phone. */
fun Look.isDark(systemDark: Boolean): Boolean = when (this) {
    Look.READING_ROOM, Look.CLASSIC_DARK -> true
    Look.AZULEJO, Look.CARD_CATALOGUE, Look.PAPERBACK, Look.INK, Look.CLASSIC_LIGHT -> false
    Look.LIBRAVIO, Look.CLASSIC, Look.WALLPAPER -> systemDark
}

/** A website look's colours, by the names web/src/looks.css and theme.css give them (its "teal" is each look's accent). */
private class Palette(
    val paper: Long, val paperLow: Long, val paperDeep: Long, val paperDeeper: Long, val field: Long,
    val ink: Long, val inkSoft: Long, val rule: Long, val ruleStrong: Long,
    val accent: Long, val onAccent: Long, val accentSoft: Long, val onAccentSoft: Long, val gold: Long, val error: Long,
    /** What Material's bars are drawn on: the paper, but Classic's warm grey. The other looks' own bars are in [LookStyle]. */
    val bar: Long = paper,
    /** A pop-up's action ("Undo"), on the look's ink. */
    val popUpAction: Long = accentSoft,
)

/** The six looks, colour for colour as on the website (LooksAsOnTheWebsiteTest compares them). */
private val LIBRAVIO_LIGHT_PALETTE = Palette(
    0xFFEEF4F2, 0xFFFFFFFF, 0xFFE4EDEA, 0xFFD3E0DD, 0xFFFFFFFF,
    0xFF17302F, 0xFF4B6362, 0xFFD3E0DD, 0xFF5F7F7D,
    0xFF1F5D5B, 0xFFFFFFFF, 0xFFF3DDD2, 0xFF6D2F1C, 0xFFF2B632, 0xFFB3102D,
)

private val LIBRAVIO_DARK_PALETTE = Palette(
    0xFF101A1C, 0xFF1A282A, 0xFF233436, 0xFF33403F, 0xFF142022,
    0xFFE9F1EE, 0xFFA9BCB9, 0xFF2F4244, 0xFF7D9896,
    0xFF8FD0C6, 0xFF0C2322, 0xFF4C2A1E, 0xFFFFD9C8, 0xFFF2B632, 0xFFFF9AA5,
)

private val READING_ROOM_PALETTE = Palette(
    0xFF14261D, 0xFF1B3126, 0xFF243D30, 0xFF0C1A13, 0xFF0F1F17,
    0xFFF1E7D0, 0xFFC4BCA3, 0xFF3A5143, 0xFF9A9365,
    0xFFD9AC5A, 0xFF1D1304, 0xFF46371A, 0xFFF6DFA8, 0xFFE6BB62, 0xFFFFA898,
)

private val AZULEJO_PALETTE = Palette(
    0xFFF5F8FC, 0xFFFFFFFF, 0xFFE8EFF9, 0xFFDBE5F5, 0xFFFFFFFF,
    0xFF10285C, 0xFF4A5D87, 0xFFC3D2EA, 0xFF2F5BB5,
    0xFF1B49A8, 0xFFFFFFFF, 0xFFFFE39A, 0xFF4A3300, 0xFFF0A91B, 0xFFB81F1F,
)

private val CARD_CATALOGUE_PALETTE = Palette(
    0xFFC9CFC3, 0xFFFDF5DE, 0xFFF0E6C9, 0xFFE3D8B6, 0xFFFFFCF0,
    0xFF24304A, 0xFF4B525C, 0xFFA9BFD2, 0xFF5C6575,
    0xFF24416B, 0xFFFFFFFF, 0xFFDFE6D2, 0xFF24416B, 0xFFC98A12, 0xFF9C1622,
)

private val PAPERBACK_PALETTE = Palette(
    0xFFFFFFFF, 0xFFFFFFFF, 0xFFEFEFF1, 0xFFE4E4E6, 0xFFFFFFFF,
    0xFF141418, 0xFF55555E, 0xFF141418, 0xFF141418,
    0xFF141418, 0xFFFFFFFF, 0xFF141418, 0xFFFFFFFF, 0xFFF3B400, 0xFFB8004A,
    popUpAction = 0xFFFFFFFF,
)

private val INK_PALETTE = Palette(
    0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF,
    0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000,
    0xFF000000, 0xFFFFFFFF, 0xFF000000, 0xFFFFFFFF, 0xFF000000, 0xFF000000,
    popUpAction = 0xFFFFFFFF,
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
    // Pop-ups (snackbars) are the look's ink with its paper as text, and usually its soft accent for the action.
    inverseSurface = Color(ink), inverseOnSurface = Color(paper), inversePrimary = Color(popUpAction), surfaceTint = Color(accent),
)

/** [look]'s colours. The wallpaper's look falls back to Libravio's here (its own come from the platform, in [MyBooksTheme]). */
fun lookColors(look: Look, systemDark: Boolean): ColorScheme {
    val dark = look.isDark(systemDark)
    return when (look) {
        Look.LIBRAVIO, Look.WALLPAPER -> if (dark) LIBRAVIO_DARK_PALETTE else LIBRAVIO_LIGHT_PALETTE
        Look.READING_ROOM -> READING_ROOM_PALETTE
        Look.AZULEJO -> AZULEJO_PALETTE
        Look.CARD_CATALOGUE -> CARD_CATALOGUE_PALETTE
        Look.PAPERBACK -> PAPERBACK_PALETTE
        Look.INK -> INK_PALETTE
        Look.CLASSIC, Look.CLASSIC_LIGHT, Look.CLASSIC_DARK -> if (dark) CLASSIC_DARK_PALETTE else CLASSIC_LIGHT_PALETTE
    }.toColorScheme(dark)
}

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

/** The look Settings shows as chosen: the wallpaper's, where it isn't offered, shows as Libravio (what the app shows). */
fun shownLook(look: Look, supportsWallpaper: Boolean): Look = if (look == Look.WALLPAPER && !supportsWallpaper) Look.LIBRAVIO else look
