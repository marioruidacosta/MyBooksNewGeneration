package com.mcosta.mybooks.ui.social

import com.mcosta.mybooks.MainDispatcherTest
import com.mcosta.mybooks.data.FakeBookDao
import com.mcosta.mybooks.data.FakeBookmarkDao
import com.mcosta.mybooks.data.FakeChallengeDao
import com.mcosta.mybooks.data.FakeEbookDao
import com.mcosta.mybooks.data.FakeQuoteDao
import com.mcosta.mybooks.data.FakeSyncQueueDao
import com.mcosta.mybooks.data.FakeSyncStateDao
import com.mcosta.mybooks.data.db.BookEntity
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.library.FakeLibraries
import com.mcosta.mybooks.library.LibraryId
import com.mcosta.mybooks.social.FakeSocial
import com.mcosta.mybooks.share.SharingStatus
import com.mcosta.mybooks.social.model.SessionState
import com.mcosta.mybooks.social.model.Visibility
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.sync.FakeSyncServer
import com.mcosta.mybooks.sync.LibrarySync
import com.mcosta.mybooks.sync.RemoteApplier
import com.mcosta.mybooks.sync.SyncDatabase
import com.mcosta.mybooks.sync.SyncRecorder
import com.mcosta.mybooks.sync.SyncException
import com.mcosta.mybooks.sync.SignOutCheck
import com.mcosta.mybooks.sync.SyncStatus
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.ebooks.EbookFiles
import com.mcosta.mybooks.domain.EbookFormat
import okio.Buffer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class AccountViewModelTest : MainDispatcherTest() {
    private val fake = FakeSocial()
    private val ana = fake.addUser("ana")
    private val carla = fake.addUser("carla")

    private class RecordingShrinker : PhotoShrinker {
        var maxSide: Int? = null
        override fun shrink(photo: ByteArray, maxSide: Int): ByteArray {
            this.maxSide = maxSide
            return byteArrayOf(9, 9)
        }
    }

    private val shrinker = RecordingShrinker()

    private fun vm() = AccountViewModel(fake.services, shrinker, workDispatcher = mainDispatcher)

    @Test
    fun loadsProfileAndBlocked() = runTest {
        fake.signInAs(ana)
        fake.safetyService.block(carla)
        val vm = vm()
        assertEquals("ana", vm.state.value.profile?.username)
        assertEquals(listOf("carla"), vm.state.value.blocked.map { it.username })
    }

    @Test
    fun visibilityChangeIsSaved() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        vm.setVisibility(Visibility.PUBLIC)
        assertEquals(Visibility.PUBLIC, vm.state.value.profile?.visibility)
        assertEquals(Visibility.PUBLIC, fake.profileService.myProfile()?.visibility)
    }

    @Test
    fun displayNameIsSavedTrimmed() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        vm.saveDisplayName("  Ana Rita ")
        assertEquals("Ana Rita", fake.profileService.myProfile()?.displayName)
    }

    @Test
    fun blankDisplayNameRejected() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        vm.saveDisplayName("   ")
        assertEquals("Enter a name", vm.state.value.message)
        assertEquals("Ana", fake.profileService.myProfile()?.displayName)
    }

    @Test
    fun avatarIsShrunkTo512BeforeUpload() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        vm.setAvatar(byteArrayOf(1, 2, 3))
        assertEquals(512, shrinker.maxSide)
        assertContentEquals(byteArrayOf(9, 9), fake.uploadedAvatars.single())
        assertTrue(vm.state.value.profile?.avatarUrl != null)
    }

    @Test
    fun unblockRemovesFromList() = runTest {
        fake.signInAs(ana)
        fake.safetyService.block(carla)
        val vm = vm()
        vm.unblock(carla)
        assertTrue(vm.state.value.blocked.isEmpty())
    }

    @Test
    fun deleteAccountSignsOutAndRemovesProfile() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        vm.deleteAccount()
        assertTrue(vm.state.value.deleted)
        assertEquals(SessionState.SignedOut, fake.auth.session.value)
        fake.signInAs(carla)
        assertEquals(null, fake.profileService.person(ana))
    }

    @Test
    fun offlineShowsMessage() = runTest {
        fake.signInAs(ana)
        val vm = vm()
        fake.offline = true
        vm.setVisibility(Visibility.PUBLIC)
        assertEquals("You're offline", vm.state.value.message)
    }

    @Test
    fun turningSharingOffCallsServerAndUpdatesProfile() = runTest {
        fake.signInAs(ana)
        val forgotten = mutableListOf<String>()
        val sharing = SharingStatus(fake.services, backgroundScope, onActivated = {}, onDisabled = { forgotten += it })
        val vm = AccountViewModel(fake.services, shrinker, sharing = sharing, workDispatcher = mainDispatcher)
        assertTrue(vm.state.value.profile!!.shareActivity)
        vm.setShareActivity(false)
        assertFalse(vm.state.value.profile!!.shareActivity)
        assertFalse(fake.profileService.myProfile()!!.shareActivity)
        assertEquals(listOf(ana), forgotten)
    }

    @Test
    fun turningSharingOnUpdatesProfile() = runTest {
        fake.signInAs(ana)
        fake.profileService.setShareActivity(false)
        val vm = vm()
        vm.setShareActivity(true)
        assertTrue(vm.state.value.profile!!.shareActivity)
    }

    // ---- signing out while the library syncs ----

    /**
     * A synced library on this phone, with one book and one change waiting; [files]: with photo and ebook folders. Its
     * cloud is [owner]'s, the account signed in (whose token the calls carry).
     */
    private class SyncedLibrary(scope: CoroutineScope, owner: String, files: Boolean = false) {
        val books = FakeBookDao()
        val queue = FakeSyncQueueDao()
        val state = FakeSyncStateDao()
        val fs = FakeFileSystem()
        val covers = CoverStore(fs, "/covers".toPath())
        val ebookFiles = EbookFiles(fs, "/ebooks".toPath(), kotlinx.coroutines.Dispatchers.Unconfined)
        private val db = SyncDatabase(books, FakeQuoteDao(), FakeEbookDao(), FakeBookmarkDao(), FakeChallengeDao(), queue, state)
        private val recorder = SyncRecorder(queue, { 0L }, { true }, { it() })
        val server = FakeSyncServer(owner)
        val sync = LibrarySync(
            server, db, recorder, RemoteApplier(db, recorder, if (files) covers else null), { 0L }, scope,
            coverStore = if (files) covers else null, ebookFiles = if (files) ebookFiles else null,
        )

        suspend fun fill() {
            books.insert(
                BookEntity(
                    isbn = null, title = "Os Maias", authors = "Eça de Queirós", publisher = null, publishedYear = null,
                    pageCount = null, coverUrl = null, description = null, status = ReadingStatus.READ, rating = null,
                    notes = "", dateAdded = 0, dateRead = null, searchText = "os maias", uuid = "x",
                ),
            )
            queue.enqueue("books", "x", 0)
            state.set("seq", "7")
        }
    }

    private val engineJob = SupervisorJob()

    @AfterTest
    fun stopEngines() = engineJob.cancel()

    private suspend fun TestScope.syncedLibrary(): SyncedLibrary {
        val library = SyncedLibrary(CoroutineScope(StandardTestDispatcher(testScheduler) + engineJob), ana)
        library.fill()
        library.sync.start(ana)
        return library
    }

    @Test
    fun withoutSyncThereIsNoStatus() = runTest {
        fake.signInAs(ana)
        assertNull(vm().state.value.sync)
    }

    @Test
    fun syncStatusIsExposed() = runTest {
        fake.signInAs(ana)
        val library = syncedLibrary()
        val vm = AccountViewModel(fake.services, shrinker, sync = library.sync, workDispatcher = mainDispatcher)
        assertEquals(SyncStatus.Syncing, vm.state.value.sync?.status)

        advanceUntilIdle()

        val info = vm.state.value.sync!!
        assertEquals(SyncStatus.Synced(0), info.status)
        assertNull(info.merging)
        assertFalse(info.coversFull)
        assertEquals(0, info.setAside)
    }

    @Test
    fun setAsideChangesAreCounted() = runTest {
        fake.signInAs(ana)
        val library = SyncedLibrary(CoroutineScope(StandardTestDispatcher(testScheduler) + engineJob), ana)
        library.fill()
        // Past the first merge (which would refuse the book once more): one change, refused once.
        library.state.set(com.mcosta.mybooks.sync.mergedKey(ana), "1")
        library.server.refuse = { "too long" }
        library.sync.start(ana)
        val vm = AccountViewModel(fake.services, shrinker, sync = library.sync, workDispatcher = mainDispatcher)

        advanceUntilIdle()

        assertEquals(1, vm.state.value.sync?.setAside)
    }

    @Test
    fun retrySyncTriesAgainAtOnce() = runTest {
        fake.signInAs(ana)
        val library = SyncedLibrary(CoroutineScope(StandardTestDispatcher(testScheduler) + engineJob), ana)
        library.fill()
        library.server.failNext = SyncException(SyncException.Kind.OTHER, "500")
        library.sync.start(ana)
        val vm = AccountViewModel(fake.services, shrinker, sync = library.sync, workDispatcher = mainDispatcher)
        runCurrent()
        assertEquals(SyncStatus.Failed(1), vm.state.value.sync?.status)

        vm.retrySync()
        runCurrent()

        assertEquals(SyncStatus.Synced(0), vm.state.value.sync?.status)
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test
    fun deleteAccountRemovesItsLibrary() = runTest(timeout = 30.seconds) {
        val app = FakeLibraries(this, fake, engineJob)
        app.start()
        advanceUntilIdle()
        app.signIn(ana)
        advanceUntilIdle()
        app.active.addBook("Mensagem")
        val vm = AccountViewModel(fake.services, shrinker, sessions = app.sessions, libraries = app.libraries, workDispatcher = mainDispatcher)

        vm.deleteAccount()
        advanceUntilIdle()

        // The account's library is deleted with it; nothing moves into the no-account library.
        assertTrue(vm.state.value.deleted)
        assertTrue(LibraryId.Account(ana) in app.deleted)
        assertTrue(app.stores[LibraryId.Local]?.live().orEmpty().isEmpty())
    }

    // ---- a library that can't be opened ----

    @Test
    fun openFailureShowsMessage() = runTest(timeout = 30.seconds) {
        val app = FakeLibraries(this, fake, engineJob)
        app.start()
        advanceUntilIdle()
        app.active.addBook("Mensagem")
        app.failing = LibraryId.Account(ana)
        val vm = AccountViewModel(fake.services, shrinker, sessions = app.sessions, libraries = app.libraries, workDispatcher = mainDispatcher)
        assertNull(vm.state.value.openFailure)

        app.signIn(ana)
        advanceUntilIdle()

        // The phone's own library is shown, with the reason; nothing is deleted.
        assertEquals(LibraryId.Local, app.active.id)
        assertEquals("Couldn't open your library. Try signing in again.", vm.state.value.openFailure)
        assertTrue(app.deleted.isEmpty())
        assertEquals(setOf("Mensagem"), app.stores.getValue(LibraryId.Local).live().mapTo(mutableSetOf()) { it.title })
    }

    @Test
    fun openFailureGoesAtSignOutAndAtTheNextGoodSignIn() = runTest(timeout = 30.seconds) {
        val app = FakeLibraries(this, fake, engineJob)
        app.start()
        advanceUntilIdle()
        app.failing = LibraryId.Account(ana)
        val vm = AccountViewModel(fake.services, shrinker, sessions = app.sessions, libraries = app.libraries, workDispatcher = mainDispatcher)
        app.signIn(ana)
        advanceUntilIdle()
        assertTrue(vm.state.value.openFailure != null)

        // Signing out clears it.
        app.signOut(keep = true)
        advanceUntilIdle()
        assertNull(vm.state.value.openFailure)

        // A good sign-in doesn't bring it back.
        app.failing = null
        app.signIn(ana)
        advanceUntilIdle()
        assertEquals(LibraryId.Account(ana), app.active.id)
        assertNull(vm.state.value.openFailure)
    }
}
