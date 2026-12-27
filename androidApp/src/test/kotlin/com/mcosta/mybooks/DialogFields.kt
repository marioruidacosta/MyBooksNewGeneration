package com.mcosta.mybooks

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ViewRootForTest
import org.robolectric.shadows.ShadowDialog

/**
 * Robolectric never draws a dialog's window, and drawing is what does the last measuring of a text field in it:
 * a Compose test would wait for that forever. Call this before setContent to have it done whenever the main thread rests.
 */
fun measureDialogs() = Looper.getMainLooper().queue.addIdleHandler {
    ShadowDialog.getLatestDialog()?.window?.decorView?.let(::measure)
    true
}

private fun measure(view: View) {
    if (view is ViewRootForTest && view.hasPendingMeasureOrLayout) view.measureAndLayoutForTest()
    if (view is ViewGroup) for (i in 0 until view.childCount) measure(view.getChildAt(i))
}
