package com.mcosta.mybooks

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.mcosta.mybooks.ui.social.COMMUNITY_RULES_URL
import com.mcosta.mybooks.ui.social.CreateProfileButton
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Creating a community profile says it agrees to the community rules, and the rules open from there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CommunityRulesNoteTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()
    private var created = 0

    private fun show(browser: Boolean = true) {
        val uris = object : UriHandler {
            override fun openUri(uri: String) {
                if (!browser) throw IllegalArgumentException("No activity to open $uri")
                opened += uri
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides uris) {
                MyBooksTheme { CreateProfileButton(enabled = true, onClick = { created++ }) }
            }
        }
    }

    /** The rules' link: the sentence's one clickable part that isn't the button (what TalkBack and a tap both use). */
    private fun pressTheLink() =
        compose.onNode(hasClickAction() and !hasAnyDescendant(hasText("Create profile")), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun communityRulesNoteOpensTheRules() {
        show()
        compose.onNodeWithText("By creating a profile you agree to the community rules.").assertExists()
        pressTheLink()
        compose.waitForIdle()
        assertEquals(listOf(COMMUNITY_RULES_URL), opened)
        assertEquals("https://marioruidacosta.github.io/MyBooksNewGeneration/community-rules.html", COMMUNITY_RULES_URL)
    }

    @Test
    fun theRulesSitAboveCreateProfile() {
        show()
        val rules = compose.onNodeWithText("By creating a profile you agree to the community rules.").fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithText("Create profile").fetchSemanticsNode().boundsInRoot
        assertTrue("rules $rules above button $button", rules.bottom <= button.top)
        compose.onNodeWithText("Create profile").performClick()
        assertEquals(1, created)
    }

    @Test
    fun withoutABrowserItSaysWhereTheRulesAre() {
        show(browser = false)
        pressTheLink()
        compose.waitForIdle()
        compose.onNodeWithText("Couldn't open a browser. The rules are at $COMMUNITY_RULES_URL").assertExists()
    }
}
