package com.mcosta.mybooks.ui.notifications

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes

/** "9+" above nine. */
internal fun badgeText(unread: Int): String = if (unread > 9) "9+" else unread.toString()

private val REFRESH_EVERY = 5.minutes

/** Makes the list again now and every five minutes, only while the app is on screen. */
@Composable
internal fun KeepNoticesFresh(viewModel: NoticesViewModel) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_EVERY)
            }
        }
    }
}

/** The bell beside Search: unread count as its badge; opens the notifications page. */
@Composable
fun NoticesBell(viewModel: NoticesViewModel, onOpenList: () -> Unit) {
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val read by viewModel.read.collectAsStateWithLifecycle()
    val unread = notices.count { it.id !in read }
    KeepNoticesFresh(viewModel)

    IconButton(onClick = { viewModel.open(); onOpenList() }, modifier = Modifier.testTag("notices-bell")) {
        BadgedBox(badge = { if (unread > 0) Badge { Text(badgeText(unread)) } }) {
            Icon(Icons.Outlined.Notifications, "Notifications")
        }
    }
}
