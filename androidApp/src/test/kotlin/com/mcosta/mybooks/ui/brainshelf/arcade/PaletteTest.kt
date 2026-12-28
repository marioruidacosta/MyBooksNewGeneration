package com.mcosta.mybooks.ui.brainshelf.arcade

import android.content.Context
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.data.BrainshelfLook
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.theme.isDark
import com.mcosta.mybooks.ui.theme.lookColors
import com.mcosta.mybooks.ui.theme.lookStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Brainshelf's two looks: every text pair passes WCAG AA, and switching the look keeps the screen's state. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaletteTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun failures(name: String, p: BrainshelfPalette): List<String> {
        val pairs = mutableListOf(
            "ink/page" to (p.ink to p.page),
            "ink/surface" to (p.ink to p.surface),
            "inkSoft/surface" to (p.inkSoft to p.surface),
            "ink/surfaceStrong" to (p.ink to p.surfaceStrong),
            "onAccent/accent" to (p.onAccent to p.accent),
            "onGold/goldFill" to (p.onGold to p.goldFill),
            "goldInk/page" to (p.goldInk to p.page),
            "goldInk/surface" to (p.goldInk to p.surface),
            "error/page" to (p.error to p.page),
            "onMine/mine" to (p.onMine to p.mine),
        )
        if (p.solidTiles) for (k in Kind.entries) {
            pairs += "tileInk/top $k" to (p.tileInk to p.tileTop(k))
            pairs += "tileInk/bottom $k" to (p.tileInk to p.tileBottom(k))
        }
        return pairs.mapNotNull { (pair, colors) ->
            val ratio = contrast(colors.first, colors.second)
            if (ratio < 4.5) "$name $pair ${"%.2f".format(ratio)}" else null
        }
    }

    @Test
    fun everyTextPairPassesAaInEveryLookAndBothModes() {
        val all = mutableListOf("arcade" to ArcadePalette)
        for (look in Look.entries - Look.WALLPAPER) for (systemDark in listOf(false, true)) {
            all += "$look/$systemDark" to themedPalette(lookColors(look, systemDark), look.isDark(systemDark), lookStyle(look, systemDark))
        }
        all += "wallpaper/light" to themedPalette(dynamicLightColorScheme(context), false)
        all += "wallpaper/dark" to themedPalette(dynamicDarkColorScheme(context), true)
        assertEquals(emptyList<String>(), all.flatMap { (name, p) -> failures(name, p) })
    }

    private fun follow(look: Look) = themedPalette(lookColors(look, false), look.isDark(false), lookStyle(look, false))

    @Test
    fun aLookOutlinesItsPanelsAndItsUnlitStars() {
        for (look in Look.entries.filter { lookStyle(it, false) != null }) {
            val p = follow(look)
            assertEquals("$look", lookColors(look, false).outlineVariant, p.panelLine)
            assertEquals("$look", true, p.outlineStars)
        }
        // Classic and the arcade stay as they were.
        for (p in listOf(ArcadePalette, follow(Look.CLASSIC_LIGHT), follow(Look.CLASSIC_DARK))) {
            assertEquals(Color.Unspecified, p.panelLine)
            assertEquals(false, p.outlineStars)
        }
    }

    @Test
    fun onlyInkDrawsALineRoundWhatIsAsWhiteAsItsPage() {
        assertEquals(Color.Black, follow(Look.INK).edge)
        assertEquals("no grey glow", follow(Look.INK).page, follow(Look.INK).glow)
        for (look in Look.entries - Look.INK - Look.WALLPAPER) assertEquals("$look", Color.Unspecified, follow(look).edge)
    }

    @Test
    fun readablePicksTheBetterInkWhenTheWishFails() {
        assertEquals(Color(0xFF1A1033), readable(Color.White, Color(0xFFFFD23F)))
        assertEquals(Color.White, readable(Color.White, Color(0xFF17123A)))
    }

    @Test
    fun plainTextTakesThePalettesInkInBothLooks() {
        val seen = mutableMapOf<BrainshelfLook, Pair<Color, Color>>()
        compose.setContent {
            MyBooksTheme(Look.LIBRAVIO) {
                BrainshelfLook.entries.forEach { look ->
                    BrainshelfTheme(look) { seen[look] = LocalContentColor.current to LocalBrainshelfPalette.current.ink }
                }
            }
        }
        compose.waitForIdle()
        BrainshelfLook.entries.forEach { look -> assertEquals(look.name, seen.getValue(look).second, seen.getValue(look).first) }
    }

    @Test
    fun changingTheLookKeepsTheScreensState() {
        var look by mutableStateOf(BrainshelfLook.ARCADE)
        var solid: Boolean? = null
        compose.setContent {
            MyBooksTheme(Look.CLASSIC_LIGHT) {
                BrainshelfTheme(look) {
                    var n by rememberSaveable { mutableIntStateOf(0) }
                    solid = LocalBrainshelfPalette.current.solidTiles
                    Button(onClick = { n++ }) { Text("Count $n") }
                }
            }
        }
        compose.onNodeWithText("Count 0").performClick()
        compose.onNodeWithText("Count 1").assertExists()
        compose.runOnIdle { assertEquals(false, solid) }

        look = BrainshelfLook.THEME
        compose.onNodeWithText("Count 1").assertExists()
        compose.runOnIdle { assertEquals(true, solid) }
    }
}
