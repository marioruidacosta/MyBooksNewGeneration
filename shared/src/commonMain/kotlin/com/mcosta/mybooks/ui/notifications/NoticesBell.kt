package com.mcosta.mybooks.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcosta.mybooks.notifications.NoticeTarget

/** "9+" above nine. */
internal fun badgeText(unread: Int): String = if (unread > 9) "9+" else unread.toString()

/** The bell beside Search: unread count as its badge. A row read is a row tapped, or all with Mark all read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticesBell(viewModel: NoticesViewModel, onOpen: (NoticeTarget) -> Unit, onOpenFavouriteAuthors: () -> Unit) {
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val read by viewModel.read.collectAsStateWithLifecycle()
    val unread = notices.count { it.id !in read }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refresh() }

    IconButton(onClick = { open = true; viewModel.open() }, modifier = Modifier.testTag("notices-bell")) {
        BadgedBox(badge = { if (unread > 0) Badge { Text(badgeText(unread)) } }) {
            Icon(Icons.Outlined.Notifications, "Notifications")
        }
    }
    if (!open) return
    ModalBottomSheet(onDismissRequest = { open = false }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notifications", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (unread > 0) TextButton(onClick = viewModel::markAllRead) { Text("Mark all read") }
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            if (notices.isEmpty()) item { Text("Nothing new", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
            items(notices, key = { it.id }) { n ->
                Text(
                    n.text,
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = false; viewModel.read(n); onOpen(n.target) }.padding(16.dp, 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (n.id in read) FontWeight.Normal else FontWeight.Bold,
                )
            }
        }
        TextButton(onClick = { open = false; onOpenFavouriteAuthors() }, Modifier.padding(8.dp)) { Text("Favourite authors") }
    }
}
