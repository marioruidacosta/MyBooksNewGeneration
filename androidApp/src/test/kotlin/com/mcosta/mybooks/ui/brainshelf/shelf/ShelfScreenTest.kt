package com.mcosta.mybooks.ui.brainshelf.shelf

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.lifecycle.SavedStateHandle
import com.mcosta.mybooks.brainshelf.Hint
import com.mcosta.mybooks.brainshelf.PuzzleView
import com.mcosta.mybooks.brainshelf.ShelfCard
import com.mcosta.mybooks.brainshelf.ShelfPublic
import com.mcosta.mybooks.brainshelf.ShelfTry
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
class ShelfScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun rightPlacesAndTheLockAreTold() {
        val books = (1..5).map { ShelfCard("b$it", "Book $it", "Author $it") }
        val order = books.map { it.id }
        val tried = ShelfTry(order, listOf(true, false, false, false, false))
        val attempt = playing().copy(tries = listOf(tried), hintUsed = true, hint = Hint.Lock("b5", 4))
        val shelf = PuzzleView.ShelfOrder(3, ShelfPublic(books), attempt)
        val vm = ShelfViewModel(playWith(shelf), "2026-12-14", SavedStateHandle())
        compose.setContent { BrainshelfFrame { ShelfScreen(vm) } }
        compose.waitForText("Book 1")
        compose.onNodeWithContentDescription("Book 1 by Author 1, position 1 of 5, in the right place", substring = true).assertExists()
        compose.onNodeWithContentDescription("locked by the hint", substring = true).assertExists()
    }
}
