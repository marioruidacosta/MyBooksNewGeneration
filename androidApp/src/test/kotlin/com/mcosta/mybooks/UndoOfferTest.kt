package com.mcosta.mybooks

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.ui.components.rememberUndoOffer
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Undo of a status change waits for "Finished!", which opens over it, and then stays ten seconds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UndoOfferTest {
    @get:Rule
    val compose = createComposeRule()

    /** False while a dialog lies over the screen. */
    private var uncovered by mutableStateOf(true)
    private var undone: Boolean? = null
    private lateinit var scope: CoroutineScope
    private lateinit var offer: suspend (String) -> Boolean

    private fun show() {
        val window = object : WindowInfo {
            override val isWindowFocused get() = uncovered
        }
        compose.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                MyBooksTheme {
                    val snackbar = remember { SnackbarHostState() }
                    scope = rememberCoroutineScope()
                    offer = rememberUndoOffer(snackbar)
                    SnackbarHost(snackbar)
                }
            }
        }
        compose.runOnIdle { scope.launch { undone = offer("Status changed to Read.") } }
        compose.mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun itsTimeStartsWhenNothingLiesOverIt() {
        uncovered = false
        show()
        compose.mainClock.advanceTimeBy(60_000)
        compose.onNodeWithText("Status changed to Read.").assertExists()
        compose.runOnIdle { uncovered = true }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(9_000)
        compose.onNodeWithText("Status changed to Read.").assertExists()
        compose.mainClock.advanceTimeBy(3_000)
        compose.onNodeWithText("Status changed to Read.").assertDoesNotExist()
        assertEquals(false, undone)
    }

    @Test
    fun aTapOnUndoIsTold() {
        show()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(true, undone)
    }
}
