package com.mcosta.mybooks

import android.content.Context
import android.os.Looper
import android.provider.Settings as PhoneSettings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.mcosta.mybooks.ui.components.LAUNCH_INTRO_TAG
import com.mcosta.mybooks.ui.components.LaunchIntroShown
import com.mcosta.mybooks.ui.components.LocalOwlClips
import com.mcosta.mybooks.ui.components.OWL_MASCOT_TAG
import com.mcosta.mybooks.ui.components.START_QUOTE_TAG
import com.mcosta.mybooks.ui.social.SIGN_IN_SPINES_TAG
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.data.db.AppDatabase
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.library.LibraryFiles
import com.mcosta.mybooks.library.LibraryId
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.ui.App
import com.mcosta.mybooks.ui.Routes
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Nothing of the app shows without a signed-in account: the sign-in screen stands in front of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SignInGateUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val run = "gate-${System.nanoTime()}"
    private val files = context.filesDir.toOkioPath() / run
    private fun dbName(id: LibraryId) = "$run-${id.key}.db"
    private val reader = LibraryId.Account("u1")
    private val social = TestSocial()
    private val containers = mutableListOf<AppContainer>()

    private fun container(
        social: SocialServices? = this.social.services,
        appSettings: Settings? = null,
        socialSettings: Settings? = null,
        openDatabase: (LibraryId) -> AppDatabase = { id -> createAndroidDatabase(context, dbName(id)) },
    ) = AppContainer(
        openDatabase = openDatabase,
        deleteDatabase = { id -> context.deleteDatabase(dbName(id)) },
        libraryFiles = LibraryFiles(FileSystem.SYSTEM, files),
        httpEngine = MockEngine { respondError(HttpStatusCode.NotFound) },
        googleBooksApiKey = "",
        userAgent = "MyBooks test",
        releasesFileSystem = FileSystem.SYSTEM,
        releasesDir = files / "releases",
        socialServices = social,
        appSettings = appSettings,
        socialSettings = socialSettings,
    ).also { containers += it; runBlocking { it.start() } }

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
        // Background work (opening the library, keeping covers) must stop before its database file goes.
        runBlocking { containers.forEach { it.applicationScope.coroutineContext.job.cancelAndJoin() } }
        for (id in listOf(LibraryId.Local, reader)) context.deleteDatabase(dbName(id))
        FileSystem.SYSTEM.deleteRecursively(files)
        context.deleteSharedPreferences("$run-settings")
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))

    private fun waitFor(condition: () -> Boolean) = compose.waitUntil(10_000) { idle(); condition() }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** The app itself: its bottom bar's "Home" tab, or Search on Home. */
    private fun appShown() =
        compose.onAllNodesWithText("Home").fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodesWithContentDescription("Search").fetchSemanticsNodes().isNotEmpty()

    private fun signInShown() = shown("Send code")

    @Test
    fun signedOutShowsOnlySignIn() {
        val container = container()
        compose.setContent { App(container, services) }

        waitFor { signInShown() }
        assertTrue(shown("Email"))
        assertFalse(appShown())
        assertTrue(compose.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun signInLooksAsInTheWebapp() {
        val container = container()
        compose.setContent { App(container, services) }
        waitFor { signInShown() }

        // The webapp's page, element for element: spines, owl, name, lede, email, Send code, the new-account line.
        compose.onNodeWithTag(SIGN_IN_SPINES_TAG).assertExists()
        compose.onNodeWithTag(OWL_MASCOT_TAG).assertExists()
        assertTrue(shown("Libravio"))
        assertTrue(shown("Your library, wherever you read. Enter your email to sign in."))
        assertTrue(shown("New here? This creates your free account."))
        compose.onNodeWithText("New here? This creates your free account. Privacy policy").assertExists()
        assertFalse(shown("Email me a code"))

        compose.onNodeWithText("Email").performTextInput("reader@example.com")
        compose.onNodeWithText("Send code").performScrollTo().performClick()
        waitFor { shown("We sent a code to reader@example.com.") }
        compose.onNodeWithText("Sign in").assertExists()
        assertTrue(compose.onAllNodesWithTag(OWL_MASCOT_TAG).fetchSemanticsNodes().isEmpty())

        compose.onNodeWithText("Send a new code").performScrollTo().performClick()
        waitFor { shown("We sent a new code") }
        compose.onNodeWithText("Use another email").performScrollTo().performClick()
        waitFor { shown("New here?") }
    }

    /** The app signed out, writing down in [asked] the owl's clips it asks for. */
    private fun showSignIn(asked: MutableList<String>, showIntro: Boolean = false) {
        val container = container()
        compose.setContent {
            CompositionLocalProvider(LocalOwlClips provides { asked += it; null }) { App(container, services, showIntro = showIntro) }
        }
    }

    /** "turn" for files/owl/turn-winter.webp. */
    private fun moves(asked: List<String>) = asked.map { it.substringAfterLast('/').substringBefore('.').substringBefore('-') }

    @Test
    fun withAnimationsOffTheOwlAtSignInStaysStill() {
        val scale = PhoneSettings.Global.ANIMATOR_DURATION_SCALE
        val asked = mutableListOf<String>()
        PhoneSettings.Global.putFloat(context.contentResolver, scale, 0f)
        try {
            showSignIn(asked)
            waitFor { signInShown() }
            repeat(10) { idle() }
            compose.waitForIdle()
            assertEquals(emptyList<String>(), asked)
        } finally {
            PhoneSettings.Global.putFloat(context.contentResolver, scale, 1f)
        }
    }

    @Test
    fun theOwlAtSignInWaitsForTheOpeningToGo() {
        val asked = mutableListOf<String>()
        val shown = LaunchIntroShown.value
        LaunchIntroShown.value = false
        try {
            showSignIn(asked, showIntro = true)
            waitFor { signInShown() && asked.isNotEmpty() }
            // The opening leaves by itself; the quote after it stays until a tap.
            waitFor { compose.onAllNodesWithTag(LAUNCH_INTRO_TAG).fetchSemanticsNodes().isEmpty() }
            // Only the opening's own owl has moved: behind the quote, nobody would see the other.
            assertEquals(listOf("turn"), moves(asked))

            compose.onNodeWithTag(START_QUOTE_TAG).performClick()
            waitFor { asked.size > 1 }
            assertEquals(listOf("turn", "page"), moves(asked))
        } finally {
            LaunchIntroShown.value = shown
        }
    }

    @Test
    fun theAppIsBuiltOnceTheOpeningsAnimationIsOver() {
        // Building the first screen takes a phone up to a second, in which nothing on the screen can move.
        val shown = LaunchIntroShown.value
        LaunchIntroShown.value = false
        compose.mainClock.autoAdvance = false
        try {
            showSignIn(mutableListOf(), showIntro = true)
            for (ms in 0 until 2_400 step 200) {
                idle()
                compose.mainClock.advanceTimeBy(200)
                compose.onNodeWithTag(LAUNCH_INTRO_TAG).assertExists()
                assertFalse("built after ${ms + 200} ms", signInShown())
            }
            // Behind the quote, which stands still: ready when it is tapped away.
            compose.mainClock.autoAdvance = true
            waitFor { signInShown() }
            compose.onNodeWithTag(START_QUOTE_TAG).assertExists()
            assertTrue(compose.onAllNodesWithTag(LAUNCH_INTRO_TAG).fetchSemanticsNodes().isEmpty())
        } finally {
            LaunchIntroShown.value = shown
        }
    }

    @Test
    fun loadingShowsNeither() {
        social.session.value = SessionState.Loading
        val container = container()
        compose.setContent { App(container, services) }

        repeat(10) { idle() }
        compose.waitForIdle()
        assertFalse(signInShown())
        assertFalse(appShown())
    }

    @Test
    fun signedInShowsTheLibrary() {
        social.session.value = SessionState.SignedIn(reader.userId, null)
        val container = container()
        compose.setContent { App(container, services) }

        waitFor { appShown() }
        assertEquals(reader, container.libraries.active.value.id)
        assertFalse(signInShown())
    }

    @Test
    fun anOpenedScreenWaitsForSignIn() {
        val container = container()
        var opened = 0
        var route by mutableStateOf<String?>(Routes.SETTINGS)
        compose.setContent { App(container, services, openRoute = route, onOpened = { opened++; route = null }) }
        waitFor { signInShown() }
        repeat(10) { idle() }
        assertEquals(0, opened)

        social.session.value = SessionState.SignedIn(reader.userId, null)

        waitFor { shown("Your account") }
        assertEquals(1, opened)
    }

    @Test
    fun sessionRejectedShowsSignInAgain() {
        social.session.value = SessionState.SignedIn(reader.userId, null)
        val container = container()
        compose.setContent { App(container, services) }
        waitFor { appShown() }

        // The server rejected the session: the account's library stays, its changes queued.
        social.session.value = SessionState.SignedOut

        waitFor { signInShown() }
        assertTrue(shown("Sign in again to sync"))
        assertFalse(appShown())
        assertEquals(reader, container.libraries.active.value.id)
    }

    @Test
    fun aLibraryThatCantOpenIsExplained() {
        social.session.value = SessionState.SignedIn(reader.userId, null)
        val container = container(openDatabase = { id ->
            if (id == reader) throw IllegalStateException("unreadable") else createAndroidDatabase(context, dbName(id))
        })
        compose.setContent { App(container, services) }

        waitFor { shown("Couldn't open your library. Try signing in again.") }
        assertFalse(appShown())
        compose.onNodeWithText("Sign out").performClick()
        waitFor { signInShown() }
    }

    @Test
    fun noServerSettingsBlocksTheApp() {
        val container = container(social = null)
        compose.setContent { App(container, services) }

        waitFor { shown("This build has no server settings.") }
        assertFalse(appShown())
        assertFalse(signInShown())
    }

    /** A kept session still loading (an expired token refreshing over a slow network): its library shows meanwhile. */
    @Test
    fun loadingWithAKeptSessionShowsTheLibrary() {
        social.session.value = SessionState.Loading
        val prefs = context.getSharedPreferences("$run-settings", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("library.active", reader.key)
            .putString("session", """{"access_token":"a","refresh_token":"r","expires_in":3600,"token_type":"bearer","user":{"id":"${reader.userId}"}}""")
            .commit()
        val settings = SharedPreferencesSettings(prefs)
        val container = container(appSettings = settings, socialSettings = settings)
        compose.setContent { App(container, services) }

        waitFor { appShown() }
        assertFalse(signInShown())
    }
}
