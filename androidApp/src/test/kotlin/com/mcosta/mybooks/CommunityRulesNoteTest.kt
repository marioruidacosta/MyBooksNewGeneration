package com.mcosta.mybooks

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.mcosta.mybooks.ui.social.COMMUNITY_RULES_URL
import com.mcosta.mybooks.ui.social.CommunityRulesNote
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Assert.assertEquals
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

    @Test
    fun communityRulesNoteOpensTheRules() {
        val opened = mutableListOf<String>()
        val uris = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides uris) { MyBooksTheme { CommunityRulesNote() } }
        }
        compose.onNodeWithText("By creating a profile you agree to the community rules.").assertExists()
        // The link is the sentence's one clickable part (what TalkBack and a tap both use).
        compose.onNode(hasClickAction(), useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(listOf("https://marioruidacosta.github.io/MyBooksNewGeneration/community-rules.html"), opened)
        assertEquals(COMMUNITY_RULES_URL, opened.single())
    }
}
