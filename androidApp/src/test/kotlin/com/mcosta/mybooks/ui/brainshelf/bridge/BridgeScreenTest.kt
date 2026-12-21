package com.mcosta.mybooks.ui.brainshelf.bridge

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.BridgePublic
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.game.WordIndex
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
class BridgeScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun linksLeftForFullPoints() {
        val bridge = PuzzleView.Bridge(2, BridgePublic("cat", "moon", 4), playing())
        val vm = BridgeViewModel(playWith(bridge), { WordIndex(emptyList(), emptySet()) }, "2026-12-14", SavedStateHandle())
        compose.setContent { BrainshelfFrame { BridgeScreen(vm) } }
        compose.waitForText("moon")
        compose.onNodeWithText("4 links left for full points").assertExists()
    }
}
