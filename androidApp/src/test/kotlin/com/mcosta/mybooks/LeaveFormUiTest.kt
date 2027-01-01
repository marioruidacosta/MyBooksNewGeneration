package com.mcosta.mybooks

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.edit.EditBookScreen
import com.mcosta.mybooks.ui.edit.EditBookViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Leaving the book form with typed details asks first: a slip of the finger lost them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LeaveFormUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "leave-form-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val repo = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    })
    private val vm = EditBookViewModel(repo, bookId = null, isbn = null)
    private var left = 0

    private val services = PlatformServices(
        scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Cancelled },
        camera = object : CoverCamera { override suspend fun takePhoto(): ByteArray? = null },
        shrinker = object : PhotoShrinker { override fun shrink(photo: ByteArray, maxSide: Int) = photo },
        documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        },
    )

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private val restoration by lazy { StateRestorationTester(compose) }

    private fun show(typed: String) {
        restoration.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) { MyBooksTheme { EditBookScreen(vm, isNew = true, onBack = { left++ }, onSaved = {}) } }
        }
        vm.update { it.copy(title = typed) }
        compose.waitForIdle()
    }

    private fun goBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun withNothingTypedCancelLeavesAtOnce() {
        show(typed = "")
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, left)
        compose.onNodeWithText("Leave without saving?").assertDoesNotExist()
    }

    @Test
    fun cancelAsksAndKeepEditingStays() {
        show(typed = "Stoner")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Leave without saving?").assertExists()
        compose.onNodeWithText("What was typed will be lost.").assertExists()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Leave without saving?").assertDoesNotExist()
        assertEquals("Stoner", vm.state.value.form.title)
        assertEquals(0, left)
    }

    /** The Add buttons stay at the foot: the message at the top of the form was out of sight, and nothing seemed to happen. */
    @Test
    fun aMissingTitleIsShownBesideItsField() {
        show(typed = "")
        repeat(2) {
            compose.onNodeWithText("Notes (private)").performScrollTo()
            compose.onNodeWithText("To read").performClick()
            compose.waitForIdle()
            compose.onNode(hasText("Title *") and hasSetTextAction()).assertIsDisplayed().assertIsFocused()
            compose.onNodeWithText("Title is required").assertIsDisplayed()
        }
    }

    /** The phone turned after a refusal: the form stays where the reader had scrolled to. */
    @Test
    fun turningThePhoneDoesNotGoToTheFieldAgain() {
        show(typed = "")
        compose.onNodeWithText("To read").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Notes (private)").performScrollTo()
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithText("Notes (private)").assertIsDisplayed()
        compose.onNodeWithText("Title is required").assertIsNotDisplayed()
    }

    @Test
    fun aWrongIsbnIsShownBesideItsField() {
        show(typed = "Stoner")
        vm.update { it.copy(isbn = "978123") }
        compose.onNodeWithText("Notes (private)").performScrollTo()
        compose.onNodeWithText("To read").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("ISBN") and hasSetTextAction()).assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText("Invalid ISBN. Check the digits, or leave it empty.").assertIsDisplayed()
        // The label sits on the field's edge: with no room above, the top bar cut it in half.
        val form = compose.onNode(hasScrollAction()).getBoundsInRoot()
        val field = compose.onNode(hasText("ISBN") and hasSetTextAction()).getBoundsInRoot()
        assertTrue("$field in $form", field.top >= form.top + 8.dp)
    }

    @Test
    fun thePhonesBackAsksTooAndLeaveLeaves() {
        show(typed = "Stoner")
        goBack()
        compose.onNodeWithText("Leave without saving?").assertExists()
        assertEquals(0, left)
        compose.onNodeWithText("Leave").performClick()
        assertEquals(1, left)
    }
}
