package com.mcosta.mybooks.sync

import com.mcosta.mybooks.domain.BookMedium
import com.mcosta.mybooks.share.ShareExclusions
import com.mcosta.mybooks.share.SHARE_EXCLUSIONS_SYNCED
import com.mcosta.mybooks.share.SHARE_EXCLUDED_PREFIX
import com.mcosta.mybooks.data.Preferences
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.FakeBookmarkDao
import com.mcosta.mybooks.data.FakeChallengeDao
import com.mcosta.mybooks.data.FakeEbookDao
import com.mcosta.mybooks.data.FakeQuoteDao
import com.mcosta.mybooks.data.FakeShareStateDao
import com.mcosta.mybooks.data.FakeSyncQueueDao
import com.mcosta.mybooks.data.FakeSyncStateDao
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.BookEntity
import com.mcosta.mybooks.data.db.BookmarkEntity
import com.mcosta.mybooks.data.db.ChallengeEntity
import com.mcosta.mybooks.data.db.EbookEntity
import com.mcosta.mybooks.data.db.QuoteEntity
import com.mcosta.mybooks.data.db.ShareStateEntity
import com.mcosta.mybooks.data.db.ShareStateDao
import com.mcosta.mybooks.data.db.toBook
import com.mcosta.mybooks.data.ebooks.EbookFiles
import com.mcosta.mybooks.domain.EbookFormat
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.searchKey
import com.mcosta.mybooks.share.Publisher
import com.mcosta.mybooks.share.ShareTracker
import com.mcosta.mybooks.social.FakeSocial
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okio.Buffer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OWNER = "owner"

/** Fails the [failCall]-th merge_library call (1-based) with OFFLINE; records the ids of every book merged. */
private class FlakyMerge(private val server: FakeSyncServer, private val failCall: Int) : SyncApi by server {
    var mergeCalls = 0
    val merged = mutableListOf<String>()

    override suspend fun mergeLibrary(books: List<SyncRow>): MergeResult {
        if (++mergeCalls == failCall) throw SyncException(SyncException.Kind.OFFLINE, "offline")
        val result = server.mergeLibrary(books)
        merged += books.map { it.id }
        return result
    }
}

/** Share state that fails every call while [fail] is set, like a process dying before it gets there. */
private class FlakyShareDao(private val inner: FakeShareStateDao = FakeShareStateDao()) : ShareStateDao by inner {
    var fail = false
    val rows get() = inner.rows

    private fun check() = check(!fail) { "share state unavailable" }

    override suspend fun get(bookId: Long): ShareStateEntity? {
        check()
        return inner.get(bookId)
    }

    override suspend fun upsert(row: ShareStateEntity) {
        check()
        inner.upsert(row)
    }

    override suspend fun all(): List<ShareStateEntity> {
        check()
        return inner.all()
    }
}

/** One phone, signed in for the first time: its library, share state, files and engine. */
private class Phone(api: SyncApi, scope: CoroutineScope, clock: () -> Long) {
    val books = FakeBookDao()
    val quotes = FakeQuoteDao()
    val ebooks = FakeEbookDao()
    val bookmarks = FakeBookmarkDao()
    val challenges = FakeChallengeDao()
    val queue = FakeSyncQueueDao()
    val state = FakeSyncStateDao()
    val shareDao = FlakyShareDao()
    val fs = FakeFileSystem()
    val covers = CoverStore(fs, "/covers".toPath())
    val ebookFiles = EbookFiles(fs, "/ebooks".toPath())
    val recorder = SyncRecorder(queue, clock, { true }, { it() })
    var pendingCalls = 0
    /** Which book became which, as the preferences are told. */
    val moved = mutableListOf<Pair<String, String>>()
    val prefValues = mutableMapOf<String, String>()
    val shares = ShareTracker(
        shareDao, activeOwner = { OWNER }, onPending = { pendingCalls++ }, uuidOf = { id -> books.getById(id)?.uuid },
        exclusions = ShareExclusions(
            object : Preferences {
                override fun get(key: String) = prefValues[key]
                override fun set(key: String, value: String) { prefValues[key] = value }
            },
            { prefValues.keys },
            onChanged = { key ->
                recorder.transaction {
                    state.set(prefTimeKey(key), clock().toString())
                    recorder.record(SyncTable.PREFS, key)
                }
            },
        ),
        bookIdOf = { uuid -> books.getByUuid(uuid)?.id },
    )
    val db = SyncDatabase(
        books = books, quotes = quotes, ebooks = ebooks, bookmarks = bookmarks, challenges = challenges,
        queue = queue, state = state, shareState = shareDao,
        prefs = object : SyncedPrefs {
            override val keys: Collection<String> get() = shares.exclusionKeys()
            override fun get(key: String) = shares.exclusionValue(key)
            override fun set(key: String, value: String?) = shares.storeExclusion(key, value)
            override fun bookMoved(from: String, to: String) { moved += from to to }
        },
    )
    val applier = RemoteApplier(db, recorder, covers, shares)
    val sync = LibrarySync(
        api, db, recorder, applier, clock, scope, shares = shares, coverStore = covers, ebookFiles = ebookFiles,
    )

