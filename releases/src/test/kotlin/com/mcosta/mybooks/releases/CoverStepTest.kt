package com.mcosta.mybooks.releases

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoverStepTest {
    private val dir: Path = Files.createTempDirectory("covers")
    private val store = DataStore(dir)
    private val bn = "https://rnod.bnportugal.gov.pt/ImagesBN/winlibimg.aspx?skey=&doc=1&img=2&save=true"

    private fun png(width: Int, height: Int): ByteArray =
        ByteArrayOutputStream().also { ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()

    private fun book(id: String, bnCover: String? = bn, cover: String? = null) = ReleaseBook(
        id = id, isbn = "9789722116954", title = "T$id", authors = listOf("A"), translators = emptyList(),
        year = 2026, genre = "novel", bnCover = bnCover, cover = cover,
    )

    private fun month(vararg books: ReleaseBook, month: String = "2026-12") =
        store.putMonth(MonthFile(month = month, updated = "2026-12-06T03:00:00Z", books = books.toList()))

    private fun step(download: (String) -> ByteArray?, limit: Int = 1000) = CoverStep(store, download, limit = limit, pause = {}, threads = 1)

    @Test
    fun downloadsScalesAndPublishes() {
        month(book("7"))
        val summary = step({ png(1000, 1500) }).run()
        assertEquals(1, summary.fetched)
        assertEquals(480, ImageIO.read(store.coverPath("7").toFile()).width)
        val published = store.month("2026-12")!!.books.single()
        assertEquals("$SITE_URL/covers/7.jpg", published.cover)
        assertEquals(bn, published.bnCover)
    }

    @Test
    fun oldFilesWithABnCoverAreMigrated() {
        month(book("7", bnCover = null, cover = bn))
        val asked = mutableListOf<String>()
        step({ asked += it; png(300, 450) }).run()
        val published = store.month("2026-12")!!.books.single()
        assertEquals("$SITE_URL/covers/7.jpg", published.cover)
        assertEquals(bn, published.bnCover)
        // Plain http first: the Library's https address is broken.
        assertEquals(bn.replaceFirst("https://", "http://"), asked.first())
    }

    @Test
    fun aFailedDownloadIsRetriedNextRun() {
        month(book("7"))
        val failed = step({ null }).run()
        assertEquals(1, failed.failed)
        val after = store.month("2026-12")!!.books.single()
        assertNull(after.cover)
        assertEquals(bn, after.bnCover)
        step({ png(300, 450) }).run()
        assertEquals("$SITE_URL/covers/7.jpg", store.month("2026-12")!!.books.single().cover)
    }

    @Test
    fun notAnImageIsRejected() {
        month(book("7"))
        step({ "<html>error</html>".toByteArray() }).run()
        assertFalse(store.coverPath("7").exists())
        assertNull(store.month("2026-12")!!.books.single().cover)
    }

    @Test
    fun limitHolds() {
        month(book("1"), book("2"), book("3"))
        assertEquals(2, step({ png(300, 450) }, limit = 2).run().fetched)
        assertEquals(1, store.month("2026-12")!!.books.count { it.cover == null })
        assertEquals(1, step({ png(300, 450) }, limit = 2).run().fetched)
    }

    @Test
    fun coversOfDroppedMonthsAreDeleted() {
        month(book("7"))
        store.coverPath("99").also { it.parent.createDirectories() }.writeBytes(png(10, 10))
        val summary = step({ png(300, 450) }).run()
        assertEquals(1, summary.deleted)
        assertFalse(store.coverPath("99").exists())
        assertTrue(store.coverPath("7").exists())
    }

    @Test
    fun whenTheLibraryWontAnswerTheProxyIsTried() {
        month(book("7"))
        val asked = mutableListOf<String>()
        val summary = step({ asked += it; if (it.startsWith("https://wsrv.nl/")) png(300, 450) else null }).run()
        assertEquals(mapOf("wsrv" to 1), summary.routes)
        assertEquals(3, asked.size)
        assertEquals(
            "https://wsrv.nl/?url=http%3A%2F%2Frnod.bnportugal.gov.pt%2FImagesBN%2Fwinlibimg.aspx%3Fskey%3D%26doc%3D1%26img%3D2%26save%3Dtrue&output=jpg",
            asked.last(),
        )
        assertEquals("$SITE_URL/covers/7.jpg", store.month("2026-12")!!.books.single().cover)
    }

    @Test
    fun aSlowLibraryStopsAtTheTimeBudget() {
        month(book("1"), book("2"), book("3"))
        var now = 0L
        // Each download takes 10 minutes: the budget (25) leaves room for three attempts, so book 1 only.
        val summary = CoverStep(store, { now += 600_000; null }, limit = 1000, pause = {}, budgetMillis = 25 * 60_000, clock = { now }, threads = 1).run()
        assertEquals(1, summary.failed)
        assertEquals(3, store.month("2026-12")!!.books.size)
    }

    @Test
    fun theNewestMonthComesFirst() {
        month(book("1"), month = "2026-11")
        month(book("2"), month = "2026-12")
        step({ png(300, 450) }, limit = 1).run()
        assertTrue(store.coverPath("2").exists())
        assertFalse(store.coverPath("1").exists())
    }

    @Test
    fun severalAtOnceStillFetchEachOnce() {
        month(*(1..20).map { book("$it") }.toTypedArray())
        val asked = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val summary = CoverStep(store, { asked += it; png(300, 450) }, pause = {}, threads = 4).run()
        assertEquals(20, summary.fetched)
        assertEquals(20, asked.size)
        assertEquals(20, store.month("2026-12")!!.books.count { it.cover != null })
    }

    @Test
    fun aBookWithoutAnyCoverIsLeftAlone() {
        month(book("7", bnCover = null))
        val asked = mutableListOf<String>()
        step({ asked += it; png(1, 1) }).run()
        assertTrue(asked.isEmpty())
        assertNull(store.month("2026-12")!!.books.single().cover)
    }
}
