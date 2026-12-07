package com.mcosta.mybooks.data.covers

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException

private const val BN_HOST = "rnod.bnportugal.gov.pt"

/** Where the releases job publishes New books covers; a month's covers go when the month does. */
private const val RELEASE_COVERS = "https://marioruidacosta.github.io/MyBooks/releases/covers/"

/**
 * A cover link that may stop working: the National Library's image server (its https address fails) or a New books
 * cover (deleted after seven months). Such covers are kept as the book's own photo.
 */
fun isUnreliableCover(url: String?): Boolean = url != null && (url.startsWith(RELEASE_COVERS) || isNationalLibraryImage(url))

/** An image on the National Library's image server. */
fun isNationalLibraryImage(url: String): Boolean = url.substringAfter("://", "").substringBefore('/').substringBefore(':') == BN_HOST

/** Where to download [url] from: the Library's images through the wsrv.nl proxy (the Library answers only over http). */
fun keeperDownloadUrl(url: String): String = if (url.startsWith(RELEASE_COVERS)) url else wsrvImage(url, 1000) + "&output=jpg"

/** The National Library's image [url] through the wsrv.nl proxy, [width] pixels wide (the Library answers only over http). */
fun wsrvImage(url: String, width: Int): String =
    "https://wsrv.nl/?url=${("http://" + url.substringAfter("://")).encodeURLParameter()}&w=$width"

/** The image at [url], or null when it doesn't answer with one. */
suspend fun downloadImage(http: HttpClient, url: String): ByteArray? = try {
    val response = http.get(url)
    val type = response.contentType()
    if (response.status.isSuccess() && type != null && type.match(ContentType.Image.Any)) response.bodyAsBytes().takeIf { it.isNotEmpty() } else null
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

/**
 * Downloads an unreliable cover and stores it as a photo; returns its `cover:` reference, or null when it failed. When
 * the download fails, the copy [cached] from when the cover was last shown (the phone's image cache) is kept instead,
 * if it is a JPEG: the Library's images can be unreachable for days.
 */
class CoverKeeper(
    private val download: suspend (url: String) -> ByteArray?,
    private val store: CoverStore,
    private val cached: suspend (url: String) -> ByteArray? = { null },
) {
    suspend fun keep(url: String): String? {
        val bytes = download(keeperDownloadUrl(url))?.takeIf { it.isNotEmpty() } ?: cached(url)?.takeIf(::isJpeg)
        return bytes?.let(store::save)
    }
}

private fun isJpeg(bytes: ByteArray): Boolean = bytes.size > 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
