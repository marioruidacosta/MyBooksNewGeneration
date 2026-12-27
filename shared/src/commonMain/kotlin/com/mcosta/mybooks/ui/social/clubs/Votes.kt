package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.model.ClubSuggestion

private const val LIKE = "Like"
private const val DISLIKE = "Don't like"

/** "Like 3", with the number in [ink]. */
private fun counted(label: String, count: Int, ink: Color): AnnotatedString = buildAnnotatedString {
    append("$label ")
    withStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold)) { append("$count") }
}

/** What members think of a suggested book: the totals, never who. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Totals(suggestion: ClubSuggestion, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((icon, label, count) in listOf(Triple(ClubIcons.like, LIKE, suggestion.likes), Triple(ClubIcons.dislike, DISLIKE, suggestion.dislikes))) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                Text(counted(label, count, colors.onSurface), color = colors.onSurfaceVariant, style = ClubType.small)
            }
        }
    }
}

/** My vote on a suggested book, beside the totals. A tap on the one given takes it back. */
@Composable
internal fun VoteButtons(
    suggestion: ClubSuggestion, enabled: Boolean, onVote: (Boolean?) -> Unit, modifier: Modifier = Modifier, line: Color = DividerDefaults.color,
) = Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
    VoteButton(true, LIKE, suggestion.likes, suggestion, enabled, onVote)
    VerticalDivider(color = line)
    VoteButton(false, DISLIKE, suggestion.dislikes, suggestion, enabled, onVote)
}

@Composable
private fun RowScope.VoteButton(like: Boolean, label: String, count: Int, suggestion: ClubSuggestion, enabled: Boolean, onVote: (Boolean?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val chosen = suggestion.myVote == like
    val icon = if (like) { if (chosen) ClubIcons.likeChosen else ClubIcons.like } else if (chosen) ClubIcons.dislikeChosen else ClubIcons.dislike
    val ink = if (chosen) colors.onPrimaryContainer else colors.primary
    Row(
        Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
            .background(if (chosen) colors.primaryContainer else Color.Transparent)
            .selectable(chosen, enabled, Role.Button) { onVote(if (chosen) null else like) }
            .named("$label ${suggestion.book.title}: $count").padding(4.dp, 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = ink)
        Text(counted(label, count, if (chosen) ink else colors.onSurface), color = ink, style = ClubType.label)
    }
}
