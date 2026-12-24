package com.mcosta.mybooks

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.ui.components.LAUNCH_INTRO_TAG
import com.mcosta.mybooks.ui.components.LaunchIntro
import com.mcosta.mybooks.ui.components.LocalOwlClips
import com.mcosta.mybooks.ui.components.MovingOwl
import com.mcosta.mybooks.ui.components.OwlMove
import com.mcosta.mybooks.ui.components.owlClipFile
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The owl's movements, with a clip that is all red: when the owl is red, a frame of the clip shows. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OwlMotionUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val red: ImageBitmap = Bitmap.createBitmap(40, 70, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.asImageBitmap()
    private val asked = mutableListOf<String>()

    private fun show(move: OwlMove, reduceMotion: Boolean = false, clip: suspend () -> ImageBitmap? = { red }) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalOwlClips provides { asked += it; clip() }) {
                MovingOwl(move, Modifier.size(96.dp).testTag("owl"), Occasion.WINTER.takeIf { move != OwlMove.HOP }, reduceMotion)
            }
        }
    }

    private fun pixels(): IntArray {
        val b = compose.onNodeWithTag("owl").captureToImage().asAndroidBitmap()
        return IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    }

    private fun isRed() = pixels().let { it[it.size / 2 + 48] == Color.RED }

    @Test
    fun theOwlMovesThenRests() {
        show(OwlMove.PAGE)
        compose.mainClock.advanceTimeBy(100)
        assertEquals(true, isRed())
        assertEquals(listOf("files/owl/page-winter.webp"), asked)
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals("between two plays", false, isRed())
        compose.mainClock.advanceTimeBy(5_800)
        assertEquals("the second play", true, isRed())
        compose.mainClock.advanceTimeBy(8_600)
        assertEquals("after the third", false, isRed())
    }

    @Test
    fun withAnimationsOffTheOwlIsStillAndNoClipIsLoaded() {
        show(OwlMove.PAGE, reduceMotion = true)
        repeat(8) {
            compose.mainClock.advanceTimeBy(100)
            assertEquals(false, isRed())
        }
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun aClipThatFailsLeavesTheStillOwl() {
        show(OwlMove.PAGE, clip = { null })
        val still = pixels()
        compose.mainClock.advanceTimeBy(300)
        assertEquals(1, asked.size)
        assertArrayEquals(still, pixels())
    }

    @Test
    fun aClipThatComesTooLateDoesNotStartTheTurn() {
        show(OwlMove.TURN, clip = { delay(1_300); red })
        repeat(30) {
            compose.mainClock.advanceTimeBy(100)
            assertEquals(false, isRed())
        }
    }

    @Test
    fun aClipThatComesInTimeStillStartsTheTurn() {
        show(OwlMove.TURN, clip = { delay(1_000); red })
        compose.mainClock.advanceTimeBy(900)
        assertEquals(false, isRed())
        compose.mainClock.advanceTimeBy(250)
        assertEquals(true, isRed())
    }

    @Test
    fun everyClipIsInTheApp() {
        lateinit var load: suspend (String) -> ImageBitmap?
        compose.setContent { load = LocalOwlClips.current }
        compose.waitForIdle()
        val clips = Occasion.entries.flatMap { listOf(OwlMove.TURN to it, OwlMove.PAGE to it) } + listOf(OwlMove.PAGE to null, OwlMove.HOP to null)
        runBlocking {
            for ((move, occasion) in clips) {
                val file = owlClipFile(move, occasion)
                val clip = load(file)
                assertNotNull("$file is missing", clip)
                assertEquals("$file: its frames are square", clip!!.width / 4, clip.height / move.rows)
            }
            assertNull("a clip that isn't there", load("files/owl/nothing.webp"))
        }
    }

    @Test
    fun skippingTheOpeningWhileTheOwlMovesIsClean() {
        var done = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalOwlClips provides { asked += it; red }) {
                MyBooksTheme { LaunchIntro(reduceMotion = false, occasion = Occasion.WINTER) { done++ } }
            }
        }
        compose.mainClock.advanceTimeBy(900)
        assertEquals(listOf("files/owl/turn-winter.webp"), asked)
        compose.onNodeWithTag(LAUNCH_INTRO_TAG).performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, done)
        compose.mainClock.advanceTimeBy(3_000)
        assertEquals(1, done)
    }
}
