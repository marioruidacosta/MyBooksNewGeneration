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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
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
    /** Downloads at once. */
    private val threads: Int = 4,
) {
    /** [routes]: how many covers came from each address (`http`, `https`, `wsrv`). */
    data class CoverSummary(val fetched: Int, val failed: Int, val deleted: Int, val routes: Map<String, Int> = emptyMap())

    fun run(): CoverSummary {
        val started = clock()
        // Newest month first: those are the books people look at.
        val months = store.months().sortedDescending().mapNotNull(store::month)
        val wanted = months.flatMap { file ->
            file.books.mapNotNull { book -> sourceOf(book)?.takeIf { !store.coverPath(book.id).exists() }?.let { book.id to it } }
        }.take(limit)
        val fetched = AtomicInteger()
        val failed = AtomicInteger()
        val routes = ConcurrentHashMap<String, AtomicInteger>()
        if (wanted.isNotEmpty()) store.coverPath("any").parent.createDirectories()
        val pool = Executors.newFixedThreadPool(threads)
        try {
            wanted.map { (id, source) ->
                pool.submit {
                    if (clock() - started >= budgetMillis) return@submit
                    val (bytes, route) = fetch(source)
                    val jpeg = bytes?.let(::scaledJpeg)
                    if (jpeg != null) {
                        store.coverPath(id).writeBytes(jpeg)
                        fetched.incrementAndGet()
                        routes.computeIfAbsent(route) { AtomicInteger() }.incrementAndGet()
                    } else failed.incrementAndGet()
                    pause()
                }
            }.forEach { it.get() }
        } finally {
            pool.shutdown()
        }
        val listed = mutableSetOf<String>()
        for (file in months) {
            val books = file.books.map { book ->
                listed += book.id
                book.copy(cover = if (store.coverPath(book.id).exists()) "$siteUrl/covers/${book.id}.jpg" else null, bnCover = sourceOf(book))
            }
            if (books != file.books) store.putMonth(file.copy(books = books))
        }
        val dropped = store.coverIds() - listed
        dropped.forEach { store.coverPath(it).deleteIfExists() }
        return CoverSummary(fetched.get(), failed.get(), dropped.size, routes.mapValues { it.value.get() }.toSortedMap())
    }

    /** The Library's address; files written before the cover step kept it in `cover`. */
    private fun sourceOf(book: ReleaseBook): String? = book.bnCover ?: book.cover?.takeIf { "/ImagesBN/" in it }

    /** Plain http first (the Library's https address fails), then the address as given, then through the wsrv.nl proxy. */
    private fun fetch(source: String): Pair<ByteArray?, String> {
        val http = source.replaceFirst("https://", "http://")
        download(http)?.let { return it to "http" }
        if (http != source) download(source)?.let { return it to "https" }
        return download("https://wsrv.nl/?url=${URLEncoder.encode(http, Charsets.UTF_8)}&output=jpg") to "wsrv"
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
    .connectTimeout(Duration.ofSeconds(10))
    .build()

/** The body at [url] when it answers 200, else null and why (the status, or the error's kind). */
fun httpFetch(url: String): Pair<ByteArray?, String> = try {
    val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(10)).GET().build()
    val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
    if (response.statusCode() == 200) response.body() to "200" else null to response.statusCode().toString()
} catch (e: Exception) {
    null to e.javaClass.simpleName
}
