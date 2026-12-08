package com.mcosta.mybooks

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.mcosta.mybooks.data.FavouriteAuthors
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.ui.notifications.FavouriteAuthorsScreen
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavouriteAuthorsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }

    @Test
    fun picksFromTheLibraryTypesANameAndRemovesOne() {
        val favourites = FavouriteAuthors(prefs)
        val library = MutableStateFlow(listOf("Afonso Cruz", "José Saramago"))
        compose.setContent { MyBooksTheme { FavouriteAuthorsScreen(favourites, library, onBack = {}) } }

        compose.onNodeWithText("No favourite authors yet", substring = true).assertExists()
        compose.onNodeWithTag("favourite-author-input").performTextInput("sara")
        compose.onNodeWithText("José Saramago").performClick()
        compose.onNodeWithTag("favourite-author-input").performTextInput("Valter Hugo Mãe")
        compose.onNodeWithText("Add").performClick()
        compose.waitForIdle()
        assertEquals(listOf("José Saramago", "Valter Hugo Mãe"), favourites.names.value)

        compose.onNodeWithContentDescription("Remove José Saramago").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Valter Hugo Mãe"), favourites.names.value)
        compose.onAllNodesWithText("José Saramago").assertCountEquals(0)
    }
}
