package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ChallengeProgress
import com.mcosta.mybooks.domain.Pace
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.celebrate.Celebration
import com.mcosta.mybooks.ui.celebrate.CelebrationDialog
import com.mcosta.mybooks.ui.components.ReadAgainDialog
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import java.io.File
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Finished!" asks what to remember, and reading a Read book again asks first; pictures of both in every look. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class FinishedDialogUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val book = Book(id = 1, title = "Stoner", authors = "John Williams", status = ReadingStatus.READ, rating = 4, dateRead = 1_710_244_800_000)
    private var look by mutableStateOf(Look.LIBRAVIO)

    private fun show(content: @Composable () -> Unit) {
        measureDialogs()
        compose.setContent {
            CompositionLocalProvider(LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers")) {
                MyBooksTheme(look) { content() }
            }
        }
    }

    private fun shoot(name: String) {
        val out = File("build/screenshots/finished").apply { mkdirs() }
        for (each in Look.entries) {
            look = each
            compose.waitForIdle()
            val bitmap = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
            File(out, "${each.name.lowercase()}-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun whatIsTypedIsHandedOverByDone() {
        var remembered: String? = null
        val challenge = ChallengeProgress(2026, 30, 19)
        show { CelebrationDialog(Celebration(book, 2026, 19, challenge, Pace.Ahead(1)), onRate = {}, onSetGoal = {}, onFinish = { remembered = it }) }
        compose.onNodeWithText("What will you remember?").performScrollTo().performTextInput("How quiet it is.")
        shoot("finished")
        compose.onNodeWithText("Done").performClick()
        assertEquals("How quiet it is.", remembered)
    }

    @Test
    fun settingAGoalKeepsWhatWasTyped() {
        var remembered: String? = null
        show { CelebrationDialog(Celebration(book, 2026, 19, null, null), onRate = {}, onSetGoal = { remembered = it }, onFinish = {}) }
        compose.onNodeWithText("What will you remember?").performScrollTo().performTextInput("Archer Sloane.")
        compose.onNodeWithText("Set a goal").performClick()
        assertEquals("Archer Sloane.", remembered)
    }

    @Test
    fun readingAgainNamesTheDateThatGoes() {
        var again = 0
        show { ReadAgainDialog(book, onReadAgain = { again++ }, onCancel = {}) }
        compose.onNodeWithText("Read Stoner again?").assertExists()
        compose.onNodeWithText("Its finish date, 12 Mar 2024, will be erased.").assertExists()
        shoot("read-again")
        compose.onNodeWithText("Read again").performClick()
        assertEquals(1, again)
    }
}