    fun merge(api: SyncApi, shelfExists: (String) -> Boolean = { true }) = FirstMerge(api, db, applier, shares, covers, shelfExists)

    fun live() = books.rows.value.values.filter { !it.deleted }
    fun book(uuid: String): BookEntity? = books.rows.value.values.firstOrNull { it.uuid == uuid }
}

/** A book with every field timed [time]. */
private fun book(uuid: String, title: String, isbn: String? = null, time: Long = 100): BookEntity {
    val b = BookEntity(
        isbn = isbn, title = title, authors = "Eça de Queirós", publisher = null, publishedYear = null, pageCount = null,
        coverUrl = null, description = null, status = ReadingStatus.READ, rating = null, notes = "", dateAdded = 0,
        dateRead = null, searchText = searchKey("$title\nEça de Queirós"), uuid = uuid,
    )
    return b.copy(fieldTimes = timesJson(b.toRow(null).fields.keys.associateWith { time }))
}

private fun BookEntity.retimed(vararg times: Pair<String, Long>): BookEntity =
    copy(fieldTimes = timesJson(parseTimes(fieldTimes) + times))

class FirstMergeTest {
    private val engineJob = SupervisorJob()
    private val TestScope.engineScope get() = CoroutineScope(StandardTestDispatcher(testScheduler) + engineJob)

    @AfterTest
    fun stopEngines() = engineJob.cancel()

    private fun TestScope.server() = FakeSyncServer(OWNER, clock = { testScheduler.currentTime })
    private fun TestScope.phone(api: SyncApi) = Phone(api, engineScope) { testScheduler.currentTime }

    private fun FakeSyncServer.liveBooks() = stored().values.filter {
        it.table == SyncTable.BOOKS && (it.fields["deleted"] as? JsonPrimitive)?.booleanOrNull != true
    }

    @Test
    fun emptyDeviceJustPulls() = runTest {
        val server = server()
        server.push(listOf(book("c", "Os Maias").toRow(null)))
        val phone = phone(server)

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertTrue(server.calls.none { it.first == "merge" })
        assertEquals(listOf("c"), phone.live().map { it.uuid })
        assertNotNull(phone.state.get("merged:$OWNER"))
        assertIs<SyncStatus.Synced>(phone.sync.status.value)
    }

    @Test
    fun mergeMatchesAndAdoptsCloudIds() = runTest {
        val server = server()
        server.push(listOf(book("cloud", "Os Maias", isbn = "9789720049572", time = 500).copy(rating = 3).toRow(null)))
        val phone = phone(server)
        phone.books.insert(
            book("local", "Os Maias", isbn = "9789720049572").copy(notes = "Lido em 2020").retimed("notes" to 900),
        )

        phone.sync.start(OWNER)
        advanceUntilIdle()

        val local = phone.live().single()
        assertEquals("cloud", local.uuid)
        assertEquals(3, local.rating)
        assertEquals("Lido em 2020", local.notes)
        val cloud = server.liveBooks().single()
        assertEquals("cloud", cloud.id)
        assertEquals("Lido em 2020", cloud.fields["notes"]?.jsonPrimitive?.contentOrNull)
        assertEquals(3, cloud.fields["rating"]?.jsonPrimitive?.intOrNull)
        assertNotNull(phone.state.get("merged:$OWNER"))
        assertNull(phone.mergeProgress())
        assertTrue(phone.queue.rows.value.isEmpty())
        assertEquals(listOf("local" to "cloud"), phone.moved)
    }

