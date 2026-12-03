package com.mcosta.mybooks.ui.social

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink

/** The community's rules on the website (docs/community-rules.html). */
const val COMMUNITY_RULES_URL = "https://marioruidacosta.github.io/MyBooksNewGeneration/community-rules.html"

/** Under Create profile: making a profile agrees to the community rules, which open in the browser. */
@Composable
fun CommunityRulesNote(modifier: Modifier = Modifier) {
    val link = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            append("By creating a profile you agree to the ")
            withLink(LinkAnnotation.Url(COMMUNITY_RULES_URL, link)) { append("community rules") }
            append(".")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
