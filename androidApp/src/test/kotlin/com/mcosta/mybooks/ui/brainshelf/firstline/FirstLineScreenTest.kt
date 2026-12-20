package com.mcosta.mybooks.ui.brainshelf.firstline

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.BookChoice
import com.mcosta.mybooks.brainshelf.FirstLinePublic
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.ui.brainshelf.today.BrainshelfFrame
import com.mcosta.mybooks.ui.brainshelf.today.playWith
import com.mcosta.mybooks.ui.brainshelf.today.playing
import com.mcosta.mybooks.ui.brainshelf.today.waitForText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h2000dp")
class FirstLineScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aWrongGuessIsStruckThroughUnderNotThese() {
        val choices = listOf(BookChoice("b1", "Wrong Book", "A"), BookChoice("b2", "Right Book", "B"))
        val line = PuzzleView.FirstLine(2, FirstLinePublic("It was a dark night", choices), playing().copy(guesses = listOf("b1"), clues = listOf("1850s")))
        val vm = FirstLineViewModel(playWith(line), "2026-12-14", SavedStateHandle())
        compose.setContent { BrainshelfFrame { FirstLineScreen(vm) } }
        compose.waitForText("Not these")
        compose.onNodeWithContentDescription("Wrong Book, wrong guess").assertExists()
        compose.onNodeWithText("1850s").assertExists()
        compose.onNodeWithText("It was a dark night").assertExists()
    }
}
