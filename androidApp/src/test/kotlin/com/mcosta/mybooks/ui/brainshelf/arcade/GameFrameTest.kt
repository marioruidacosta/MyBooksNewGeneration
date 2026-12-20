package com.mcosta.mybooks.ui.brainshelf.arcade

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.brainshelf.Kind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GameFrameTest {
    @get:Rule
    val compose = createComposeRule()

    private val lives = Lives(2, 3, "2 of 3 free tests left")

    @Test
    fun livesAndPotHaveTextForTalkBack() {
        compose.setContent { GameFrame(Kind.SECRET_RULE, lives, 95, onBack = {}) { Text("the game") } }
        compose.onNodeWithContentDescription("2 of 3 free tests left").assertExists()
        compose.onNodeWithContentDescription("95 points possible").assertExists()
        compose.onNodeWithText("Secret Rule").assertExists()
        compose.onNodeWithText("the game").assertExists()
    }

    @Test
    fun backCallsOnBack() {
        var backs = 0
        compose.setContent { GameFrame(Kind.SECRET_RULE, lives, 95, onBack = { backs++ }) {} }
        compose.onNodeWithText("Back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun topRightReplacesLivesAndPot() {
        compose.setContent { GameFrame(Kind.BOOKS_QUIZ, lives, 95, onBack = {}, topRight = { Text("0:20") }) {} }
        compose.onNodeWithText("0:20").assertExists()
        compose.onNodeWithContentDescription("95 points possible").assertDoesNotExist()
        compose.onNodeWithContentDescription("2 of 3 free tests left").assertDoesNotExist()
    }
}