    @Test
    fun aBookCombinedWithTheOneThatHasTheCloudIdIsToldToThePreferences() = runTest {
        val server = server()
        server.push(listOf(book("cloud", "Os Maias", isbn = "9789720049572", time = 500).toRow(null)))
        val phone = phone(server)
        phone.books.insert(book("one", "Os Maias", isbn = "9789720049572"))
        phone.books.insert(book("two", "Os Maias").copy(authors = "Eça de Queirós"))
        phone.sync.start(OWNER)
        advanceUntilIdle()
        // However the server matched them, every id that is gone was told with the one it became.
        val live = phone.live().map { it.uuid }.toSet()
        assertEquals(setOf("one", "two") - live, phone.moved.map { it.first }.toSet())
        assertTrue(phone.moved.all { it.second in live })
    }

    private fun Phone.mergeProgress() = sync.mergeProgress.value

    @Test
    fun secondDeviceNotesSurviveFirstMerge() = runTest {
        val server = server()
        val a = phone(server)
        val b = phone(server)
        // Two libraries from before sync (database v7): no field times at all, so "newest wins" can't choose.
        a.books.insert(
            book("a1", "Os Maias", isbn = "9789720049572").copy(notes = "Notes from A", review = "Same review", fieldTimes = "{}"),
        )
        b.books.insert(
            book("b1", "Os Maias", isbn = "9789720049572")
                .copy(notes = "Notes from B", review = "Same review", rating = 4, fieldTimes = "{}"),
        )

        a.sync.start(OWNER)
        advanceUntilIdle()
        advanceTimeBy(1_000)
        b.sync.start(OWNER)
        advanceUntilIdle()

        val joined = "Notes from A\n\nNotes from B"
        val cloud = server.liveBooks().single()
        assertEquals(joined, cloud.fields["notes"]?.jsonPrimitive?.contentOrNull)
        for (phone in listOf(a, b)) {
            val book = phone.live().single()
            assertEquals("a1", book.uuid)
            assertEquals(joined, book.notes)
            assertEquals("Same review", book.review)
            // A value beats an empty one when neither has a time.
            assertEquals(4, book.rating)
            assertTrue(phone.queue.rows.value.isEmpty())
        }
    }

    @Test
    fun interruptedFirstMergeResumesWithoutDuplicates() = runTest {
        val server = server()
        val api = FlakyMerge(server, failCall = 2)
        val phone = phone(api)
        for (n in 1..250) phone.books.insert(book("local-$n", "Livro número $n"))

        assertFailsWith<SyncException> { phone.merge(api).run(OWNER) }
        assertNull(phone.state.get("merged:$OWNER"))
        assertEquals(100, api.merged.size)

        // The app starts again: a new merge picks up where the last one stopped.
        val again = phone.merge(api)
        val seen = mutableListOf<Pair<Int, Int>?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { again.progress.collect { seen += it } }
        again.run(OWNER)

        assertEquals(250, api.merged.size)
        assertEquals(250, api.merged.toSet().size)
        assertEquals(250, phone.live().size)
        assertEquals(250, phone.live().map { it.uuid }.toSet().size)
        assertEquals(250, server.liveBooks().size)
        assertTrue((250 to 250) in seen, "progress: $seen")
        assertEquals(100 to 250, seen.filterNotNull().first())
        assertNull(again.progress.value)
        assertNotNull(phone.state.get("merged:$OWNER"))
    }

    @Test
    fun theWebsiteIsToldAfterTheExclusionUnderTheCloudId() = runTest {
        val server = server()
        server.push(listOf(book("C", "Os Maias", isbn = "9789720049572", time = 500).toRow(null)))
        val pushed = mutableListOf<String>()
        val api = object : SyncApi by server {
            override suspend fun push(rows: List<SyncRow>) = server.push(rows).also { pushed += rows.map { r -> r.id } }
        }
        val phone = phone(api)
        val id = phone.books.insert(book("S", "Os Maias", isbn = "9789720049572"))
        phone.shareDao.upsert(
            ShareStateEntity(
                id, shareId = "S", owner = OWNER, hasBefore = false, beforeStatus = null, beforeRating = null,
                beforeProgress = null, beforeReview = null, pending = false, excluded = true, deleted = false,
            ),
        )
        phone.shares.carryExclusionsOver()

        phone.sync.start(OWNER)
        advanceUntilIdle()

        val exclusion = pushed.lastIndexOf(SHARE_EXCLUDED_PREFIX + "C")
        val marker = pushed.indexOf(SHARE_EXCLUSIONS_SYNCED)
        assertTrue(exclusion >= 0, "pushed: $pushed")
        assertTrue(marker > exclusion, "the marker vouches for it, so it goes after: $pushed")
    }

