package com.mcosta.mybooks.ui.brainshelf.rule

import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.RuleTest
import com.mcosta.mybooks.brainshelf.SecretRulePublic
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
class RuleScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theRuleButtonReadsIKnowTheRule() {
        val rule = PuzzleView.SecretRule(3, SecretRulePublic("word", listOf(RuleTest("rose", true)), listOf("a", "b")), playing())
        val vm = RuleViewModel(playWith(rule), "2026-12-14", SavedStateHandle())
        compose.setContent { BrainshelfFrame { RuleScreen(vm) } }
        compose.waitForText("I know the rule")
        // The arrow is drawn only, so TalkBack reads the words.
        compose.onNodeWithText("I know the rule").assertExists()
    }
}
