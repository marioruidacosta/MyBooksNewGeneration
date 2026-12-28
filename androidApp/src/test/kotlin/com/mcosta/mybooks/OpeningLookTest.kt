package com.mcosta.mybooks

import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.quotes.QUOTES
import com.mcosta.mybooks.ui.components.LaunchIntro
import com.mcosta.mybooks.ui.components.StartQuote
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.theme.lookColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The opening screens take the look's colours, as on the web; the launch screen before them does too (Android 13+). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OpeningLookTest {
    @get:Rule
    val compose = createComposeRule()

    private fun corner() = compose.onRoot().captureToImage().asAndroidBitmap().getPixel(2, 2)

    @Test
    fun theIntroIsOnTheLooksPaper() {
        compose.setContent { MyBooksTheme(Look.AZULEJO) { LaunchIntro(reduceMotion = true) {} } }
        assertEquals(0xFFF5F8FC.toInt(), corner())
    }

    @Test
    fun theQuoteIsOnTheLooksPaper() {
        compose.setContent { MyBooksTheme(Look.READING_ROOM) { StartQuote(QUOTES[0], portraitUrl = null, reduceMotion = true) {} } }
        assertEquals(0xFF14261D.toInt(), corner())
    }

    @Test
    fun eachLooksLaunchScreenIsItsPaper() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        for (look in Look.entries) {
            val theme = context.resources.newTheme().apply { applyStyle(splashTheme(look), true) }
            val value = TypedValue()
            theme.resolveAttribute(android.R.attr.windowBackground, value, true)
            val colour = (context.resources.getDrawable(value.resourceId, theme) as ColorDrawable).color
            // My wallpaper's colours are only known once the app runs: its launch screen is Libravio's.
            val paper = if (look == Look.WALLPAPER) Look.LIBRAVIO else look
            assertEquals(look.name, lookColors(paper, systemDark = false).background.toArgb(), colour)
        }
    }

    @Test
    fun theLaunchScreenShowsNoIcon() {
        // Android 12+ always shows a launch screen; without an icon it is the look's plain paper, into the opening.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        for (look in Look.entries) {
            val theme = context.resources.newTheme().apply { applyStyle(splashTheme(look), true) }
            val value = TypedValue()
            theme.resolveAttribute(android.R.attr.windowSplashScreenAnimatedIcon, value, true)
            assertEquals(look.name, 0, (context.resources.getDrawable(value.resourceId, theme) as ColorDrawable).alpha)
        }
    }
}
