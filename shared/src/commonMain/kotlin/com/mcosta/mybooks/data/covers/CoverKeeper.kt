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

/** The catalogues whose links stay, and which the community takes as they are (`allowed_cover_url`), the Library's aside. */
private val CATALOGUES = Regex("^https://(books\\.google\\.com|books\\.googleusercontent\\.com|covers\\.openlibrary\\.org)(/|$)", RegexOption.IGNORE_CASE)

/** The public copy of a reader's own photo, on this server. */
private val READERS_COPY = Regex("^https://[^/]+/storage/v1/object/public/shared-covers/", RegexOption.IGNORE_CASE)

private val WEB_LINK = Regex("^https?://", RegexOption.IGNORE_CASE)

/**
 * A cover link that may stop working or that the community can't show: the National Library's image server (its https
 * address fails), a New books cover (deleted after seven months), another reader's photo (gone when they stop sharing
 * it) and any other website's. Such covers are kept as the book's own photo.
 */
fun isUnreliableCover(url: String?): Boolean = url != null && WEB_LINK.containsMatchIn(url) && !CATALOGUES.containsMatchIn(url)

/** An image on the National Library's image server. */
fun isNationalLibraryImage(url: String): Boolean = url.substringAfter("://", "").substringBefore('/').substringBefore(':') == BN_HOST

/**
 * Where to download [url] from: New books covers and readers' photos as they are, any other through the wsrv.nl proxy,
 * which also makes a JPEG of it.
 */
fun keeperDownloadUrl(url: String): String =
    if (url.startsWith(RELEASE_COVERS) || READERS_COPY.containsMatchIn(url)) url else wsrvImage(url, 1000) + "&output=jpg"

/** The image [url] through the wsrv.nl proxy, [width] pixels wide (the National Library answers only over http). */
fun wsrvImage(url: String, width: Int): String {
    val address = if (isNationalLibraryImage(url)) "http://" + url.substringAfter("://") else url
    return "https://wsrv.nl/?url=${address.encodeURLParameter()}&w=$width"
}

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
