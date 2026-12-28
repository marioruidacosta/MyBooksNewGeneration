package com.mcosta.mybooks.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LookFonts
import com.mcosta.mybooks.ui.theme.LookStyle

/** The app's name in the top bar, as the webapp's wordmark (theme.css .wordmark). */
internal val Wordmark = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight(650), fontSize = 22.sp, letterSpacing = (-0.02).em)

internal fun Look.isClassic() = this == Look.CLASSIC || this == Look.CLASSIC_LIGHT || this == Look.CLASSIC_DARK

/** Goodreads' strongest text (bold titles, the open tab): near-black on its light theme, near-white on its dark. */
internal fun classicStrongInk(c: ColorScheme): Color = if (c.background.luminance() < 0.5f) Color(0xFFF2F2F2) else Color(0xFF1D1915)

/** [Wordmark] in the look's own typeface, as on the web; Classic's and the wallpaper's ([fonts] null) is the phone's serif. */
internal fun wordmark(look: Look, fonts: LookFonts?): TextStyle = when {
    fonts == null -> Wordmark
    look == Look.READING_ROOM -> Wordmark.copy(fontFamily = fonts.poster, fontSize = 26.sp, letterSpacing = 0.em)
    look == Look.PAPERBACK -> Wordmark.copy(fontFamily = fonts.poster, fontSize = 26.sp, letterSpacing = (-0.045).em)
    else -> Wordmark.copy(fontFamily = fonts.poster)
}

/** The app's name on the page: Classic's strongest ink, else the look's ink. In a top bar it is [LookStyle.word]. */
internal fun wordmarkColor(look: Look, c: ColorScheme): Color = if (look.isClassic()) classicStrongInk(c) else c.onBackground
