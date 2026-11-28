package com.mcosta.mybooks.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.mcosta.mybooks.data.covers.AndroidPhotoShrinker
import com.mcosta.mybooks.data.shelfphoto.PhotoLine
import com.mcosta.mybooks.data.shelfphoto.Spine
import com.mcosta.mybooks.data.shelfphoto.spinesOfPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads the spines in a photo of a shelf with ML Kit's text recognition from Play services, as [AndroidPageReader]: on
 * the phone, nothing is uploaded. Spine titles run along the spine, so the photo is read turned a quarter clockwise and
 * a quarter anticlockwise; each line's box is put back on the photo as taken, and [spinesOfPhoto] gathers the lines of
 * each spine, whether the books stand upright or lie in a pile.
 */
class AndroidSpineReader : SpineReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun read(photo: ByteArray): List<Spine> {
        val bitmap = withContext(Dispatchers.Default) {
            val upright = AndroidPhotoShrinker.shrink(photo, MAX_SIDE)
            requireNotNull(BitmapFactory.decodeByteArray(upright, 0, upright.size)) { "Couldn't read the photo" }
        }
        val width = bitmap.width
        val height = bitmap.height
        val readings = mutableListOf<List<PhotoLine>>()
        for (degrees in listOf(90, 270)) {
            val turned = withContext(Dispatchers.Default) {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
            }
            val text = recognize(turned)
            turned.recycle()
            // Each line's box put back on the photo as taken. Turned clockwise, the photo's left edge became the top and
            // its bottom edge the left; turned anticlockwise, its left edge became the bottom and its top edge the left.
            readings += text.textBlocks.flatMap { it.lines }
                .mapNotNull { line -> line.boundingBox?.let { line.text to it } }
                .sortedWith(compareBy({ it.second.top }, { it.second.left }))
                .mapIndexed { i, (words, box) ->
                    if (degrees == 90) PhotoLine(words, box.top, height - 1 - box.right, box.bottom, height - 1 - box.left, i)
                    else PhotoLine(words, width - 1 - box.bottom, box.left, width - 1 - box.top, box.right, i)
                }
        }
        val spines = spinesOfPhoto(readings)
        bitmap.recycle()
        return spines
    }

    private suspend fun recognize(bitmap: Bitmap): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { e -> cont.resumeWithException(IllegalStateException(e.message ?: "Couldn't read the spines", e)) }
    }

    private companion object {
        /** Spines are narrow and their print small: a little bigger than for a page. */
        const val MAX_SIDE = 3000
    }
}
