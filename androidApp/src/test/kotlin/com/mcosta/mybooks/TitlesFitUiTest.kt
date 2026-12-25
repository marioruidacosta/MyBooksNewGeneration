package com.mcosta.mybooks

import android.content.Context
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.releases.ReleasesClient
import com.mcosta.mybooks.data.releases.ReleasesRepository
import com.mcosta.mybooks.ui.social.LocalMeButton
import com.mcosta.mybooks.ui.social.PersonAvatar
import com.mcosta.mybooks.ui.releases.ReleasesScreen
import com.mcosta.mybooks.ui.releases.ReleasesViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "New books in Portugal" is long for a top bar: it stays whole, on one line, on a narrow phone and with large text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xhdpi")
class TitlesFitUiTest {
    @get:Rule
    val compose = createComposeRule()

    private fun fits(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        val http = HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) })
        val dir = ApplicationProvider.getApplicationContext<Context>().filesDir.toOkioPath() / "titles-fit"
        val vm = ReleasesViewModel(ReleasesRepository(ReleasesClient(http), FileSystem.SYSTEM, dir))
        // Signed in: the profile button is in the bar too, beside Search.
        val me: @Composable () -> Unit = { IconButton(onClick = {}, modifier = Modifier.testTag("me")) { PersonAvatar(null, size = 32.dp) } }
        compose.setContent {
            MyBooksTheme {
                CompositionLocalProvider(LocalMeButton provides me) {
                    ReleasesScreen(vm, onOpenGenre = { _, _ -> }, onOpenName = { _, _, _ -> }, onSearch = {})
                }
            }
        }
        compose.onNodeWithTag("me").assertExists()
        val layouts = mutableListOf<TextLayoutResult>()
        val title = compose.onNodeWithText("New books in Portugal").fetchSemanticsNode()
        title.config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!(layouts)
        val layout = layouts.single()
        assertFalse("${layout.lineCount} lines at $fontScale", layout.lineCount > 1)
        assertFalse("cut off at $fontScale", layout.hasVisualOverflow)
    }

    @Test fun onANarrowPhone() = fits(1f)
    @Test fun withLargerText() = fits(1.5f)
    @Test fun withTheLargestText() = fits(2f)
}