    @Test
    fun sharedBookKeepsItsPublicIdThroughMerge() = runTest {
        val server = server()
        server.push(listOf(book("C", "Os Maias", isbn = "9789720049572", time = 500).toRow(null)))
        val phone = phone(server)
        val id = phone.books.insert(book("S", "Os Maias", isbn = "9789720049572"))
        phone.shareDao.upsert(
            ShareStateEntity(
                id, shareId = "S", owner = OWNER, hasBefore = false, beforeStatus = null, beforeRating = null,
                beforeProgress = null, beforeReview = null, pending = false, excluded = false, deleted = false,
            ),
        )

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertEquals("C", phone.books.getById(id)!!.uuid)
        val moved = phone.shareDao.get(id)!!
        assertEquals("C", moved.shareId)
        assertFalse(moved.deleted)

        // The old public copy goes through the existing unshare path; the book is published under its new id.
        val social = FakeSocial()
        val publisher = Publisher(
            phone.shareDao, loadBook = { phone.books.getById(it)?.toBook() }, activity = social.activityService,
            activeOwner = { OWNER }, scope = backgroundScope,
        )
        publisher.syncNow()
        assertEquals(listOf("S"), social.unpublished)
        assertEquals(listOf("C"), social.published.map { it.first.shareId })
        // Published against its current state: no feed entry for history.
        assertEquals(social.published.single().first, social.published.single().second)
        assertEquals(listOf(id), phone.shareDao.all().map { it.bookId })
    }

    @Test
    fun aTwinOnARemovedShelfTakesTheOtherCopysRealPlace() = runTest {
        val server = server()
        val phone = phone(server)
        phone.books.insert(book("a", "Os Maias", isbn = "9789720049572").copy(shelfId = "gone", shelfPosition = 1.0))
        phone.books.insert(book("b", "Os Maias: episódios").copy(shelfId = "real", shelfPosition = 2.0))

        phone.merge(server) { it == "real" }.run(OWNER)
        advanceUntilIdle()

        val kept = phone.live().single()
        assertEquals("real", kept.shelfId)
        assertEquals(2.0, kept.shelfPosition)
    }

    @Test
    fun duplicateLocalBooksAreCombined() = runTest {
        val server = server()
        val phone = phone(server)
        val first = phone.books.insert(book("a", "Os Maias", isbn = "9789720049572").copy(rating = 4).retimed("rating" to 300))
        val second = phone.books.insert(book("b", "Os Maias: episódios").copy(notes = "Releitura").retimed("notes" to 400))
        phone.quotes.insert(QuoteEntity(bookId = second, text = "Tudo isto é triste", page = 12, dateAdded = 0, uuid = "q"))
        phone.bookmarks.insert(BookmarkEntity(bookId = second, position = "p", label = "cap. 3", dateAdded = 0, uuid = "m"))

        phone.sync.start(OWNER)
        advanceUntilIdle()

        val kept = phone.live().single()
        assertEquals(first, kept.id)
        assertEquals(4, kept.rating)
        assertEquals("Releitura", kept.notes)
        assertEquals("9789720049572", kept.isbn)
        assertEquals(first, phone.quotes.getByUuid("q")!!.bookId)
        assertEquals(first, phone.bookmarks.getByUuid("m")!!.bookId)
        val cloudQuote = server.stored()[SyncTable.QUOTES to "q"]!!
        assertEquals(kept.uuid, cloudQuote.fields["book_id"]?.jsonPrimitive?.contentOrNull)
        assertEquals(1, server.liveBooks().size)
    }

    @Test
    fun setAsideBooksStayAndDoNotBlockTheMerge() = runTest {
        val server = server()
        server.refuse = { row -> if (row.fields["title"] == JsonPrimitive("Mau")) "title too long" else null }
        val phone = phone(server)
        phone.books.insert(book("x", "Os Maias"))
        phone.books.insert(book("y", "Mau"))

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertEquals(setOf("x", "y"), phone.live().map { it.uuid }.toSet())
        assertEquals(listOf("x"), server.liveBooks().map { it.id })
        assertEquals(1, phone.sync.setAside.value)
        assertNotNull(phone.state.get("merged:$OWNER"))
        assertIs<SyncStatus.Synced>(phone.sync.status.value)
    }

