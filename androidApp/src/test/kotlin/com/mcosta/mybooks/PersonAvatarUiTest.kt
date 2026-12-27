package com.mcosta.mybooks

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.ui.social.PersonAvatar
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PersonAvatarUiTest {
    @get:Rule
    val compose = createComposeRule()

    /** A line as tall as the large text around it would push the letter to the bottom of the circle, or out of it. */
    @Test
    fun theLetterStaysInTheMiddleOfASmallCircleWithLargeText() {
        compose.setContent {
            MyBooksTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    PersonAvatar(null, size = 20.dp, initials = "M", tint = Color.Black)
                }
            }
        }
        val letter = compose.onNodeWithText("M", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("$letter", letter.bottom - letter.top <= 14.dp)
        assertTrue("$letter", letter.top >= 2.dp && letter.bottom <= 18.dp)
    }
}
