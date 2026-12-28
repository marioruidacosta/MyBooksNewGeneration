package com.mcosta.mybooks.ui.theme

import com.mcosta.mybooks.data.Look
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** The platform's own colours (Android 12+ wallpaper colours), or null where there are none. */
@Composable
expect fun platformColorScheme(dark: Boolean): ColorScheme?

/** Whether this phone can take the app's colours from the wallpaper (Android 12 and later). */
expect val supportsWallpaperColors: Boolean

/** Sets the status bar's icons for a [status] that is dark or light behind them, and the navigation bar's for a [navigation] that is. */
@Composable
expect fun SystemBarIcons(status: Boolean, navigation: Boolean)

/** The look the app is shown in, for the few places that differ beyond Material's colour roles and [LocalLookStyle]. */
val LocalLook = staticCompositionLocalOf { Look.LIBRAVIO }

/** What the open screens have behind the status bar, where it isn't the look's top bar: the last one counts. */
private class ScreenTops {
    /** Screens without the app's bars ([WithoutBars]). */
    val bareless = mutableIntStateOf(0)
    val bars = mutableStateListOf<Color>()
}

private val LocalScreenTops = staticCompositionLocalOf<ScreenTops?> { null }

/**
 * Material 3 theme in [look]'s colours, typefaces and corners; the wallpaper's look takes the platform's colours, or is
 * Libravio where there are none. The status bar's icons follow the look's top bar, not the phone's own mode.
 */
@Composable
fun MyBooksTheme(look: Look = Look.LIBRAVIO, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val wallpaper = if (look == Look.WALLPAPER) platformColorScheme(systemDark) else null
    val shown = if (look == Look.WALLPAPER && wallpaper == null) Look.LIBRAVIO else look
    val style = lookStyle(shown, systemDark)
    val fonts = lookFonts(shown)
    val dark = shown.isDark(systemDark)
    val tops = remember { ScreenTops() }
    val bars = style.takeIf { tops.bareless.intValue == 0 }
    SystemBarIcons(status = bars?.let { tops.bars.lastOrNull() ?: it.bar }?.isDark() ?: dark, navigation = bars?.tabs?.isDark() ?: dark)
    CompositionLocalProvider(LocalLook provides shown, LocalLookStyle provides style, LocalLookFonts provides fonts, LocalScreenTops provides tops) {
        MaterialTheme(themeColors(shown, systemDark, wallpaper), lookShapes(style), lookTypography(fonts), content)
    }
}

private fun Color.isDark() = luminance() < 0.4f

/** Material's corners in the look: fields and menus, chips, cards, dialogs and sheets. */
@Composable
private fun lookShapes(style: LookStyle?): Shapes = if (style == null) MaterialTheme.shapes else remember(style) {
    val card = RoundedCornerShape(style.card)
    Shapes(extraSmall = RoundedCornerShape(style.corner), small = RoundedCornerShape(style.chip), medium = card, large = card, extraLarge = card)
}

/** A screen without the app's top bar (sign-in, the opening): the system's icons are drawn for its page instead. */
@Composable
fun WithoutBars(content: @Composable () -> Unit) {
    val bareless = LocalScreenTops.current?.bareless
    DisposableEffect(bareless) {
        bareless?.let { it.intValue++ }
        onDispose { bareless?.let { it.intValue-- } }
    }
    content()
}

/** This screen's top bar is [color], not the look's: the status bar's icons are drawn for it. */
@Composable
internal fun StatusBarOn(color: Color) {
    val tops = LocalScreenTops.current
    DisposableEffect(tops, color) {
        tops?.bars?.add(color)
        onDispose { tops?.bars?.remove(color) }
    }
}

/** The colour of bars that show data (the statistics chart, a book's score bars): the look's progress, or its accent. */
@Composable
fun dataBarColor(): Color = LocalLookStyle.current?.progress ?: MaterialTheme.colorScheme.primary
