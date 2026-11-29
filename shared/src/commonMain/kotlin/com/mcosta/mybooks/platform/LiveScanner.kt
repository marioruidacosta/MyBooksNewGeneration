package com.mcosta.mybooks.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** What the live camera read inside the frame. */
sealed interface CameraRead {
    /** A barcode's text (any format: the scanner keeps only books' EAN-13). */
    data class Barcode(val raw: String) : CameraRead
    /** Printed text, read when the frame shows no barcode. */
    data class Text(val text: String) : CameraRead
}

/** The scanner's frame: wide and short for a barcode or a printed ISBN, book-shaped for a cover. */
enum class ScanFrame(val widthFraction: Float, val aspect: Float) {
    Isbn(0.86f, 3.9f),
    Cover(0.62f, 2f / 3f),
}

/** The scanner's own live camera (a wide frame, printed ISBNs); where there is none, Google's scanner screen is used. */
interface LiveScanner {
    /**
     * The camera preview with [frame] drawn over it; only the frame's part of each picture is read and handed to
     * [onRead]. Asks for the camera when shown; [onUnavailable] says why it can't run (refused, no camera). Stops when
     * it leaves the screen or the app goes to the background.
     */
    @Composable
    fun Camera(modifier: Modifier, frame: ScanFrame, onRead: (CameraRead) -> Unit, onUnavailable: (String) -> Unit)
}