    @Test
    fun childrenChallengesAndEbooksAreUploadedAfterTheMerge() = runTest {
        val server = server()
        server.push(listOf(book("cloud", "Os Maias", isbn = "9789720049572", time = 500).toRow(null)))
        val phone = phone(server)
        val id = phone.books.insert(book("local", "Os Maias", isbn = "9789720049572"))
        phone.quotes.insert(QuoteEntity(bookId = id, text = "Tudo isto é triste", page = 12, dateAdded = 0, uuid = "q"))
        phone.ebooks.upsert(EbookEntity(id, EbookFormat.EPUB, "os-maias.epub", 10, 0, uuid = "local"))
        phone.challenges.upsert(ChallengeEntity(2026, 30, timesJson(mapOf("goal" to 10L, "deleted" to 10L))))

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertEquals("cloud", phone.ebooks.get(id)!!.uuid)
        assertEquals("cloud", server.stored()[SyncTable.QUOTES to "q"]?.fields?.get("book_id")?.jsonPrimitive?.contentOrNull)
        assertNotNull(server.stored()[SyncTable.EBOOKS to "cloud"])
        assertEquals(30, server.stored()[SyncTable.CHALLENGES to "2026"]?.fields?.get("goal")?.jsonPrimitive?.intOrNull)
        assertTrue(phone.queue.rows.value.isEmpty())
    }

    @Test
    fun newShareUsesBookUuid() = runTest {
        val phone = phone(server())
        val id = phone.books.insert(book("the-uuid", "Os Maias"))
        val before = phone.books.getById(id)!!.toBook()

        phone.shares.changed(before, before.copy(rating = 5))

        assertEquals("the-uuid", phone.shareDao.get(id)!!.shareId)
    }

    @Test
    fun signOutKeepsLibraryQueueAndState() = runTest {
        val server = server()
        val phone = phone(server)
        phone.books.insert(book("x", "Os Maias"))
        phone.sync.start(OWNER)
        advanceUntilIdle()
        phone.queue.enqueue("books", "x", 0)
        val state = phone.state.rows.toMap()

        phone.sync.signOut()

        // Kept for this account's next sign-in, which sends the queue and carries on from the stored cursor.
        assertEquals(listOf("x"), phone.live().map { it.uuid })
        assertEquals(listOf("x"), phone.queue.rows.value.map { it.rowId })
        assertEquals(state, phone.state.rows.toMap())
        assertEquals(SyncStatus.Off, phone.sync.status.value)
    }

    // ---- review fixes ----

    private suspend fun Phone.addEbook(bookId: Long, lastOpened: Long) {
        ebookFiles.store(bookId, EbookFormat.EPUB, Buffer().writeUtf8("epub of $bookId"))
        ebooks.upsert(
            EbookEntity(
                bookId, EbookFormat.EPUB, "$bookId.epub", 4, 0, lastOpened = lastOpened,
                uuid = books.getById(bookId)!!.uuid,
            ),
        )
    }

    private suspend fun Phone.share(bookId: Long, shareId: String) = shareDao.upsert(
        ShareStateEntity(
            bookId, shareId = shareId, owner = OWNER, hasBefore = false, beforeStatus = null, beforeRating = null,
            beforeProgress = null, beforeReview = null, pending = false, excluded = false, deleted = false,
        ),
    )

    private fun TestScope.publisher(phone: Phone, social: FakeSocial) = Publisher(
        phone.shareDao, loadBook = { phone.books.getById(it)?.toBook() }, activity = social.activityService,
        activeOwner = { OWNER }, scope = backgroundScope,
    )

    @Test
    fun twinsBothWithEbooksKeepNewerAndDeleteNoFile() = runTest {
        val phone = phone(server())
        val a = phone.books.insert(book("a", "Os Maias", isbn = "9789720049572"))
        val b = phone.books.insert(book("b", "Os Maias: episódios"))
        phone.addEbook(a, lastOpened = 100)
        phone.addEbook(b, lastOpened = 900)

        phone.sync.start(OWNER)
        advanceUntilIdle()

        val kept = phone.live().single()
        val ebook = phone.ebooks.get(kept.id)!!
        assertEquals(900L, ebook.lastOpened)
        assertEquals(kept.uuid, ebook.uuid)
        assertTrue(phone.ebookFiles.exists(kept.id, EbookFormat.EPUB))
        // The other copy's file stays on disk: it may exist only on this phone.
        assertTrue(phone.ebookFiles.exists(a, EbookFormat.EPUB))
        assertTrue(phone.ebookFiles.exists(b, EbookFormat.EPUB))
    }

