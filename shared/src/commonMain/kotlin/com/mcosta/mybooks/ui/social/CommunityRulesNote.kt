package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.ui.look.errorLine
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.releases.tryOpen

/** The community's rules on the website (docs/community-rules.html). */
const val COMMUNITY_RULES_URL = "https://marioruidacosta.github.io/MyBooksNewGeneration/community-rules.html"

/** Making a profile agrees to the community rules, which open in the browser. */
@Composable
fun CommunityRulesNote(modifier: Modifier = Modifier) {
    val uris = LocalUriHandler.current
    var failed by remember { mutableStateOf(false) }
    val style = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    Column(modifier) {
        Text(
            buildAnnotatedString {
                append("By creating a profile you agree to the ")
                withLink(LinkAnnotation.Url(COMMUNITY_RULES_URL, style) { failed = !uris.tryOpen(COMMUNITY_RULES_URL) }) {
                    append("community rules")
                }
                append(".")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // Room around the line, so the link is easy to tap.
            modifier = Modifier.padding(vertical = 12.dp),
        )
        if (failed) {
            Text(
                "Couldn't open a browser. The rules are at $COMMUNITY_RULES_URL",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error, textDecoration = errorLine,
            )
        }
    }
}

/** Create profile, with the community rules just above it: whenever the button is on screen, so are the rules. */
@Composable
fun CreateProfileButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CommunityRulesNote()
        Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Create profile") }
    }
}
