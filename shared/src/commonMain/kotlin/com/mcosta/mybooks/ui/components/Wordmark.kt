package com.mcosta.mybooks.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.data.Look

/** The app's name in the top bar, as the webapp's wordmark (theme.css .wordmark). */
internal val Wordmark = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight(650), fontSize = 22.sp, letterSpacing = (-0.02).em)

/** The wordmark's colour in [look], as on the web: gold at night, the dark red on sepia, else the ink. */
internal fun wordmarkColor(look: Look, c: ColorScheme): Color = when (look) {
    Look.NIGHT -> Color(0xFFF3DCA6)
    Look.MIDNIGHT -> Color(0xFFF0D9A0)
    Look.SEPIA -> Color(0xFF6E2420)
    else -> c.onBackground
}

/** The line under the top bar: the web's faint gold on the night looks, else the look's rule. */
internal fun headerRuleColor(look: Look, c: ColorScheme): Color =
    if (look == Look.NIGHT || look == Look.MIDNIGHT) Color(217, 165, 74, alpha = (0.18f * 255).toInt()) else c.outlineVariant
