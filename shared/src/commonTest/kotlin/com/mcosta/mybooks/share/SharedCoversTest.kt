@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.mcosta.mybooks.share

import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.FakeShareStateDao
import com.mcosta.mybooks.data.PinnedTags
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.ShareStateEntity
import com.mcosta.mybooks.data.db.toBook
import com.mcosta.mybooks.data.db.toEntity
import com.mcosta.mybooks.data.suggestions.HiddenSuggestions
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.library.MemoryPreferences
import com.mcosta.mybooks.social.FakeSocial
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.supabase.coverLink
import com.mcosta.mybooks.social.supabase.coverToSend
import com.mcosta.mybooks.social.supabase.toBookArg
import com.mcosta.mybooks.sync.LibraryPrefs
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Shared books with a cover photo publish a public copy of it, so friends see the photo. */
class SharedCoversTest {
    private val fake = FakeSocial()
    private val ana = fake.addUser("ana")
    private val books = FakeBookDao()
    private val shares = FakeShareStateDao()
    private val coverStore = CoverStore(FakeFileSystem(), "/covers".toPath())
    private val prefs = MemoryPreferences()

    /** The public bucket: what was uploaded and removed. */
    private val covers = object : SharedCovers {
        val uploaded = mutableListOf<String>()
        val removed = mutableListOf<String>()
        var fail = false

        /** The shared books the server lists without their photo, and how often it was asked. */
        var lacking = emptyList<String>()
        var asked = 0
        override suspend fun missing(): List<String> {
            asked++
            if (fail) error("offline")
            return lacking
        }
        override suspend fun upload(shareId: String, jpeg: ByteArray): String {
            if (fail) error("offline")
            uploaded += shareId
            return "shared-covers/$ana/$shareId.jpg"
        }
        override suspend fun remove(shareId: String) {
            if (fail) error("offline")
            removed += shareId
        }

        /** The copies that are there, as the server would say. */
        val there = mutableSetOf<String>()
        override suspend fun exists(shareId: String): Boolean {
            if (fail) error("offline")
            return shareId in there
        }

        var outdated = emptyList<String>()
        override suspend fun outdated(): List<String> = outdated

        var cleaned = 0
        override suspend fun removeUnused() {
            cleaned++
        }
    }

    init {
        fake.signInAs(ana)
    }

    private var sharingOwner: String? = ana

    /** The books whose photo here is older than their cover: a newer one is still to be fetched. */
    private val stale = mutableSetOf<Long>()

    private fun TestScope.publisher(retryDelays: List<Duration> = listOf(5.seconds, 15.seconds)) = Publisher(
        shares, loadBook = { books.getById(it)?.toBook() }, activity = fake.activityService,
        activeOwner = { sharingOwner }, scope = backgroundScope, covers = covers, coverStore = coverStore,
        uuidOf = { "u$it" }, bookIdOf = { it.removePrefix("u").toLongOrNull() }, signedIn = { ana },
        clubsMayShow = { !prefs.get("club_cover.$it").isNullOrEmpty() }, photoIsCurrent = { it !in stale }, retryDelays = retryDelays,
    )

    private suspend fun book(cover: String?): Long =
        books.insert(Book(title = "Dune", status = ReadingStatus.READING, coverUrl = cover).toEntity())

    private suspend fun row(bookId: Long, pending: Boolean = true, deleted: Boolean = false) = ShareStateEntity(
        bookId, "s$bookId", ana, hasBefore = false, beforeStatus = null, beforeRating = null, beforeProgress = null,
        beforeReview = "", pending = pending, excluded = false, deleted = deleted,
    ).also { shares.upsert(it) }

