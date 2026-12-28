package com.mcosta.mybooks

import android.os.Looper
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.job
import org.robolectric.Shadows.shadowOf

/** Ends a screen's own work and waits for it. It reads the library until then, so call this before closing the database. */
fun ComposeTestRule.endWork(model: ViewModel?) {
    val work = model?.viewModelScope?.coroutineContext?.job ?: return
    work.cancel()
    waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        work.isCompleted
    }
}
