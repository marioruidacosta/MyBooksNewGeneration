package com.mcosta.mybooks.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** How long an Undo for a book's status stays: it brings back a page and dates that are otherwise gone. */
private const val UNDO_MS = 10_000L

/**
 * Says what changed, with an Undo; the answer is whether it was tapped. Its time starts once nothing lies over the
 * screen: "Finished!" opens over the message about the very change that brought it.
 */
@Composable
fun rememberUndoOffer(snackbar: SnackbarHostState): suspend (message: String) -> Boolean {
    val window = LocalWindowInfo.current
    val time = LocalAccessibilityManager.current
        ?.calculateRecommendedTimeoutMillis(UNDO_MS, containsIcons = false, containsText = true, containsControls = true) ?: UNDO_MS
    return remember(snackbar, window, time) {
        { message ->
            coroutineScope {
                snackbar.currentSnackbarData?.dismiss()
                val clock = launch {
                    snapshotFlow { window.isWindowFocused }.collectLatest { uncovered ->
                        if (uncovered) {
                            delay(time)
                            snackbar.currentSnackbarData?.dismiss()
                        }
                    }
                }
                val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Indefinite)
                clock.cancel()
                result == SnackbarResult.ActionPerformed
            }
        }
    }
}
