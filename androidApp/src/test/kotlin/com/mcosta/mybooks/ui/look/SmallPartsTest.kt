package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.theme.lookRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The looks' small parts: what one of them does differently from the others. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SmallPartsTest {
    @get:Rule
    val compose = createComposeRule()

    /** Ink has one colour, so an error is underlined there; every other look prints it in its red. */
    @Test
    fun onlyInkUnderlinesAnError() {
        val seen = mutableMapOf<Look, TextDecoration?>()
        compose.setContent { Look.entries.forEach { look -> MyBooksTheme(look) { seen[look] = errorLine } } }
        compose.waitForIdle()
        assertEquals(mapOf(Look.INK to TextDecoration.Underline), seen.filterValues { it != null })
    }

    /** A quote's Share stands on its book's cloth, with light words: Card Catalogue's paper under them would hide them. */
    @Test
    fun aButtonWithItsOwnLineLetsWhatIsUnderItShow() {
        compose.setContent {
            MyBooksTheme(Look.CARD_CATALOGUE) {
                Box(Modifier.background(Color.Red)) {
                    OutlinedButton({}, Modifier.size(120.dp, 48.dp).testTag("own"), border = BorderStroke(1.dp, Color.White)) {}
                }
            }
        }
        val shown = compose.onNodeWithTag("own").captureToImage().toPixelMap()
        assertEquals(Color.Red, shown[shown.width / 2, shown.height / 2])
    }

    /** Settings shows each look as a dot: Paperback and Ink are both black on white, so Paperback's ring is its Home's red. */
    @Test
    fun paperbacksDotIsNotInks() {
        assertNotEquals(lookRing(Look.INK, false), lookRing(Look.PAPERBACK, false))
        assertEquals(Color(0xFFD33A1F), lookRing(Look.PAPERBACK, false))
        assertEquals(Color(0xFF000000), lookRing(Look.INK, false))
        assertEquals(Color(0xFF4A3A2C), lookRing(Look.CARD_CATALOGUE, false))
    }
}
