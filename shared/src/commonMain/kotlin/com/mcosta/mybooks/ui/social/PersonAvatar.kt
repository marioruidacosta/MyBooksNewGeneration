package com.mcosta.mybooks.ui.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.mcosta.mybooks.ui.theme.headFamily
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.data.Look
import androidx.compose.ui.graphics.RectangleShape

/** A round profile photo, or [initials] (else a person icon) when there is none; [tint] is what the initials stand on, in [ink] (white) and in the titles' serif. */
@Composable
fun PersonAvatar(url: String?, modifier: Modifier = Modifier, size: Dp = 40.dp, initials: String? = null, tint: Color? = null, ink: Color? = null) {
    val look = LocalLookStyle.current?.look
    val inked = look == Look.INK
    val back = if (inked) Color.Black else tint ?: MaterialTheme.colorScheme.secondaryContainer
    val on = if (inked) Color.White else ink ?: if (tint == null) MaterialTheme.colorScheme.onSecondaryContainer else Color.White
    val placeholder = @Composable {
        Box(Modifier.fillMaxSize().background(back), contentAlignment = Alignment.Center) {
            if (initials != null) {
                // The circle doesn't grow with the text size, so its letters and their line don't either.
                val letter = with(LocalDensity.current) { (size * 0.4f).toSp() }
                Text(
                    initials, color = on,
                    fontFamily = headFamily.takeIf { tint != null }, fontWeight = FontWeight.SemiBold, fontSize = letter, lineHeight = letter * 1.2f,
                )
            } else {
                Icon(Icons.Filled.Person, contentDescription = null, tint = on)
            }
        }
    }
    Box(modifier.size(size).clip(if (look == Look.PAPERBACK) RectangleShape else CircleShape)) {
        if (url.isNullOrBlank()) {
            placeholder()
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = "Profile photo",
                contentScale = ContentScale.Crop,
                loading = { placeholder() },
                error = { placeholder() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