    @Test
    fun aPhotoCoverIsPublishedAsItsPublicCopyUploadedOnce() = runTest {
        val id = book(coverStore.save(byteArrayOf(1, 2, 3)))
        row(id)
        val publisher = publisher()
        publisher.syncNow()
        assertEquals("shared-covers/$ana/s$id.jpg", fake.published.last().first.coverUrl)

        // A progress update: the same photo isn't uploaded again.
        books.update(books.getById(id)!!.toBook().copy(progressPercent = 40).toEntity())
        row(id)
        publisher.syncNow()
        assertEquals(listOf("s$id"), covers.uploaded)
        assertEquals("shared-covers/$ana/s$id.jpg", fake.published.last().first.coverUrl)
    }

    @Test
    fun aFailedPhotoUploadKeepsTheBookWaiting() = runTest {
        covers.fail = true
        val id = book(coverStore.save(byteArrayOf(1)))
        row(id)
        val publisher = publisher()
        publisher.syncNow()
        // The change goes out at once, without the photo (the server keeps the cover there was).
        assertNull(fake.published.single().first.coverUrl)
        assertTrue(shares.get(id)!!.pending)

        covers.fail = false
        publisher.syncNow()
        assertEquals("shared-covers/$ana/s$id.jpg", fake.published.last().first.coverUrl)
        assertFalse(shares.get(id)!!.pending)
    }

    @Test
    fun aFailedPhotoGoesByItselfLater() = runTest {
        covers.fail = true
        val id = book(coverStore.save(byteArrayOf(1)))
        row(id)
        val publisher = publisher()
        publisher.syncNow()
        advanceTimeBy(6.seconds)
        runCurrent()
        assertTrue(covers.uploaded.isEmpty())
        // Without another change or a restart, a little later each time.
        covers.fail = false
        advanceTimeBy(10.seconds)
        runCurrent()
        assertTrue(covers.uploaded.isEmpty())
        advanceTimeBy(6.seconds)
        runCurrent()
        assertEquals(listOf("s$id"), covers.uploaded)
        assertFalse(shares.get(id)!!.pending)
        advanceTimeBy(60.seconds)
        runCurrent()
        assertEquals(1, covers.uploaded.size)
    }

    @Test
    fun anOlderPhotoNeverReplacesTheNewOneMadeElsewhere() = runTest {
        val id = book("${CoverStore.PREFIX}u1.jpg").also { coverStore.put("u1.jpg", byteArrayOf(1)) }
        row(id)
        stale += id
        val publisher = publisher()
        publisher.syncNow()
        assertTrue(covers.uploaded.isEmpty())
        assertNull(publisher.photoCopyPath(id))
        assertNull(fake.published.single().first.coverUrl)
        assertFalse(shares.get(id)!!.pending)
    }

    @Test
    fun aReplacedPhotoReachesTheClubsThatShowABookNotShared() = runTest {
        // Clubs and year cards would go on showing the old picture, which may show too much.
        val kept = kept()
        val hidden = kept()
        val unshown = kept().also { prefs.set("club_cover.u$it", "3") }
        prefs.set("club_cover.u$kept", "3")
        covers.there += listOf("u$kept", "u$hidden")
        val publisher = publisher()
        publisher.syncNow()
        for (id in listOf(kept, hidden, unshown)) {
            books.update(books.getById(id)!!.toBook().copy(coverUrl = coverStore.save(byteArrayOf(9))).toEntity())
            publisher.photoReplaced(id)
        }
        covers.fail = true
        publisher.syncNow()
        covers.fail = false
        publisher.syncNow()
        // One that no club may show, or that has no copy, is left alone.
        assertEquals(listOf("u$kept"), covers.uploaded)
        assertTrue(fake.published.isEmpty())
    }

    @Test
    fun aReplacedPhotoReachesTheClubsWithSharingOff() = runTest {
        sharingOwner = null
        val id = book(coverStore.save(byteArrayOf(1)))
        covers.there += "u$id"
        val publisher = publisher()
        publisher.photoReplaced(id)
        publisher.syncNow()
        assertEquals(listOf("u$id"), covers.uploaded)
        assertTrue(fake.published.isEmpty())
        assertNull(shares.get(id))
    }

