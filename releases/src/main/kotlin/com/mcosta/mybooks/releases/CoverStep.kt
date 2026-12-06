package com.mcosta.mybooks.releases

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import javax.imageio.ImageIO
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.writeBytes

/** Where the site is published; covers are at `$SITE_URL/covers/<id>.jpg`. */
const val SITE_URL = "https://marioruidacosta.github.io/MyBooks/releases"

/**
 * Fetches the National Library's covers once and publishes them next to the month files, so the apps never
 * depend on the Library's image server (its https address fails; plain http is blocked in the apps).
 * A cover that can't be fetched is asked for again on the next run; covers of months no longer kept are deleted.
 */
class CoverStep(
    private val store: DataStore,
    /** The bytes at an address, or null when it can't be fetched. */
    private val download: (String) -> ByteArray?,
    private val siteUrl: String = SITE_URL,
    private val limit: Int = 1000,
    /** Between downloads, to go easy on the Library. */
    private val pause: () -> Unit = { Thread.sleep(1000) },
    /** No new cover is started after this long: the workflow's job stops at 60 minutes, harvest included. */
    private val budgetMillis: Long = 25 * 60_000L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class CoverSummary(val fetched: Int, val failed: Int, val deleted: Int)

    fun run(): CoverSummary {
        var fetched = 0
        var failed = 0
        val started = clock()
        val listed = mutableSetOf<String>()
        for (month in store.months()) {
            val file = store.month(month) ?: continue
            val books = file.books.map { book ->
                listed += book.id
                // Files written before the cover step kept the Library's address in `cover`.
                val source = book.bnCover ?: book.cover?.takeIf { "/ImagesBN/" in it }
                val path = store.coverPath(book.id)
                if (!path.exists() && source != null && fetched + failed < limit && clock() - started < budgetMillis) {
                    if (fetched + failed > 0) pause()
                    val jpeg = fetch(source)?.let(::scaledJpeg)
                    if (jpeg != null) {
                        path.parent.createDirectories()
                        path.writeBytes(jpeg)
                        fetched++
                    } else failed++
                }
                book.copy(cover = if (path.exists()) "$siteUrl/covers/${book.id}.jpg" else null, bnCover = source)
            }
            if (books != file.books) store.putMonth(file.copy(books = books))
        }
        val dropped = store.coverIds() - listed
        dropped.forEach { store.coverPath(it).deleteIfExists() }
        return CoverSummary(fetched, failed, dropped.size)
    }

    /** Plain http first (the Library's https address fails), then the address as given, then through the wsrv.nl proxy. */
    private fun fetch(source: String): ByteArray? {
        val http = source.replaceFirst("https://", "http://")
        return download(http)
            ?: (if (http != source) download(source) else null)
            ?: download("https://wsrv.nl/?url=${URLEncoder.encode(http, Charsets.UTF_8)}&output=jpg")
    }
}

/** [bytes] as a JPEG at most [width] pixels wide; null when they aren't an image. */
fun scaledJpeg(bytes: ByteArray, width: Int = 480): ByteArray? {
    val image = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull() ?: return null
    val w = minOf(width, image.width)
    val h = maxOf(1, image.height * w / image.width)
    val scaled = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    scaled.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        drawImage(image, 0, 0, w, h, java.awt.Color.WHITE, null)
        dispose()
    }
    return ByteArrayOutputStream().also { ImageIO.write(scaled, "jpg", it) }.toByteArray()
}

private val client: HttpClient = HttpClient.newBuilder()
    .followRedirects(HttpClient.Redirect.NORMAL)
    .connectTimeout(Duration.ofSeconds(20))
    .build()

/** The body at [url] when it answers 200; null on any other answer or error. */
fun httpDownload(url: String): ByteArray? = runCatching {
    val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(20)).GET().build()
    client.send(request, HttpResponse.BodyHandlers.ofByteArray()).takeIf { it.statusCode() == 200 }?.body()
}.getOrNull()