    @Test
    fun interruptedAfterCommitReplaysMoves() = runTest {
        val server = server()
        server.push(listOf(book("C", "Os Maias", isbn = "9789720049572", time = 500).toRow(null)))
        val phone = phone(server)
        val a = phone.books.insert(book("S", "Os Maias", isbn = "9789720049572"))
        val b = phone.books.insert(book("b", "Os Maias: episódios"))
        phone.addEbook(b, lastOpened = 900)
        phone.share(a, "S")

        // The process dies after the batch is stored, before the share state is moved.
        phone.shareDao.fail = true
        runCatching { phone.merge(server).run(OWNER) }
        phone.shareDao.fail = false
        // The app starts again.
        phone.merge(server).run(OWNER)

        val kept = phone.live().single()
        assertEquals("C", kept.uuid)
        assertNotNull(phone.ebooks.get(kept.id))
        assertTrue(phone.ebookFiles.exists(kept.id, EbookFormat.EPUB))
        assertEquals("C", phone.shareDao.get(kept.id)!!.shareId)
        val social = FakeSocial()
        publisher(phone, social).syncNow()
        assertEquals(listOf("S"), social.unpublished)
        assertEquals(listOf("C"), social.published.map { it.first.shareId })
        assertEquals(listOf(kept.id), phone.shareDao.all().map { it.bookId })
    }

    @Test
    fun sharedBookIsPublishedWithMergedValues() = runTest {
        val server = server()
        server.push(listOf(book("C", "Os Maias", isbn = "9789720049572", time = 500).copy(rating = 5).toRow(null)))
        val phone = phone(server)
        val id = phone.books.insert(book("S", "Os Maias", isbn = "9789720049572").copy(rating = 2))
        phone.share(id, "S")

        phone.sync.start(OWNER)
        advanceUntilIdle()

        val social = FakeSocial()
        publisher(phone, social).syncNow()
        val (state, before) = social.published.single()
        assertEquals("C", state.shareId)
        assertEquals(5, state.rating)
        // Published against the merged values: the merge itself adds nothing to the feed.
        assertEquals(state, before)
    }

    @Test
    fun startDuringSignOutIsIgnored() = runTest {
        val server = server()
        server.push(listOf(book("c", "Os Maias").toRow(null)))
        val phone = phone(server)
        phone.sync.start(OWNER)
        advanceUntilIdle()

        phone.sync.signOut()
        val calls = server.calls.size
        // Something starts sync again before the account is signed out (session observer, foreground).
        phone.sync.start(OWNER)
        advanceUntilIdle()
        assertEquals(calls, server.calls.size)
        assertEquals(SyncStatus.Off, phone.sync.status.value)

        phone.sync.signOutFinished()
        server.push(listOf(book("d", "A Relíquia").toRow(null)))
        phone.sync.start(OWNER)
        advanceUntilIdle()
        assertEquals(listOf("c", "d"), phone.live().map { it.uuid })
    }

