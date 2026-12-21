package com.mcosta.mybooks

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.mcosta.mybooks.data.FavouritePublishers
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.ui.notifications.FavouritePublishersScreen
import com.mcosta.mybooks.ui.notifications.knownPublishers
import com.mcosta.mybooks.ui.notifications.publisherNames
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavouritePublishersUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val stored = mutableMapOf<String, String>()
    private val prefs = object : Preferences {
        override fun get(key: String) = stored[key]
        override fun set(key: String, value: String) { stored[key] = value }
    }

    @Test
    fun picksAKnownOneTypesANameAndRemovesOne() {
        val favourites = FavouritePublishers(prefs)
        val known = MutableStateFlow(listOf("Antígona", "Tinta-da-china"))
        compose.setContent { MyBooksTheme { FavouritePublishersScreen(favourites, known, onBack = {}) } }

        compose.onNodeWithText("No favourite publishers yet. Type a name above.").assertExists()
        compose.onNodeWithTag("favourite-publisher-input").performTextInput("tinta da")
        compose.onNodeWithText("Tinta-da-china").performClick()
        compose.onNodeWithTag("favourite-publisher-input").performTextInput("Relógio D'Água")
        compose.onNodeWithText("Add").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Tinta-da-china", "Relógio D'Água"), favourites.names.value)

        compose.onNodeWithContentDescription("Remove Tinta-da-china").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Relógio D'Água"), favourites.names.value)
        compose.onAllNodesWithText("Tinta-da-china").assertCountEquals(0)
    }

    @Test
    fun publisherNamesAreListedOnce() {
        assertEquals(listOf("Antígona", "Caminho"), publisherNames(listOf("[Antígona]", "Antigona", null, "[s.n.]", " ", "Caminho")))
    }

    @Test
    fun theListsFailingLeavesTheLibrarysPublishers() = runBlocking {
        val library = flowOf(listOf(Book(title = "Um", publisher = "Antígona")))
        assertEquals(listOf("Antígona", "Caminho"), knownPublishers(library) { listOf("Caminho") }.last())
        assertEquals(listOf("Antígona"), knownPublishers(library) { error("no network") }.last())
    }
}
