package com.mcosta.mybooks.platform

import com.mcosta.mybooks.data.shelfphoto.Spine

/**
 * Reads the spines in a photo of a shelf, on the phone: each spine's text and where it lies across the shelf, read turned
 * both ways (spines are read sideways). Throws with a message if the photo can't be read.
 */
fun interface SpineReader {
    suspend fun read(photo: ByteArray): List<Spine>
}
