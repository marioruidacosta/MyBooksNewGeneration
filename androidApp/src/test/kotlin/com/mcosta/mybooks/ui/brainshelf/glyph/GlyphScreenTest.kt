package com.mcosta.mybooks.ui.brainshelf.glyph

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.GlyphExample
import com.mcosta.mybooks.brainshelf.GlyphPublic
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
class GlyphScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aUsedWordIsMarkedUsed() {
        val glyph = PuzzleView.Glyph(6, GlyphPublic(listOf(GlyphExample(listOf(1), listOf("fox"))), listOf(1, 2), listOf("fox", "owl")), playing())
        val vm = GlyphViewModel(playWith(glyph), "2026-12-14", SavedStateHandle())
        compose.setContent { BrainshelfFrame { GlyphScreen(vm) } }
        compose.waitForText("Words")
        val used = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Used")
        compose.onAllNodes(hasText("owl") and used).assertCountEquals(0)
        compose.onNodeWithText("owl").performClick()
        compose.onAllNodes(hasText("owl") and used and hasClickAction()).assertCountEquals(1)
    }
}
