package com.mcosta.mybooks.ui.brainshelf.arcade

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.Composable
import com.mcosta.mybooks.brainshelf.Kind
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FinishScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Composable
    private fun Finish(next: Kind? = Kind.SECRET_RULE, celebrate: Boolean = false, onNext: () -> Unit = {}, onBoard: () -> Unit = {}) =
        FinishScreen(Kind.GLYPH, 80, "Hint used", "Today", 140, 600, next, onNext, onBoard, celebrate)

    @Test
    fun showsScoreStarsDetailAndButtons() {
        var nexts = 0
        var boards = 0
        compose.setContent { Finish(onNext = { nexts++ }, onBoard = { boards++ }) }
        compose.onNodeWithText("+80").assertExists()
        compose.onNodeWithContentDescription("2 of 3 stars").assertExists()
        compose.onNodeWithText("Hint used").assertExists()
        compose.onNodeWithText("Today").assertExists()
        compose.onNodeWithText("140 / 600").assertExists()
        compose.onNodeWithText("Next: Secret Rule").performClick()
        compose.onNodeWithText("Back to board").performClick()
        assertEquals(1, nexts)
        assertEquals(1, boards)
    }

    @Test
    fun noNextWhenTheDayIsDone() {
        compose.setContent { Finish(next = null) }
        compose.onNodeWithText("Next:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Back to board").assertExists()
    }

    @Test
    fun confettiOnlyWhenCelebrating() {
        var celebrate by mutableStateOf(false)
        compose.setContent { Finish(celebrate = celebrate) }
        compose.onNodeWithTag("confetti").assertDoesNotExist()
        celebrate = true
        compose.onNodeWithTag("confetti").assertExists()
    }

    @Test
    fun noConfettiUnderReduceMotion() {
        compose.setContent { CompositionLocalProvider(LocalReduceMotion provides true) { Finish(celebrate = true) } }
        compose.onNodeWithTag("confetti").assertDoesNotExist()
        compose.onNodeWithText("+80").assertExists()
    }
}
