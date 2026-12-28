package com.mcosta.mybooks.ui.social

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.APP_NAME
import com.mcosta.mybooks.social.dayText
import com.mcosta.mybooks.social.model.InviteLink
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.look.AlertDialog
import com.mcosta.mybooks.ui.look.Button
import com.mcosta.mybooks.ui.look.OutlinedCard
import com.mcosta.mybooks.ui.look.fieldShape
import com.mcosta.mybooks.ui.look.flushIfFirst
import com.mcosta.mybooks.ui.look.flushStart
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * The whole link of an invitation, to the website, where a guest needs no app. It goes through the start page, which the
 * server answers as a page that exists, so that a chat shows Libravio beside the link.
 */
internal fun inviteUrl(code: String) = "https://marioruidacosta.github.io/MyBooksNewGeneration/app/?p=invite/$code"

internal fun worksUntil(moment: Instant, zone: TimeZone = TimeZone.currentSystemDefault()) = "Works until ${dayText(moment.toLocalDateTime(zone).date)}."

/** For how many days a friend's row says that they came through the link. */
private const val NEW_FRIEND_DAYS = 7

/** "Friends since today, from your link", in the first week of a friend who came through my link; else null. */
internal fun friendSince(person: Person, today: LocalDate, zone: TimeZone = TimeZone.currentSystemDefault()): String? {
    val day = person.fromMyLinkAt?.toLocalDateTime(zone)?.date ?: return null
    val days = day.daysUntil(today)
    if (days > NEW_FRIEND_DAYS) return null
    return "Friends since ${if (days <= 0) "today" else if (days == 1) "yesterday" else dayText(day)}, from your link"
}

/** My invitation link: to share, to copy, and to replace by a new one. */
@Composable
internal fun InviteCard(link: InviteLink?, error: String?, onRetry: () -> Unit, onCopied: () -> Unit, onNewLink: () -> Unit, modifier: Modifier = Modifier) {
    val sharer = LocalPlatformServices.current.textSharer
    @Suppress("DEPRECATION") // Its successor has no common way to make plain text.
    val clipboard = LocalClipboardManager.current
    var renewing by rememberSaveable { mutableStateOf(false) }
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    fun copy(text: String) {
        clipboard.setText(AnnotatedString(text))
        onCopied()
    }

    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Invite a friend", style = MaterialTheme.typography.titleLarge)
            Text("Whoever opens your link and accepts becomes your friend here.", style = MaterialTheme.typography.bodyMedium, color = soft)
            if (link == null && error != null) {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry, modifier = Modifier.flushStart()) { Text("Try again") }
                return@Column
            }
            Surface(shape = fieldShape(10.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        link?.let { "…/invite/${it.code}" } ?: "Making your link…",
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { link?.let { copy(inviteUrl(it.code)) } }, enabled = link != null) { Text("Copy") }
                }
            }
            // Together: the text button brings its own space above and below.
            Column {
                Button(
                    onClick = {
                        link?.let { "Read with me on $APP_NAME: ${inviteUrl(it.code)}" }?.let { if (sharer != null) sharer.share(it) else copy(it) }
                    },
                    enabled = link != null, modifier = Modifier.fillMaxWidth(),
                ) { Text("Share the link") }
                FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(link?.let { worksUntil(it.expiresAt) } ?: "Works for 30 days.", style = MaterialTheme.typography.bodyMedium, color = soft)
                    TextButton(onClick = { renewing = true }, modifier = Modifier.flushIfFirst(), enabled = link != null) { Text("Make a new link") }
                }
            }
        }
    }
    if (renewing) {
        AlertDialog(
            onDismissRequest = { renewing = false },
            title = { Text("Make a new link?") },
            text = { Text("The one you sent before stops working.") },
            confirmButton = { TextButton(onClick = { renewing = false; onNewLink() }) { Text("Make a new link") } },
            dismissButton = { TextButton(onClick = { renewing = false }) { Text("Cancel") } },
        )
    }
}