    @Test
    fun twinNotesAreConcatenated() = runTest {
        val server = server()
        val phone = phone(server)
        phone.books.insert(
            book("a", "Os Maias", isbn = "9789720049572").copy(notes = "Primeira leitura", review = "Bom")
                .retimed("notes" to 300, "review" to 300),
        )
        phone.books.insert(book("b", "Os Maias: episódios").copy(notes = "Releitura").retimed("notes" to 400))

        phone.sync.start(OWNER)
        advanceUntilIdle()

        val kept = phone.live().single()
        assertEquals("Releitura\n\nPrimeira leitura", kept.notes)
        assertEquals("Bom", kept.review)
        val cloud = server.liveBooks().single()
        assertEquals("Releitura\n\nPrimeira leitura", cloud.fields["notes"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun differentIsbnsAreNotMerged() = runTest {
        val server = server()
        server.push(listOf(book("cloud", "Os Maias", isbn = "9789720049572", time = 500).toRow(null)))
        val phone = phone(server)
        phone.books.insert(book("local", "Os Maias: episódios", isbn = "9789720049573"))

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertEquals(setOf("cloud", "local"), phone.live().map { it.uuid }.toSet())
        assertEquals(setOf("cloud", "local"), server.liveBooks().map { it.id }.toSet())
    }

    @Test
    fun emptyDevicePullsFromZeroAndUploadsGoals() = runTest {
        val server = server()
        server.push(listOf(book("c", "Os Maias").toRow(null)))
        val phone = phone(server)
        // A cursor left by another account.
        phone.state.set("seq", "5")
        phone.challenges.upsert(ChallengeEntity(2026, 30, timesJson(mapOf("goal" to 10L, "deleted" to 10L))))

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertEquals(listOf("c"), phone.live().map { it.uuid })
        assertEquals(30, server.stored()[SyncTable.CHALLENGES to "2026"]?.fields?.get("goal")?.jsonPrimitive?.intOrNull)
        assertTrue(phone.queue.rows.value.isEmpty())
    }

    @Test
    fun neverSyncedLocalDeletionsAreUploadedOnFirstMerge() = runTest {
        // A device whose only row is a deletion (the empty-device path), and one with a live book too.
        for (withLiveBook in listOf(false, true)) {
            val server = server()
            server.push(listOf(book("gone", "Mau").toRow(null)))
            val phone = phone(server)
            phone.books.insert(book("gone", "Mau").copy(deleted = true).retimed("deleted" to 200))
            if (withLiveBook) phone.books.insert(book("x", "Os Maias"))

            phone.sync.start(OWNER)
            advanceUntilIdle()

            val cloud = server.stored()[SyncTable.BOOKS to "gone"]!!
            assertEquals(true, (cloud.fields["deleted"] as? JsonPrimitive)?.booleanOrNull, "withLiveBook=$withLiveBook")
            assertNull(phone.book("gone"), "withLiveBook=$withLiveBook")
            phone.sync.stop()
        }
    }

    // ---- review fixes, round 2 ----

    @Test
    fun keepSignOutMidMergeReplaysShareMoves() = runTest {
        val server = server()
        server.push(listOf(book("C", "Os Maias", isbn = "9789720049572", time = 500).toRow(null)))
        val phone = phone(server)
        val id = phone.books.insert(book("S", "Os Maias", isbn = "9789720049572"))
        phone.share(id, "S")
        phone.sync.start(OWNER)
        // The merge stops after the batch is stored, before the share state moves (the share state fails once).
        phone.shareDao.fail = true
        advanceTimeBy(1)
        phone.shareDao.fail = false
        assertEquals("C", phone.books.getById(id)!!.uuid)
        assertNull(phone.state.get("merged:$OWNER"))

        phone.sync.signOut()

        assertEquals("C", phone.shareDao.get(id)!!.shareId)
        val social = FakeSocial()
        publisher(phone, social).syncNow()
        assertEquals(listOf("S"), social.unpublished)
        assertEquals(listOf("C"), social.published.map { it.first.shareId })
    }

    /** Runs [hook] once, at the first dispatch it sees: lets a test act in the middle of `start`. */
    private class HookDispatcher(private val inner: CoroutineDispatcher) : CoroutineDispatcher() {
        var hook: (() -> Unit)? = null

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            hook?.let {
                hook = null
                it()
            }
            inner.dispatch(context, block)
        }
    }

    @Test
    fun startRacingSignOutCannotRunAfterIt() = runTest {
        val server = server()
        server.push(listOf(book("c", "Os Maias").toRow(null)))
        val dispatcher = HookDispatcher(StandardTestDispatcher(testScheduler))
        val phone = Phone(server, CoroutineScope(dispatcher + engineJob)) { testScheduler.currentTime }
        // A start (another thread) passed the sign-out check; the whole sign-out runs before it goes on.
        dispatcher.hook = { launch(start = CoroutineStart.UNDISPATCHED) { phone.sync.signOut() } }

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertTrue(phone.books.rows.value.isEmpty())
        assertTrue(server.calls.none { it.first == "pull" })
        assertEquals(SyncStatus.Off, phone.sync.status.value)
    }

    @Test
    fun reSignInMatchesOwnCloudIds() = runTest {
        val server = server()
        // Two books with the same title and author, neither with an ISBN.
        server.push(listOf(book("e1", "Contos").toRow(null), book("e2", "Contos").toRow(null)))
        val phone = phone(server)
        // Kept from an earlier sign-in: the book already has its cloud id.
        phone.books.insert(book("e2", "Contos").copy(rating = 4).retimed("rating" to 300))

        phone.sync.start(OWNER)
        advanceUntilIdle()

        assertEquals(listOf("e2"), phone.live().filter { it.rating == 4 }.map { it.uuid })
        assertEquals(setOf("e1", "e2"), phone.live().map { it.uuid }.toSet())
        assertEquals(4, server.stored()[SyncTable.BOOKS to "e2"]?.fields?.get("rating")?.jsonPrimitive?.intOrNull)
    }

    /** A phone's copy joins a cloud copy of the same book; what both end up as. */
    private suspend fun TestScope.mediumAfterJoining(cloud: BookMedium?, phoneMedium: BookMedium?, phoneEbook: Boolean, phoneTime: Long): BookMedium? {
        advanceTimeBy(10_000)
        val server = server()
        server.mergeLibrary(listOf(book("cloud", "Os Maias", isbn = "9789720049572").copy(medium = cloud).retimed("medium" to 500).toRow(null)))
        val phone = phone(server)
        val id = phone.books.insert(book("local", "Os Maias", isbn = "9789720049572").copy(medium = phoneMedium).retimed("medium" to phoneTime))
        if (phoneEbook) phone.addEbook(id, lastOpened = 100)
        phone.sync.start(OWNER)
        advanceUntilIdle()
        val local = phone.live().single().medium
        val stored = server.liveBooks().single().fields["medium"]?.jsonPrimitive?.contentOrNull
        assertEquals(local?.name, stored, "the phone and the cloud agree")
        return local
    }

    @Test
    fun anEbookHereJoiningAPaperCloudCopyIsAnEbook() = runTest {
        assertEquals(BookMedium.EBOOK, mediumAfterJoining(BookMedium.PAPER, BookMedium.EBOOK, phoneEbook = true, phoneTime = 100))
    }

    @Test
    fun anEbookNeverChosenJoiningAPaperCloudCopyIsAnEbook() = runTest {
        assertEquals(BookMedium.EBOOK, mediumAfterJoining(BookMedium.PAPER, null, phoneEbook = true, phoneTime = 100))
    }

    @Test
    fun aPaperCopyHereDoesNotMakeTheCloudsEbookPaper() = runTest {
        assertEquals(BookMedium.EBOOK, mediumAfterJoining(BookMedium.EBOOK, BookMedium.PAPER, phoneEbook = false, phoneTime = 900))
    }

    @Test
    fun aPaperCopyHereDoesNotChooseForACloudCopyNeverChosen() = runTest {
        assertNull(mediumAfterJoining(null, BookMedium.PAPER, phoneEbook = false, phoneTime = 900))
    }

    @Test
    fun twoPaperCopiesStayPaper() = runTest {
        assertEquals(BookMedium.PAPER, mediumAfterJoining(BookMedium.PAPER, BookMedium.PAPER, phoneEbook = false, phoneTime = 900))
    }

    @Test
    fun aPaperBookOnlyHereReachesTheCloudAsPaper() = runTest {
        advanceTimeBy(10_000)
        val server = server()
        val phone = phone(server)
        phone.books.insert(book("local", "Os Maias").copy(medium = BookMedium.PAPER))
        phone.sync.start(OWNER)
        advanceUntilIdle()
        assertEquals(BookMedium.PAPER, phone.live().single().medium)
        assertEquals("PAPER", server.liveBooks().single().fields["medium"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun duplicateLocalBooksOneAnEbookStayAnEbook() = runTest {
        advanceTimeBy(10_000)
        val server = server()
        val phone = phone(server)
        phone.books.insert(book("a", "Os Maias", isbn = "9789720049572").copy(medium = BookMedium.PAPER).retimed("medium" to 900))
        val b = phone.books.insert(book("b", "Os Maias: episódios"))
        phone.addEbook(b, lastOpened = 100)
        phone.sync.start(OWNER)
        advanceUntilIdle()
        assertEquals(BookMedium.EBOOK, phone.live().single().medium)
        assertEquals("EBOOK", server.liveBooks().single().fields["medium"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun aChoiceUndoneHereDoesNotClearTheCloudsEbook() = runTest {
        assertEquals(BookMedium.EBOOK, mediumAfterJoining(BookMedium.EBOOK, null, phoneEbook = false, phoneTime = 900))
    }
}