    @Test
    fun outdatedCopiesAreMadeAnewOncePerStartAndShareNothing() = runTest {
        val id = book(coverStore.save(byteArrayOf(1)))
        covers.there += "u$id"
        covers.outdated = listOf("u$id", "u999")
        val publisher = publisher()
        publisher.syncNow()
        publisher.syncNow()
        assertEquals(listOf("u$id"), covers.uploaded)
        assertTrue(fake.published.isEmpty())
        assertNull(shares.get(id))
    }

    @Test
    fun copiesRemovedWithSharingAreMadeAgain() = runTest {
        val id = book(coverStore.save(byteArrayOf(1)))
        row(id)
        val publisher = publisher()
        publisher.syncNow()
        publisher.removeUnusedCopies()
        assertEquals(1, covers.cleaned)
        row(id)
        publisher.syncNow()
        assertEquals(listOf("s$id", "s$id"), covers.uploaded)
    }

    @Test
    fun aRepairedBookThatIsGoneMeanwhileMakesNoNews() = runTest {
        val id = book(coverStore.save(byteArrayOf(1)))
        covers.lacking = listOf("u$id")
        publisher().syncNow()
        // Measured from the book as it is: nothing in it is new.
        val (sent, before) = fake.published.single()
        assertEquals(sent.status, before?.status)
    }

    @Test
    fun aFailedPhotoUploadDoesNotHoldBackTheOtherBooks() = runTest {
        covers.fail = true
        row(book(coverStore.save(byteArrayOf(1))))
        val other = book("https://covers.openlibrary.org/b/id/1-M.jpg")
        row(other)
        publisher().syncNow()
        assertEquals(2, fake.published.size)
        assertFalse(shares.get(other)!!.pending)
    }

    @Test
    fun aPhotoThatIsNotOnThisPhoneIsNotTriedAgain() = runTest {
        val id = book("${CoverStore.PREFIX}gone.jpg")
        row(id)
        publisher().syncNow()
        assertNull(fake.published.single().first.coverUrl)
        assertFalse(shares.get(id)!!.pending)
    }

    @Test
    fun unpublishingRemovesTheCopy() = runTest {
        val id = book(coverStore.save(byteArrayOf(1)))
        row(id, deleted = true)
        publisher().syncNow()
        assertEquals(listOf("s$id"), fake.unpublished)
        assertEquals(listOf("s$id"), covers.removed)
    }

    @Test
    fun booksWithoutTheirPhotoAreRepairedOncePerStart() = runTest {
        suspend fun photo() = book(coverStore.save(byteArrayOf(1)))
        suspend fun shared(id: Long) = row(id, pending = false).copy(shareId = "u$id").also { shares.upsert(it) }
        val known = photo().also { shared(it) }
        // Shared from another device: this phone has nothing about it.
        val elsewhere = photo()
        val excluded = photo().also { shares.upsert(shared(it).copy(excluded = true)) }
        val deleted = photo().also { shares.upsert(shared(it).copy(deleted = true)) }
        // Here its cover is still a link: the device with the photo sends it.
        val link = book("https://covers.openlibrary.org/b/id/1-M.jpg").also { shared(it) }
        val fine = photo().also { shared(it) }
        covers.lacking = listOf(known, elsewhere, excluded, deleted, link).map { "u$it" } + "u999"

        val publisher = publisher()
        publisher.syncNow()
        assertEquals(setOf("u$known", "u$elsewhere"), fake.published.map { it.first.shareId }.toSet())
        assertTrue(fake.published.all { it.first.coverUrl == "shared-covers/$ana/${it.first.shareId}.jpg" })
        assertFalse(shares.get(elsewhere)!!.pending)
        assertFalse(shares.get(fine)!!.pending)

        publisher.syncNow()
        assertEquals(2, fake.published.size)
        assertEquals(1, covers.asked)
    }

