package com.mcosta.mybooks.ui.brainshelf.board

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.brainshelf.BoardRow
import com.mcosta.mybooks.ui.brainshelf.today.BrainshelfFrame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoardScreenTest {
    @get:Rule val compose = createComposeRule()

    private val rows = listOf(
        BoardRow(1, "a", "ana", "Ana Lima", null, 90, 3, isMe = false),
        BoardRow(2, "b", "rui", "Rui", null, 70, 0, isMe = false),
        BoardRow(3, "c", "eva", "Eva", null, 50, 0, isMe = false),
        BoardRow(4, "d", "joao", "João", null, 40, 0, isMe = false),
    )

    private fun show(hasProfile: Boolean?, onOpenAccount: () -> Unit = {}) {
        compose.setContent {
            BrainshelfFrame {
                BoardContent(BoardUiState(rows = rows, loading = false), hasProfile, onOpenAccount, onSelectTab = {}, onRetry = {})
            }
        }
    }

    @Test
    fun profilelessPlayerSeesHint() {
        var opened = 0
        show(hasProfile = false) { opened++ }

        compose.onNodeWithText("Make a community profile to appear on the board").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun playerWithAProfileOrUnknownSeesNoHint() {
        show(hasProfile = null)
        compose.onAllNodes(hasText("Make a community profile to appear on the board")).assertCountEquals(0)
    }

    @Test
    fun boardShowsAtUsernames() {
        show(hasProfile = true)

        compose.onNodeWithText("@ana").assertExists()
        compose.onNodeWithText("@joao").assertExists()
        compose.onAllNodes(hasText("ana")).assertCountEquals(0)
    }

    @Test
    fun podiumAndRowsShowRankNameAndScore() {
        show(hasProfile = true)

        // The podium's places are told by the avatars (the step numbers are drawn only); the rows carry their rank.
        for (place in listOf("1st place", "2nd place", "3rd place")) compose.onNodeWithContentDescription(place).assertExists()
        compose.onNodeWithText("4").assertExists()
        compose.onNodeWithText("1", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("@ana").assertExists()
        compose.onNodeWithText("90 pts").assertExists()
        compose.onNodeWithText("@joao").assertExists()
        compose.onNodeWithText("40 pts").assertExists()
    }
}
