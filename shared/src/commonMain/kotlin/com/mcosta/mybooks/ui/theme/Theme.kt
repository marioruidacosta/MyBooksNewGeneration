package com.mcosta.mybooks.ui.theme

import com.mcosta.mybooks.data.Look
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/** Headings and titles in the phone's serif typeface (no font to download); body text stays sans-serif. */
private val BookTypography = Typography().run {
    fun TextStyle.serif() = copy(fontFamily = FontFamily.Serif)
    copy(
        displayLarge = displayLarge.serif(), displayMedium = displayMedium.serif(), displaySmall = displaySmall.serif(),
        headlineLarge = headlineLarge.serif(), headlineMedium = headlineMedium.serif(), headlineSmall = headlineSmall.serif(),
        titleLarge = titleLarge.serif(), titleMedium = titleMedium.serif(),
    )
}

/** The platform's own colours (Android 12+ wallpaper colours), or null where there are none. */
@Composable
expect fun platformColorScheme(dark: Boolean): ColorScheme?

/** Whether this phone can take the app's colours from the wallpaper (Android 12 and later). */
expect val supportsWallpaperColors: Boolean

/** Sets the status and navigation bars' icons for a [dark] or light look (light icons on a dark look). */
@Composable
expect fun SystemBarIcons(dark: Boolean)

/**
 * Material 3 theme in [look]'s colours; the wallpaper's look takes the platform's colours, or Paper's where there are
 * none. The status bar's icons follow the look, not the phone's own mode.
 */
@Composable
fun MyBooksTheme(look: Look = Look.PAPER, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val colors = themeColors(look, systemDark, if (look == Look.WALLPAPER) platformColorScheme(systemDark) else null)
    val dark = look.isDark(systemDark)
    SystemBarIcons(dark)
    CompositionLocalProvider(LocalLook provides look, LocalLookIsDark provides dark) {
        MaterialTheme(colorScheme = colors, typography = BookTypography, content = content)
    }
}

/** The look on screen, and whether it is dark: for colours the colour scheme doesn't hold (data bars). */
val LocalLook = staticCompositionLocalOf { Look.PAPER }
val LocalLookIsDark = staticCompositionLocalOf { false }

/** [dataBarColor] for the look on screen. */
@Composable
fun dataBarColor(): Color = dataBarColor(LocalLook.current, LocalLookIsDark.current, MaterialTheme.colorScheme)