    @Test
    fun aServerWithoutTheRepairListIsFine() = runTest {
        covers.fail = true
        val id = book("https://covers.openlibrary.org/b/id/1-M.jpg")
        row(id)
        val publisher = publisher()
        publisher.syncNow()
        // The changes still go out, and the list is asked for again.
        assertEquals(1, fake.published.size)
        covers.fail = false
        publisher.syncNow()
        assertEquals(2, covers.asked)
    }

    @Test
    fun aSharedBooksPhotoHasItsPublicCopyForTheYearInReview() = runTest {
        val photo = book(coverStore.save(byteArrayOf(1, 2, 3)))
        row(photo, pending = false)
        val web = book("https://covers.example/dune.jpg")
        row(web, pending = false)
        val kept = book(coverStore.save(byteArrayOf(5)))
        row(kept, pending = false).also { shares.upsert(it.copy(excluded = true)) }
        val publisher = publisher()
        assertEquals("shared-covers/$ana/s$photo.jpg", publisher.photoCopyPath(photo))
        // A web cover goes as its link; a book kept private has no public copy.
        assertNull(publisher.photoCopyPath(web))
        assertNull(publisher.photoCopyPath(kept))
        assertEquals(listOf("s$photo"), covers.uploaded)
    }

    @Test
    fun aBookNeverSharedGetsItsPublicCopyForTheYearInReviewWithoutAnyActivity() = runTest {
        val unshared = book(coverStore.save(byteArrayOf(4)))
        val publisher = publisher()
        // Under the book's public id, where sharing it would put the copy too.
        assertEquals("shared-covers/$ana/u$unshared.jpg", publisher.photoCopyPath(unshared))
        assertEquals(listOf("u$unshared"), covers.uploaded)
        assertTrue(fake.published.isEmpty())
        assertNull(shares.get(unshared))
        // Asked again (Update), the same photo isn't sent twice.
        publisher.photoCopyPath(unshared)
        assertEquals(1, covers.uploaded.size)
    }

    /** "Don't share" chosen while sharing was off has no owner yet, and it counts all the same. */
    @Test
    fun aBookKeptPrivateWhileSharingWasOffHasNoPublicCopy() = runTest {
        val kept = book(coverStore.save(byteArrayOf(5)))
        shares.upsert(row(kept, pending = false).copy(owner = "", excluded = true))
        assertNull(publisher().photoCopyPath(kept))
        assertTrue(covers.uploaded.isEmpty())
    }

    @Test
    fun aSharedCoverPhotoIsServedFromThisServer() {
        assertEquals(
            "https://x.supabase.co/storage/v1/object/public/shared-covers/u1/b1.jpg",
            coverLink("shared-covers/u1/b1.jpg", "https://x.supabase.co"),
        )
        assertEquals("https://covers.openlibrary.org/b/id/1-M.jpg", coverLink("https://covers.openlibrary.org/b/id/1-M.jpg", "https://x.supabase.co"))
        assertNull(coverLink(null, "https://x.supabase.co"))
    }

    @Test
    fun aSharedPhotoOfThisServerIsSentAsItsPath() {
        val server = "https://x.supabase.co"
        val book = FeedBook("", null, "Dune", "", coverLink("shared-covers/u1/b1.jpg", server))
        assertEquals("shared-covers/u1/b1.jpg", book.toBookArg { coverToSend(it, server) }["cover_url"]?.jsonPrimitive?.contentOrNull)
        for (url in listOf(null, "shared-covers/u1/b1.jpg", "https://covers.openlibrary.org/b/id/1-M.jpg", "https://y.example/storage/v1/object/public/shared-covers/u1/b1.jpg")) {
            assertEquals(url, coverToSend(url, server))
        }
    }

    // ---- a "Don't share" book, for a club its reader chose to show its cover to ----

    private val changed = mutableListOf<String>()
    private val exclusions = ShareExclusions(prefs, { prefs.values.keys.toList() }, {})

