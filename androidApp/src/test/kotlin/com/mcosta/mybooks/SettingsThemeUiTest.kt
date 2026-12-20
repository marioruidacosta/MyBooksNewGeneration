package com.mcosta.mybooks

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.Appearance
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.BrainshelfLook
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.ui.settings.SettingsScreen
import com.mcosta.mybooks.ui.settings.SettingsViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings → Appearance: the website's looks as a Theme list; the one picked recolours the app and is remembered. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsThemeUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "settings-theme-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private val prefs = object : Preferences {
        val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun set(key: String, value: String) { values[key] = value }
    }

    @Test
    fun theThemeListOffersTheLooksAndRemembersTheChoice() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        }
        val appearance = Appearance(prefs)
        val vm = SettingsViewModel(repo, documents, appearance = appearance)
        var background = Color.Unspecified
        compose.setContent {
            val look by appearance.look.collectAsState()
            MyBooksTheme(look) {
                background = MaterialTheme.colorScheme.background
                SettingsScreen(vm)
            }
        }
        val names = listOf("Classic", "Paper", "Night", "Sepia", "Ink", "Ocean", "My wallpaper's colours")
        val tops = names.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        assertTrue(tops.zipWithNext().all { (a, b) -> a < b })
        // Classic by default, as the phone is set, with Goodreads' three choices beside it.
        compose.onNodeWithText("Classic").assertIsSelected()
        compose.onNodeWithText("Use system setting").assertIsSelected()
        compose.onNodeWithText("Night").assertIsNotSelected()
        compose.onNodeWithText("Dark").performClick()
        compose.waitForIdle()
        assertEquals("CLASSIC_DARK", prefs.values["appearance.look"])
        assertEquals(Color(0xFF1D1915), background)
        compose.onNodeWithText("Classic").assertIsSelected()
        compose.onNodeWithText("Follow my wallpaper's colours").assertDoesNotExist()

        compose.onNodeWithText("Night").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("NIGHT", prefs.values["appearance.look"])
        assertEquals(Color(0xFF0F1C18), background)
        compose.onNodeWithText("Night").assertIsSelected()
        // Each row is a full-size touch target, and each list (Theme, Brainshelf look) is one group for TalkBack.
        compose.onNodeWithText("Ocean").assertHeightIsAtLeast(48.dp)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertCountEquals(2)
    }

    @Test
    fun settingsShowsBrainshelfLookUnderTheme() {
        val repo = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        })
        val documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        }
        val appearance = Appearance(prefs)
        val vm = SettingsViewModel(repo, documents, appearance = appearance)
        compose.setContent { MyBooksTheme(appearance.look.collectAsState().value) { SettingsScreen(vm) } }

        val lookTop = compose.onNodeWithText("Brainshelf look").performScrollTo().getUnclippedBoundsInRoot().top
        assertTrue(lookTop > compose.onNodeWithText("Ocean").getUnclippedBoundsInRoot().top)
        compose.onNodeWithText("Always dark").assertExists()
        compose.onNodeWithText("Arcade").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Follow app theme").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.waitForIdle()
        assertEquals(BrainshelfLook.THEME, appearance.brainshelfLook.value)
        compose.onNodeWithText("Follow app theme").assertIsSelected()
    }
}
