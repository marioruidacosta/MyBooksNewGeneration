package com.mcosta.mybooks

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.platform.TextSharer
import com.mcosta.mybooks.social.ActivityService
import com.mcosta.mybooks.social.FriendsService
import com.mcosta.mybooks.social.ProfileService
import com.mcosta.mybooks.social.SafetyService
import com.mcosta.mybooks.social.SocialServices
import com.mcosta.mybooks.social.model.InviteLink
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.social.model.Profile
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.brainshelf.today.brainshelfServices
import com.mcosta.mybooks.ui.social.FriendsScreen
import com.mcosta.mybooks.ui.social.FriendsViewModel
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.time.Clock
import kotlin.time.Instant

/** "Invite a friend" above my friends: what its buttons do, and its pictures in every look, under build/screenshots/invite. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
class InviteShotTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/screenshots/invite").apply { mkdirs() }
    private var look by mutableStateOf(Look.entries.first())
    private val shared = mutableListOf<String>()
    private val asked = mutableListOf<Boolean>()

    private fun show(friends: List<Person> = listOf(rui.copy(fromMyLinkAt = Clock.System.now()), ana)) {
        val service = object : FriendsService by fake<FriendsService>({ name -> if (name == "friends") friends else emptyList<Person>() }) {
            override suspend fun inviteLink(fresh: Boolean): InviteLink {
                asked += fresh
                return InviteLink(if (fresh) "nEw000000000" else "k7Qm2vRtAb12", Instant.parse("2027-01-26T12:00:00Z"))
            }
        }
        val social = SocialServices(
            TestSocial(SessionState.SignedIn("me", "me@example.com")).auth,
            fake<ProfileService> { Profile("me", "maria", "Maria", null, Visibility.FRIENDS, true) }, service, fake<SafetyService>(), fake<ActivityService>(),
        )
        val vm = FriendsViewModel(social)
        compose.setContent {
            CompositionLocalProvider(LocalPlatformServices provides brainshelfServices(TextSharer { shared += it })) {
                MyBooksTheme(look) { Surface { FriendsScreen(vm, onBack = {}, onSignIn = {}, onOpenPerson = {}) } }
            }
        }
        compose.waitForIdle()
    }

    private fun shoot(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
        compose.waitForIdle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun theCardInEveryLook() {
        show()
        compose.onNodeWithText("Friends since today, from your link").assertExists()
        for (l in Look.entries) {
            look = l
            shoot(l.name.lowercase())
        }
        compose.onNodeWithText("Make a new link").performClick()
        for (l in Look.entries) {
            look = l
            shoot("${l.name.lowercase()}-new", compose.onNode(isDialog()))
        }
    }

    @Test
    fun shareGivesTheWholeLink() {
        show()
        compose.onNodeWithText("Share the link").performClick()
        assertEquals(listOf("Read with me on Libravio: https://marioruidacosta.github.io/MyBooksNewGeneration/app/?p=invite/k7Qm2vRtAb12"), shared)
    }

    @Test
    fun copySaysSo() {
        show()
        compose.onNodeWithText("Copy").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Link copied").assertExists()
        val clipboard = RuntimeEnvironment.getApplication().getSystemService(android.content.ClipboardManager::class.java)
        assertEquals("https://marioruidacosta.github.io/MyBooksNewGeneration/app/?p=invite/k7Qm2vRtAb12", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test
    fun aNewLinkIsMadeOnlyAfterAsking() {
        show()
        compose.onNodeWithText("Make a new link").performClick()
        compose.onNodeWithText("The one you sent before stops working.").assertExists()
        assertEquals(listOf(false), asked)
        compose.onNode(hasText("Make a new link") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertEquals(listOf(false, true), asked)
        compose.onNodeWithText("…/invite/nEw000000000").assertExists()
    }

    @Test
    fun withoutFriendsTheCardIsTheWayToStart() {
        show(friends = emptyList())
        compose.onNodeWithText("No friends yet. Send your link, or tap Find people.").assertExists()
        shoot("no-friends")
    }

    @Test
    @Config(qualifiers = "w360dp-h1500dp-xhdpi")
    fun inLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        shoot("large-text")
    }
}