    private fun TestScope.clubCovers(publisher: Publisher = publisher()) =
        ClubCovers(prefs, { prefs.values.keys.toList() }, { changed += it }, publisher = publisher, exclusions = exclusions, uuidOf = { "u$it" }, account = ana)

    private suspend fun kept(cover: String? = null): Long {
        val id = book(cover ?: coverStore.save(byteArrayOf(5)))
        shares.upsert(row(id, pending = false).copy(excluded = true))
        exclusions.mark("u$id", true)
        return id
    }

    @Test
    fun onlyThePhotoOfABookNotSharedIsHeldBack() = runTest {
        val shared = book(coverStore.save(byteArrayOf(1)))
        val covers = clubCovers()
        assertTrue(covers.holdsCoverBack(kept()))
        assertTrue(!covers.holdsCoverBack(kept("https://covers.example/dune.jpg")))
        assertTrue(!covers.holdsCoverBack(shared))
    }

    @Test
    fun itsCopyIsNotedForEveryDeviceAndMadeAnew() = runTest {
        val id = kept()
        val clubCovers = clubCovers()
        // Under its uuid, where the website looks for it too.
        assertEquals("shared-covers/$ana/u$id.jpg", clubCovers.privateCoverCopy(id, 3))
        assertEquals("3", clubCovers.value("club_cover.u$id"))
        assertEquals(listOf("club_cover.u$id"), changed)
        // Another device may have taken the last one down.
        clubCovers.privateCoverCopy(id, 4)
        assertEquals(listOf("u$id", "u$id"), covers.uploaded)
        assertEquals("3,4", clubCovers.value("club_cover.u$id"))
        // Every other use still leaves the book out.
        assertNull(clubCovers.coverCopy(id))
    }

    @Test
    fun itsCopyGoesOnceNoClubHasTheBook() = runTest {
        val id = kept()
        val clubCovers = clubCovers()
        clubCovers.privateCoverCopy(id, 3)
        clubCovers.privateCoverCopy(id, 4)
        clubCovers.tidyCovers(ana) { club, uuid -> club == 3L && uuid == "u$id" }
        assertEquals("4", clubCovers.value("club_cover.u$id"))
        assertEquals(emptyList(), covers.removed)
        // Another account's clubs say nothing about this library.
        clubCovers.tidyCovers("someone else") { _, _ -> true }
        assertEquals(emptyList(), covers.removed)
        // Offline: tried again the next time.
        covers.fail = true
        clubCovers.tidyCovers(ana) { _, _ -> true }
        assertEquals("4", clubCovers.value("club_cover.u$id"))
        covers.fail = false
        clubCovers.tidyCovers(ana) { _, _ -> true }
        assertEquals(listOf("u$id"), covers.removed)
        assertNull(clubCovers.value("club_cover.u$id"))
        // The removal reaches the other devices.
        assertTrue("club_cover.u$id" in clubCovers.keys)
    }

    @Test
    fun aBookSharedMeanwhileKeepsItsCopy() = runTest {
        val id = kept()
        val clubCovers = clubCovers()
        clubCovers.privateCoverCopy(id, 3)
        exclusions.mark("u$id", false)
        clubCovers.tidyCovers(ana) { _, _ -> true }
        assertEquals(emptyList(), covers.removed)
        assertNull(clubCovers.value("club_cover.u$id"))
    }

    @Test
    fun theNotesSync() = runTest {
        val clubCovers = clubCovers()
        val synced = LibraryPrefs(PinnedTags(MemoryPreferences()), HiddenSuggestions(MemoryPreferences()), clubCovers = clubCovers)
        synced.set("club_cover.x", "3,4")
        assertEquals("3,4", synced.get("club_cover.x"))
        assertTrue("club_cover.x" in synced.keys)
        assertEquals(emptyList(), changed)
        synced.set("club_cover.x", null)
        assertNull(synced.get("club_cover.x"))
    }
}
