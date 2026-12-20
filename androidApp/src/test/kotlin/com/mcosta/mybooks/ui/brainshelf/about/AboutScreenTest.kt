package com.mcosta.mybooks.ui.brainshelf.about

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.mcosta.mybooks.ui.brainshelf.today.BrainshelfFrame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AboutScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `credits the book sources`() {
        compose.setContent { BrainshelfFrame { AboutScreen() } }
        compose.onNodeWithText("Wikidata (CC0)", substring = true).assertExists()
        compose.onNodeWithText("Project Gutenberg", substring = true).assertExists()
    }
}
