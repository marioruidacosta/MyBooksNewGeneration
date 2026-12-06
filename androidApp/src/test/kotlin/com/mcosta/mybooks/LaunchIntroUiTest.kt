package com.mcosta.mybooks

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.quotes.QUOTES
import com.mcosta.mybooks.quotes.StartQuotes
import com.mcosta.mybooks.ui.components.LAUNCH_INTRO_TAG
import com.mcosta.mybooks.ui.components.LaunchIntro
import com.mcosta.mybooks.ui.components.Opening
import com.mcosta.mybooks.ui.components.START_QUOTE_PORTRAIT_TAG
import com.mcosta.mybooks.ui.components.START_QUOTE_TAG
import com.mcosta.mybooks.ui.components.StartQuote
import androidx.compose.ui.test.getBoundsInRoot
import org.junit.Assert.assertTrue
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LaunchIntroUiTest {
    @get:Rule
    val compose = createComposeRule()

    private var done = 0

    private fun show(reduceMotion: Boolean) {
        compose.mainClock.autoAdvance = false
        compose.setContent { MyBooksTheme { LaunchIntro(reduceMotion) { done++ } } }
    }

    /** Draws the first quote. */
    private val first = object : Random() {
        override fun nextBits(bitCount: Int) = 0
    }

    private fun open(show: Boolean) {
        compose.mainClock.autoAdvance = false
        val quotes = StartQuotes(null, portraits = null, random = first)
        compose.setContent {
            MyBooksTheme { Opening(show, quotes, reduceMotion = false, scope = CoroutineScope(Dispatchers.Unconfined)) { done++ } }
        }
    }

    @Test
    fun theWordmarkShowsThenFadesIntoTheApp() {
        show(reduceMotion = false)
        compose.onNodeWithTag(LAUNCH_INTRO_TAG).assertExists()
        compose.mainClock.advanceTimeBy(1_300)
        assertEquals(0, done)
        compose.mainClock.advanceTimeBy(700)
        assertEquals(1, done)
    }

    @Test
    fun aTapSkipsIt() {
        show(reduceMotion = false)
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag(LAUNCH_INTRO_TAG).performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, done)
    }

    @Test
    fun withAnimationsOffItIsBrief() {
        show(reduceMotion = true)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1, done)
    }

    @Test
    fun thePortraitIsAboveTheQuoteNotBehindIt() {
        // As the web (.start-quote__portrait): the faded portrait, then the quote under it; they never overlap.
        compose.setContent {
            MyBooksTheme { StartQuote(QUOTES[0], portraitUrl = "https://x.test/p.jpg", reduceMotion = true) {} }
        }
        val portrait = compose.onNodeWithTag(START_QUOTE_PORTRAIT_TAG).getBoundsInRoot()
        val quote = compose.onNodeWithText(QUOTES[0].text).getBoundsInRoot()
        assertTrue("portrait $portrait, quote $quote", portrait.bottom <= quote.top)
    }

    @Test
    fun theQuoteFollowsTheIntroAndStaysUntilTapped() {
        open(show = true)
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithTag(LAUNCH_INTRO_TAG).assertDoesNotExist()
        compose.onNodeWithText("— ${QUOTES[0].author}").assertExists()
        compose.onNodeWithText(QUOTES[0].work).assertExists()
        compose.onNodeWithText("Tap to continue").assertExists()
        compose.mainClock.advanceTimeBy(60_000)
        compose.onNodeWithTag(START_QUOTE_TAG).assertExists()
        assertEquals(0, done)
    }

    @Test
    fun aTapSkipsTheQuote() {
        open(show = true)
        compose.mainClock.advanceTimeBy(2_000)
        // TalkBack can skip it too.
        compose.onNodeWithTag(START_QUOTE_TAG).assertHasClickAction()
        compose.onNodeWithTag(START_QUOTE_TAG).performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag(START_QUOTE_TAG).assertDoesNotExist()
        assertEquals(1, done)
    }

    @Test
    fun noQuoteWithoutTheIntro() {
        open(show = false)
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithTag(LAUNCH_INTRO_TAG).assertDoesNotExist()
        compose.onNodeWithTag(START_QUOTE_TAG).assertDoesNotExist()
        assertEquals(0, done)
    }
}
