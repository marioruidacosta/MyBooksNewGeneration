package com.mcosta.mybooks

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.releases.AllMonths
import com.mcosta.mybooks.data.releases.MonthBooks
import com.mcosta.mybooks.data.releases.ReleaseBook
import com.mcosta.mybooks.ui.library.OutsideSearchViewModel
import com.mcosta.mybooks.ui.library.Section
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.FeedBook
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.FriendReading
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.social.ActivityState
import com.mcosta.mybooks.ui.social.CommunityFeed
import com.mcosta.mybooks.ui.social.FeedCallbacks
import kotlin.time.Duration.Companion.minutes
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.ChallengeRepository
import com.mcosta.mybooks.data.PinnedTags
import com.mcosta.mybooks.data.QuoteRepository
import com.mcosta.mybooks.data.ebooks.Classic
import com.mcosta.mybooks.data.ebooks.ClassicsSource
import com.mcosta.mybooks.data.ebooks.EbookFiles
import com.mcosta.mybooks.data.ebooks.EbookMatcher
import com.mcosta.mybooks.data.ebooks.EbookRepository
import com.mcosta.mybooks.domain.EbookFormat
import com.mcosta.mybooks.domain.EbookMetadata
import com.mcosta.mybooks.platform.IncomingFile
import com.mcosta.mybooks.platform.Inspection
import com.mcosta.mybooks.ui.ebooks.AddEbookScreen
import com.mcosta.mybooks.ui.ebooks.AddEbookState
import com.mcosta.mybooks.ui.ebooks.AddEbookViewModel
import com.mcosta.mybooks.ui.ebooks.ClassicsScreen
import com.mcosta.mybooks.ui.ebooks.ClassicsViewModel
import okio.Buffer
import com.mcosta.mybooks.ui.scan.BatchScanScreen
import com.mcosta.mybooks.ui.scan.BatchScanViewModel
import com.mcosta.mybooks.ui.scan.ScanResult
import com.mcosta.mybooks.domain.BookFilter
import com.mcosta.mybooks.data.backup.BackupSerializer
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.covers.PhotoShrinker
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.platform.CoverCamera
import com.mcosta.mybooks.platform.CoverPhotoPicker
import com.mcosta.mybooks.platform.DocumentPicker
import com.mcosta.mybooks.platform.IsbnScanner
import com.mcosta.mybooks.platform.PlatformServices
import com.mcosta.mybooks.platform.ScanOutcome
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.LocalPlatformServices
import com.mcosta.mybooks.ui.activity.ReadingActivityScreen
import com.mcosta.mybooks.ui.activity.ReadingActivityViewModel
import com.mcosta.mybooks.ui.activity.YearReviewScreen
import com.mcosta.mybooks.ui.activity.YearReviewViewModel
import com.mcosta.mybooks.ui.detail.BookDetailScreen
import com.mcosta.mybooks.ui.detail.BookDetailViewModel
import com.mcosta.mybooks.ui.edit.EditBookViewModel
import com.mcosta.mybooks.ui.edit.EditBookScreen
import com.mcosta.mybooks.ui.home.HomeScreen
import com.mcosta.mybooks.ui.home.HomeViewModel
import com.mcosta.mybooks.ui.library.LibraryScreen
import com.mcosta.mybooks.ui.library.LibraryViewModel
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.ui.components.LAUNCH_INTRO_TAG
import com.mcosta.mybooks.ui.components.LaunchIntro
import com.mcosta.mybooks.ui.components.LocalOwlClips
import com.mcosta.mybooks.ui.components.OWL_DONE_TAG
import com.mcosta.mybooks.ui.components.OWL_MASCOT_TAG
import com.mcosta.mybooks.ui.components.OwlMascot
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.social.KeepLibraryCard
import com.mcosta.mybooks.sync.SignOutCheck
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import com.mcosta.mybooks.ui.social.SyncInfo
import com.mcosta.mybooks.ui.social.SyncStatusSection
import com.mcosta.mybooks.sync.SyncStatus
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import com.mcosta.mybooks.ui.social.SignInViewModel
import com.mcosta.mybooks.ui.social.SignInScreen
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import java.io.File

/**
 * The main screens, drawn with sample books and saved as images in build/screenshots, light and dark (CI keeps them
 * as an artifact). They're for looking at, not compared pixel by pixel: fonts differ between machines.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "screens-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val challenges = ChallengeRepository(db.challengeDao())
    private val repo = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    }, challenges = challenges)
    private val today = LocalDate.parse("2026-11-04")
    private val out = File("build/screenshots").apply { mkdirs() }

    private val services = PlatformServices(
        scanner = object : IsbnScanner { override suspend fun scan() = ScanOutcome.Cancelled },
        camera = object : CoverCamera { override suspend fun takePhoto(): ByteArray? = null },
        shrinker = object : PhotoShrinker { override fun shrink(photo: ByteArray, maxSide: Int) = photo },
        documents = object : DocumentPicker {
            override suspend fun save(suggestedName: String, mime: String, bytes: ByteArray) = false
            override suspend fun open(mimeTypes: List<String>): ByteArray? = null
        },
        photoPicker = object : CoverPhotoPicker { override suspend fun pickPhoto(): ByteArray? = null },
        // So the screens show their Share buttons (Quotes, the year in review), as on a phone.
        imageSharer = object : com.mcosta.mybooks.platform.ImageSharer {
            override suspend fun share(image: androidx.compose.ui.graphics.ImageBitmap, name: String) {}
        },
    )

    private fun day(text: String) = LocalDate.parse(text).atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    /** A small library like a real one: reading, read with scores and dates, to read, to buy. */
    private fun sampleLibrary(): Long = runBlocking {
        val books = listOf(
            Book(title = "Princípio, meio, fim", authors = "Valeria Luiselli", status = ReadingStatus.READING, progressPercent = 26, pageCount = 384, publisher = "Alfaguara"),
            Book(title = "Jalan Jalan: Uma Leitura do Mundo", authors = "Afonso Cruz", status = ReadingStatus.READING, progressPercent = 15),
            Book(title = "Memorial do Convento", authors = "José Saramago", status = ReadingStatus.READ, rating = 5, dateRead = day("2026-10-24"), publisher = "Porto Editora", publishedYear = 1982, pageCount = 352, isbn = "9789720046857", description = "No século XVIII, Baltasar e Blimunda, a construção do convento de Mafra e o sonho da passarola.", tags = listOf("Nobel", "favourites", "clube de leitura")),
            Book(title = "Solaris", authors = "Stanisław Lem", status = ReadingStatus.READ, rating = 4, pageCount = 264, dateRead = day("2026-09-06"), publisher = "Antígona", tags = listOf("favourites"), lentTo = "Ana", lentOn = day("2026-10-28")),
            Book(title = "A Irmandade do Anel", authors = "J.R.R. Tolkien", status = ReadingStatus.READ, rating = 5, pageCount = 528, dateRead = day("2026-02-01"), series = "O Senhor dos Anéis", seriesNumber = "1", tags = listOf("favourites")),
            Book(title = "As Duas Torres", authors = "J.R.R. Tolkien", status = ReadingStatus.TO_READ, series = "O Senhor dos Anéis", seriesNumber = "2"),
            Book(title = "O Regresso do Rei", authors = "J.R.R. Tolkien", status = ReadingStatus.WISHLIST, series = "O Senhor dos Anéis", seriesNumber = "3"),
            Book(title = "O Castelo", authors = "Franz Kafka", status = ReadingStatus.READ, rating = 4, pageCount = 400, dateRead = day("2026-07-06"), publisher = "Relógio d'Água"),
            Book(title = "Stoner", authors = "John Williams", status = ReadingStatus.READ, rating = 5, pageCount = 320, dateRead = day("2026-04-12"), publisher = "D. Quixote"),
            Book(title = "Os Maias", authors = "Eça de Queirós", status = ReadingStatus.TO_READ, publisher = "Livros do Brasil"),
            Book(title = "Terra ou Lua", authors = "Jade Khoo", status = ReadingStatus.TO_READ, publisher = "ASA"),
            Book(title = "A Montanha Mágica", authors = "Thomas Mann", status = ReadingStatus.TO_READ, publisher = "D. Quixote"),
            Book(title = "Ensaio sobre a Cegueira", authors = "José Saramago", status = ReadingStatus.WISHLIST, publisher = "Porto Editora"),
        )
        repo.importJson(BackupSerializer.encode(books, 0))
        challenges.setGoal(2026, 25)
        repo.findByTitleAndAuthors("Memorial do Convento", "José Saramago")?.id ?: repo.findByIsbn("9789720046857")!!.id
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun shoot(name: String, dark: Boolean, ready: () -> Boolean, act: () -> Unit = {}, look: Look = Look.LIBRAVIO, then: () -> Unit = {}, content: @Composable () -> Unit) {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) {
                MyBooksTheme(look) { content() }
            }
        }
        act()
        // Robolectric's clock stands still while the test waits; move it on so delayed work on the main thread runs.
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); ready() }
        compose.waitForIdle()
        then()
        save("$name-${if (dark) "dark" else "light"}")
    }

    /** Home; in another [look] than Libravio, named after it (home-look-night-light.png). */
    private fun home(dark: Boolean, look: Look = Look.LIBRAVIO) {
        sampleLibrary()
        val pinned = PinnedTags(null).apply { setPinned("favourites", true) }
        val vm = HomeViewModel(repo, challenges, pinnedTags = pinned, today = { today })
        val name = if (look == Look.LIBRAVIO) "home" else "home-look-" + look.name.lowercase()
        shoot(name, dark, ready = { vm.state.value.loaded }, look = look) {
            HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {})
        }
    }

    /** Home before the first book: how to put some in. */
    private fun homeEmpty(dark: Boolean, look: Look) {
        val vm = HomeViewModel(repo, challenges, today = { today })
        shoot("home-empty-" + look.name.lowercase(), dark, ready = { vm.state.value.loaded }, look = look) {
            HomeScreen(vm, SnackbarHostState(), onOpenBook = {}, onOpenShelf = {}, onOpenSearch = {}, onOpenReadingActivity = {}, onAddManually = {}, onScan = {})
        }
    }

    private fun shelf(dark: Boolean) {
        sampleLibrary()
        val vm = LibraryViewModel(repo, null, ReadingStatus.READ)
        shoot("shelf-read", dark, ready = { vm.state.value.books.isNotEmpty() }) {
            LibraryScreen(vm, title = "Read", onOpenBook = {})
        }
    }

    private fun bookPage(dark: Boolean) {
        val id = sampleLibrary()
        val quotes = QuoteRepository(db.quoteDao())
        runBlocking {
            quotes.add(id, "Sem a vontade não se levanta nem um convento nem uma passarola.", 152)
            quotes.add(id, "Os olhos de Blimunda viam por dentro das pessoas.", 78)
        }
        // The book has an EPUB on the phone: Where it is offers Read, Replace and Remove, and nothing else does.
        val ebooks = EbookRepository(db.ebookDao(), db.bookmarkDao(), EbookFiles(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "ebooks"), repo)
        runBlocking { ebooks.add(id, EbookFormat.EPUB, "memorial-do-convento.epub", Buffer().write(ByteArray(1_234_567))) }
        val vm = BookDetailViewModel(repo, id, CoroutineScope(SupervisorJob() + Dispatchers.Default), quoteRepo = quotes, ebookRepo = ebooks)
        shoot("book", dark, ready = { vm.book.value != null && vm.quotes.value.size == 2 && vm.ebook.value != null && vm.isEbook.value == true }) {
            BookDetailScreen(vm, onBack = {}, onEdit = {}, onRead = {}, onAddEbookFile = {})
        }
        // The status Read, and the ebook's own Read now: no other, and no Ebook card.
        assertEquals(1, compose.onAllNodesWithText("Read").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("Read now").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("Ebook").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("Replace").fetchSemanticsNodes().size)
    }

    /** A book being read, in [look]: its header, and the day it was started. */
    private fun bookReading(dark: Boolean, look: Look) {
        val id = runBlocking {
            (repo.save(Book(title = "A Cidade e as Serras", authors = "Eça de Queirós", status = ReadingStatus.READING, pageCount = 240)) as SaveResult.Saved).id
                .also { repo.setProgressPages(it, 96) }
        }
        val vm = BookDetailViewModel(repo, id, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        shoot("book-reading-" + look.name.lowercase(), dark, ready = { vm.book.value?.dateStarted != null }, look = look) { BookDetailScreen(vm, onBack = {}, onEdit = {}) }
    }

    /** A book given up: Did not finish chosen, and where it stopped. */
    private fun stopped(dark: Boolean, look: Look) {
        val id = runBlocking {
            (repo.save(Book(title = "Ulisses", authors = "James Joyce", status = ReadingStatus.READING, pageCount = 736)) as SaveResult.Saved).id
                .also { repo.setProgressPages(it, 120); repo.setStatus(it, ReadingStatus.DID_NOT_FINISH) }
        }
        val vm = BookDetailViewModel(repo, id, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        shoot("book-stopped-" + look.name.lowercase(), dark, ready = { vm.book.value != null }, look = look) {
            BookDetailScreen(vm, onBack = {}, onEdit = {})
        }
    }

    /** A book without a cover: "Add a cover photo" offers the camera or the phone's photos. */
    private fun coverPhotoMenu(dark: Boolean) {
        sampleLibrary()
        val id = runBlocking { repo.findByTitleAndAuthors("Stoner", "John Williams")!!.id }
        val vm = BookDetailViewModel(repo, id, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val open = {
            compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.book.value != null }
            compose.onNodeWithText("Add a cover photo").performClick()
            Unit
        }
        shoot("cover-photo-menu", dark, ready = { compose.onAllNodesWithText("Choose from photos").fetchSemanticsNodes().isNotEmpty() }, act = open) {
            BookDetailScreen(vm, onBack = {}, onEdit = {}, onRead = {}, onAddEbookFile = {})
        }
    }

    /** The edit form: the cover with "Take photo" and "Choose photo" under it. */
    private fun editForm(dark: Boolean) {
        sampleLibrary()
        val id = runBlocking { repo.findByTitleAndAuthors("Stoner", "John Williams")!!.id }
        val vm = EditBookViewModel(repo, id, null)
        shoot("edit-form", dark, ready = { vm.state.value.form.title.isNotEmpty() }) {
            EditBookScreen(vm, isNew = false, onBack = {}, onSaved = {})
        }
    }

    /** Cancel on a form with a change in it: the question over the form. */
    private fun leaveQuestion(dark: Boolean, look: Look) {
        val vm = EditBookViewModel(repo, null, null)
        vm.update { it.copy(title = "Stoner", authors = "John Williams") }
        shoot(
            "leave-${look.name.lowercase()}", dark, look = look,
            ready = { compose.onAllNodesWithText("Leave without saving?").fetchSemanticsNodes().isNotEmpty() },
            act = { compose.onNodeWithText("Cancel").performClick() },
        ) { EditBookScreen(vm, isNew = true, onBack = {}, onSaved = {}) }
    }

    /** The home-screen widget at its default 4×3 size: five books being read (three covers and "+2") and the challenge. */
    private fun widgetShelf(dark: Boolean, widthDp: Int = 340, heightDp: Int = 230, name: String = "widget-shelf") {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        val books = listOf("Princípio, meio, fim" to 26, "Jalan Jalan" to 15, "O Banqueiro Anarquista" to 11, "O Desaparecido" to 40, "Stoner" to 70)
            .mapIndexed { i, (title, percent) -> Book(id = i + 1L, title = title, authors = "Autor", status = ReadingStatus.READING, progressPercent = percent) }
        val widget = com.mcosta.mybooks.widget.ReadingWidget.views(context, com.mcosta.mybooks.domain.ReadingSummary(books, com.mcosta.mybooks.domain.ChallengeProgress(2026, 25, 21)))
            .apply(context, android.widget.FrameLayout(context))
        val density = context.resources.displayMetrics.density
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        widget.measure(android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY))
        widget.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        widget.draw(android.graphics.Canvas(bitmap))
        File(out, "$name-${if (dark) "dark" else "light"}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** "Finished!" with its confetti mid-burst. */
    private fun celebration(dark: Boolean) {
        val book = Book(id = 1, title = "Memorial do Convento", authors = "José Saramago", status = ReadingStatus.READ, rating = 5)
        val celebration = com.mcosta.mybooks.ui.celebrate.Celebration(book, 2026, readThisYear = 22, challenge = null, pace = null)
        compose.mainClock.autoAdvance = false
        measureDialogs()
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) { MyBooksTheme { com.mcosta.mybooks.ui.celebrate.CelebrationDialog(celebration, onRate = {}, onSetGoal = {}, onFinish = {}) } }
        }
        compose.mainClock.advanceTimeBy(400)
        val bitmap = compose.onNode(androidx.compose.ui.test.isDialog()).captureToImage().asAndroidBitmap()
        File(out, "celebration-confetti-${if (dark) "dark" else "light"}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Free classics after a search: one downloaded (Read), one to download. */
    private fun classics(dark: Boolean) {
        sampleLibrary()
        val found = listOf(
            Classic(18220, "Os Maias: episodios da vida romantica", listOf("Eça de Queirós"), listOf("pt"), "https://g/18220.epub", null),
            Classic(27637, "A Cidade e as Serras", listOf("Eça de Queirós"), listOf("pt"), "https://g/27637.epub", null),
            Classic(1342, "Pride and Prejudice", listOf("Jane Austen"), listOf("en"), "https://g/1342.epub", null),
        )
        val source = object : ClassicsSource {
            override suspend fun search(query: String) = found
            override suspend fun download(classic: Classic, into: suspend (okio.Source) -> Unit) = into(Buffer().write(ByteArray(10)))
        }
        val ebooks = EbookRepository(db.ebookDao(), db.bookmarkDao(), EbookFiles(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "ebooks"), repo)
        val vm = ClassicsViewModel(source, EbookMatcher(repo), ebooks, repo)
        vm.search("queirós")
        vm.download(found[1])
        shoot("classics", dark, ready = { found[1].id in vm.state.value.downloaded }) {
            ClassicsScreen(vm, onOpenBook = {}, onRead = {})
        }
    }

    /** An Adobe-protected file: why it can't be read here, and adding the book without it. */
    private fun protectedFile(dark: Boolean) {
        sampleLibrary()
        val ebooks = EbookRepository(db.ebookDao(), db.bookmarkDao(), EbookFiles(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "ebooks"), repo)
        val file = IncomingFile(context.cacheDir.resolve("ticket.acsm").apply { writeText("x") }.path, "URLLink.acsm", 1)
        val inspection = Inspection.AdobeProtected(EbookMetadata("O Ano da Morte de Ricardo Reis", listOf("Saramago, José"), null, "pt"))
        val vm = AddEbookViewModel(file, { inspection }, EbookMatcher(repo), ebooks, repo, FileSystem.SYSTEM)
        shoot("protected", dark, ready = { vm.state.value is AddEbookState.AdobeProtected }) {
            AddEbookScreen(vm, onBack = {}, onDone = { _, _ -> })
        }
    }

    /** The year in review card. */
    private fun yearReview(dark: Boolean, look: Look = Look.LIBRAVIO) {
        sampleLibrary()
        val vm = YearReviewViewModel(repo, challenges, 2026)
        // Loaded before the page is drawn: in a test it can arrive on another thread in the middle of that, and the bar then misses it.
        val loading = CoroutineScope(Dispatchers.Default).launch { vm.review.first { it != null } }
        while (!loading.isCompleted) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
        shoot(named("year-review", look), dark, ready = { compose.onAllNodesWithContentDescription("Share as a picture").fetchSemanticsNodes().isNotEmpty() }, look = look) {
            YearReviewScreen(vm, onOpenBook = {})
        }
    }

    /** A picture's name: the screen's own in Libravio, with the look behind it in the others. */
    private fun named(screen: String, look: Look) = if (look == Look.LIBRAVIO) screen else "$screen-look-" + look.name.lowercase()

    /** Settings, with the list of looks and the one in use marked. */
    private fun settings(dark: Boolean, look: Look) {
        val prefs = object : com.mcosta.mybooks.data.Preferences {
            val values = mutableMapOf("appearance.look" to look.name)
            override fun get(key: String) = values[key]
            override fun set(key: String, value: String) { values[key] = value }
        }
        val vm = com.mcosta.mybooks.ui.settings.SettingsViewModel(
            repo, services.documents, appearance = com.mcosta.mybooks.data.Appearance(prefs, usedBefore = { true }),
        )
        shoot(named("settings", look), dark, ready = { true }, look = look) { com.mcosta.mybooks.ui.settings.SettingsScreen(vm) }
    }

    /** Scan several, after a few barcodes: added, already in the library, unknown. */
    private fun batchScan(dark: Boolean) {
        sampleLibrary()
        val finder = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = when (isbn) {
                "9789722036504" -> LookupResult.Found(Book(title = "A Cidade e as Serras", authors = "Eça de Queirós", publisher = "Porto Editora"))
                "9780441013593" -> LookupResult.Found(Book(title = "Dune", authors = "Frank Herbert"))
                else -> LookupResult.NotFound
            }
        })
        val vm = BatchScanViewModel(finder)
        vm.scanned("9780441013593")
        vm.scanned("9789720046857")       // Memorial do Convento: already in the library
        vm.scanned("9789720000004")
        vm.scanned("9789722036504")
        shoot("scan-several", dark, ready = { vm.state.value.items.none { it.result == ScanResult.Looking } }) {
            BatchScanScreen(vm, onAddManually = {}, onOpenBook = {})
        }
    }

    /** A pile of read books with one choice, under the live camera: added, in the library, unknown, and one still waiting. */
    private fun scanPile(dark: Boolean, look: Look = Look.LIBRAVIO) {
        sampleLibrary()
        val finder = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = when (isbn) {
                "9789722036504" -> LookupResult.Found(Book(title = "A Cidade e as Serras", authors = "Eça de Queirós"))
                "9780141439587" -> LookupResult.Found(Book(title = "Emma", authors = "Jane Austen"))
                "9786073160315" -> LookupResult.Found(Book(title = "Pedro Páramo", authors = "Juan Rulfo"))
                else -> LookupResult.NotFound
            }
        })
        val vm = BatchScanViewModel(finder)
        fun settled() = vm.state.value.items.none { it.result == ScanResult.Looking }
        val live = PlatformServices(
            services.scanner, services.camera, services.shrinker, services.documents,
            liveScanner = object : com.mcosta.mybooks.platform.LiveScanner {
                @Composable
                override fun Camera(
                    modifier: Modifier, frame: com.mcosta.mybooks.platform.ScanFrame, onRead: (com.mcosta.mybooks.platform.CameraRead) -> Unit,
                    onUnavailable: (String) -> Unit, onReady: (com.mcosta.mybooks.platform.CameraHandle?) -> Unit,
                ) = Box(modifier.background(androidx.compose.ui.graphics.Color.Black))
            },
        )
        vm.scanned("9789722036504")
        shoot(
            named("scan-pile", look), dark, look = look, ready = ::settled,
            then = {
                vm.setPile(ReadingStatus.READ)
                for (isbn in listOf("9789720000002", "9789720046857", "9786073160315", "9780141439587")) vm.scanned(isbn)
                compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); settled() }
                compose.waitForIdle()
            },
        ) {
            CompositionLocalProvider(LocalPlatformServices provides live) { BatchScanScreen(vm, onAddManually = {}, onOpenBook = {}) }
        }
    }

    /** The details of a new book a scan found, opened from its row, with the choices under them. */
    private fun scanDetails(dark: Boolean, look: Look = Look.LIBRAVIO) {
        sampleLibrary()
        val finder = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.Found(
                Book(
                    title = "A Cidade e as Serras", authors = "Eça de Queirós", publisher = "Porto Editora", publishedYear = 2015, pageCount = 256, edition = "3.ª ed.",
                    description = "Jacinto, rico e aborrecido em Paris entre máquinas e bibliotecas, volta às serras de Tormes e encontra aí a vida simples que lhe faltava.",
                ),
            )
        })
        val vm = BatchScanViewModel(finder)
        vm.scanned("9789722036504")
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalPlatformServices provides services,
            ) { MyBooksTheme(look) { BatchScanScreen(vm, onAddManually = {}, onOpenBook = {}) } }
        }
        fun waitFor(text: String) = compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        waitFor("A Cidade e as Serras")
        // On its title: the middle of the row is one of its buttons.
        compose.onNodeWithText("A Cidade e as Serras").performTouchInput { click(topCenter + Offset(0f, 40f)) }
        waitFor("Porto Editora")
        compose.waitForIdle()
        val bitmap = compose.onNode(androidx.compose.ui.test.isDialog()).captureToImage().asAndroidBitmap()
        val name = "scan-details-look-" + look.name.lowercase().replace('_', '-') + if (dark) "-dark" else ""
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A book in a series, with the series card. */
    private fun seriesBook(dark: Boolean) {
        sampleLibrary()
        val id = runBlocking { repo.findByTitleAndAuthors("As Duas Torres", "J.R.R. Tolkien")!!.id }
        val vm = BookDetailViewModel(repo, id, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        shoot("book-series", dark, ready = { vm.book.value != null && vm.seriesBooks.value.size == 3 }) {
            BookDetailScreen(vm, onBack = {}, onEdit = {})
        }
    }

    /** A tag's books, across the shelves, with the pin. */
    private fun tag(dark: Boolean) {
        sampleLibrary()
        val vm = LibraryViewModel(repo, filter = BookFilter.Tag("favourites"), pinnedTags = PinnedTags(null))
        shoot("tag", dark, ready = { vm.state.value.books.size == 3 }) {
            LibraryScreen(vm, title = "favourites", onOpenBook = {})
        }
    }

    private fun readingActivity(dark: Boolean) {
        sampleLibrary()
        val vm = ReadingActivityViewModel(repo, challenges, today = { today })
        shoot("reading-activity", dark, ready = { vm.state.value.loaded }) {
            ReadingActivityScreen(vm, onOpenBook = {}, onOpenYear = {})
        }
    }

    /** Loads a clip before going on, so that the picture taken is always the same frame. */
    @Composable
    private fun ClipsAtOnce(content: @Composable () -> Unit) {
        val load = LocalOwlClips.current
        CompositionLocalProvider(LocalOwlClips provides { path -> runBlocking { load(path) } }, content = content)
    }

    /** A completed challenge, for a year or with [dates]: the owl beside "Challenge complete!", still or in its hop. */
    private fun challengeDone(dark: Boolean, look: Look = Look.LIBRAVIO, dates: Boolean = false, hopping: Boolean = false) {
        sampleLibrary()
        val values = mutableMapOf<String, String>()
        val prefs = object : com.mcosta.mybooks.data.Preferences {
            override fun get(key: String) = values[key]
            override fun set(key: String, value: String) { values[key] = value }
        }
        val dated = com.mcosta.mybooks.challenges.DatedChallenges(prefs, { values.keys }, {})
        runBlocking {
            dated.save(com.mcosta.mybooks.domain.DatedChallenge("a", "Autumn", 1, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-30")))
            challenges.setGoal(2026, 5)
        }
        val focus = if (dates) com.mcosta.mybooks.ui.activity.ActivityFocus.Dated("a") else null
        val vm = ReadingActivityViewModel(repo, challenges, today = { today }, dated = dated, focus = focus)
        val name = "challenge-done" + (if (dates) "-dates" else "") + (if (hopping) "-hopping" else "") + if (look == Look.LIBRAVIO) "" else "-look-" + look.name.lowercase().replace('_', '-')
        shoot(name, dark, ready = { compose.onAllNodesWithTag(OWL_DONE_TAG).fetchSemanticsNodes().isNotEmpty() }, look = look, then = {
            compose.mainClock.autoAdvance = false
            // The hop starts 400 ms after the owl appears; at 720 it is in the air.
            compose.mainClock.advanceTimeBy(if (hopping) 720 else 2_000)
        }) {
            ClipsAtOnce { ReadingActivityScreen(vm, onOpenBook = {}, onOpenYear = {}) }
        }
    }

    /** The empty shelf's owl turning its page. */
    private fun pageTurning() {
        compose.mainClock.autoAdvance = false
        compose.setContent { ClipsAtOnce { MyBooksTheme(Look.LIBRAVIO) { Box(Modifier.background(MaterialTheme.colorScheme.background).padding(24.dp)) { OwlMascot() } } } }
        compose.mainClock.advanceTimeBy(200)
        save("owl-page-turning")
    }

    /** The opening on Christmas Day, a second in: the owl looks aside. */
    private fun openingTurn() {
        compose.mainClock.autoAdvance = false
        compose.setContent { ClipsAtOnce { MyBooksTheme(Look.LIBRAVIO) { LaunchIntro(reduceMotion = false, occasion = Occasion.CHRISTMAS) {} } } }
        compose.mainClock.advanceTimeBy(1_000)
        save("opening-turn")
    }

    private fun save(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The Challenges page with its archive open: last year's goal and a finished summer challenge. */
    private fun challengesArchive(dark: Boolean, look: Look) {
        sampleLibrary()
        val values = mutableMapOf<String, String>()
        val prefs = object : com.mcosta.mybooks.data.Preferences {
            override fun get(key: String) = values[key]
            override fun set(key: String, value: String) { values[key] = value }
        }
        val dated = com.mcosta.mybooks.challenges.DatedChallenges(prefs, { values.keys }, {})
        runBlocking {
            dated.save(com.mcosta.mybooks.domain.DatedChallenge("s", "Summer", 6, LocalDate.parse("2026-06-01"), LocalDate.parse("2026-09-30")))
            challenges.setGoal(2025, 20)
        }
        val vm = ReadingActivityViewModel(repo, challenges, today = { today }, dated = dated)
        val name = "challenges-archive" + if (look == Look.LIBRAVIO) "" else "-look-" + look.name.lowercase().replace('_', '-')
        shoot(name, dark, ready = { vm.state.value.loaded }, look = look, act = {
            compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); vm.state.value.loaded }
            val list = compose.onAllNodes(hasScrollAction()).onFirst()
            list.performScrollToNode(hasText("Archived (2)"))
            compose.onNodeWithText("Archived (2)").performClick()
            list.performScrollToNode(hasText("2025", substring = true))
        }) {
            ReadingActivityScreen(vm, onOpenBook = {}, onOpenYear = {})
        }
    }

    // Home and the book page are drawn tall, to show their lower sections.

    /** Search for "saramago": the library's two books, then New in Portugal and public sources, one already owned. */
    private fun searchEverywhere(dark: Boolean) {
        sampleLibrary()
        val vm = LibraryViewModel(repo, null, null)
        val lucidez = ReleaseBook("b1", "9789722116959", "Ensaio sobre a Lucidez", listOf("José Saramago"), publisher = "Porto Editora")
        val cegueira = ReleaseBook("b2", "9789722036504", "Ensaio sobre a Cegueira", listOf("José Saramago"), publisher = "Porto Editora")
        val outside = OutsideSearchViewModel(
            releases = { AllMonths(listOf(MonthBooks("2026-11", true, listOf(lucidez, cegueira))), emptyList(), null) },
            online = {
                listOf(
                    AuthorBook("Ensaio sobre a Lucidez", "José Saramago", 2004, "Caminho", "9789722116959", null, null, null),
                    AuthorBook("Seeing", "José Saramago", 2006, "Harvill Secker", "9781843432470", null, null, null),
                )
            },
            library = repo.observeBooks(null, ""),
        )
        shoot(
            "search-everywhere", dark,
            ready = { outside.state.value.online is Section.Results && outside.state.value.releases is Section.Results && outside.state.value.library != null },
            act = { compose.onNodeWithText("Search title, author or ISBN").performTextInput("saramago") },
        ) {
            LibraryScreen(vm, title = "Search", onOpenBook = {}, outside = outside)
        }
        for (text in listOf("In your library (2)", "New books in Portugal", "Public sources", "✓ In your library")) compose.onNodeWithText(text).assertExists()
    }

    /** Swipes the book header (the horizontal pager) [times] panels to the left, once it is on screen. */
    private fun swipeHeader(times: Int) {
        val pager = androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange)
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); compose.onAllNodes(pager).fetchSemanticsNodes().isNotEmpty() }
        repeat(times) {
            compose.onAllNodes(pager)[0].performTouchInput { swipeLeft() }
            compose.waitForIdle()
        }
    }

    /** A New in Portugal book with the header swiped to the author: their biography and the library's books by them. */
    private fun releaseBookAuthor(dark: Boolean) {
        sampleLibrary()
        val dir = context.filesDir.toOkioPath() / "releases-shot"
        FileSystem.SYSTEM.createDirectories(dir)
        FileSystem.SYSTEM.write(dir / "2026-11.json") {
            writeUtf8("""{"version":1,"month":"2026-11","updated":"2026-11-03T03:00:00Z","books":[{"id":"7","isbn":"9789722116959","title":"Ensaio sobre a Lucidez","authors":["José Saramago"],"translators":[],"publisher":"Porto Editora","place":"Porto","year":2026,"genre":"novel"}]}""")
        }
        FileSystem.SYSTEM.write(dir / "2026-11.at") { writeUtf8("1") }
        val http = io.ktor.client.HttpClient(io.ktor.client.engine.mock.MockEngine { respondError(io.ktor.http.HttpStatusCode.NotFound) })
        val releases = com.mcosta.mybooks.data.releases.ReleasesRepository(com.mcosta.mybooks.data.releases.ReleasesClient(http), FileSystem.SYSTEM, dir)
        val bio = com.mcosta.mybooks.data.authors.AuthorInfo(
            "José Saramago", "escritor português, Nobel da Literatura de 1998 (1922-2010)",
            "José de Sousa Saramago foi um escritor, argumentista, teatrólogo, ensaísta, jornalista, dramaturgo, contista, romancista e poeta português.",
            null, "https://pt.wikipedia.org/wiki/Jos%C3%A9_Saramago",
        )
        val vm = com.mcosta.mybooks.ui.releases.ReleaseBookViewModel(releases, repo, "2026-11", "7", authors = { bio })
        shoot("release-book-author", dark, ready = { vm.author.value?.loading == false }, act = { swipeHeader(2) }) {
            com.mcosta.mybooks.ui.releases.ReleaseBookScreen(vm)
        }
        for (text in listOf("Memorial do Convento", "Where to buy")) compose.onNodeWithText(text, substring = true).assertExists()
    }

    /** A catalogue book (from Search's public sources) with the header swiped to its details. */
    private fun catalogBookDetails(dark: Boolean) {
        sampleLibrary()
        val book = AuthorBook("Ensaio sobre a Lucidez", "José Saramago", 2004, "Caminho", "9789722116959", null, "Num país sem nome, a maioria dos eleitores vota em branco.", 336)
        val vm = com.mcosta.mybooks.ui.detail.CatalogBookViewModel(repo, book, authors = { null })
        shoot("catalog-book-details", dark, ready = { vm.state.value.loaded }, act = { swipeHeader(1) }) {
            com.mcosta.mybooks.ui.detail.CatalogBookScreen(vm, onOpenBook = {})
        }
        for (text in listOf("Publisher", "Caminho", "Pages", "336")) compose.onNodeWithText(text).assertExists()
    }

    /** Community: friends reading, a progress card with pages, a review of a book already read, a group of five. */
    private fun community(dark: Boolean, look: Look = Look.LIBRAVIO) {
        val ana = Person("a", "ana", "Ana Silva", null)
        val rui = Person("r", "rui", "Rui Costa", null)
        val marta = Person("m", "marta", "Marta Lopes", null)
        val now = kotlin.time.Clock.System.now()
        val reliquia = FeedBook(
            "s1", "9789722036504", "A Relíquia", "Eça de Queirós", null,
            blurb = "Teodorico Raposo viaja à Terra Santa para agradar à tia beata e herdar a sua fortuna.", pages = 344, currentPage = 182,
        )
        val memorial = FeedBook("s2", "9789720046857", "Memorial do Convento", "José Saramago", null,
            blurb = "Baltasar e Blimunda, a passarola do padre Bartolomeu e a construção do convento de Mafra.", pages = 464)
        fun entry(id: Long, who: Person, kind: ActivityKind, book: FeedBook, minutes: Long, rating: Int? = null, progress: Int? = null, review: String? = null) =
            FeedEntry(id, who, kind, rating, progress, now - minutes.minutes, book, review, likeCount = if (id == 10L) 2 else 0, likedByMe = false)
        val added = listOf("Os Maias", "Ensaio sobre a Cegueira", "Livro do Desassossego", "A Cidade e as Serras", "Jalan Jalan")
            .mapIndexed { i, t -> entry(20L - i, marta, ActivityKind.WANT_TO_READ, FeedBook("g$i", null, t, "Vários", null), 300L + i) }
        val state = ActivityState(
            signedIn = true, myId = "me",
            entries = listOf(entry(10, ana, ActivityKind.PROGRESS, reliquia, 120, progress = 53)) + added +
                entry(5, rui, ActivityKind.REVIEWED, memorial, 600, rating = 4, review = "Blimunda é das personagens mais bonitas que já li. A passarola, o convento, tudo."),
            reading = listOf(
                FriendReading(ana, reliquia, 53, now),
                FriendReading(rui, FeedBook("r2", null, "O Desaparecido", "Franz Kafka", null), 26, now),
                FriendReading(marta, FeedBook("r3", null, "Jalan Jalan", "Afonso Cruz", null), 15, now),
            ),
            shelves = mapOf("s2" to ReadingStatus.READ),
        )
        shoot(if (look == Look.LIBRAVIO) "community" else "community-${look.name.lowercase()}", dark, ready = { true }, look = look) { androidx.compose.material3.Surface { CommunityFeed(state, FeedCallbacks()) } }
        for (text in listOf("Friends are reading", "✓ In your library · Read", "added 5 books to To read")) {
            compose.onNodeWithText(text, substring = true).assertExists()
        }
        compose.onNodeWithText("To read").assertExists()
        compose.onNodeWithText("is on page 182 of 344", substring = true).assertExists()
        compose.onNodeWithContentDescription("More for this book").assertExists()
        compose.onNodeWithContentDescription("Rated 4 out of 5").assertExists()
    }

    /** A book page's "Friends who have this book". */
    private fun friendsWithBook(dark: Boolean) {
        val friends = listOf(
            com.mcosta.mybooks.social.model.FriendWithBook(Person("a", "ana", "Ana Silva", null), ReadingStatus.READ, 5, 100, "Uma sátira deliciosa, e o Raposão é inesquecível."),
            com.mcosta.mybooks.social.model.FriendWithBook(Person("r", "rui", "Rui Costa", null), ReadingStatus.READING, null, 40, ""),
            com.mcosta.mybooks.social.model.FriendWithBook(Person("m", "marta", "Marta Lopes", null), ReadingStatus.TO_READ, null, null, ""),
        )
        shoot("friends-with-book", dark, ready = { true }) {
            androidx.compose.material3.Surface { com.mcosta.mybooks.ui.detail.FriendsWithBookSection(friends, onPerson = {}) }
        }
        for (text in listOf("Ana Silva read it", "is reading it · 40%", "wants to read it")) compose.onNodeWithText(text, substring = true).assertExists()
    }

    /** Settings → Account's sync line: synced; offline with changes waiting, covers full and changes set aside; failed. */
    private fun accountSync(dark: Boolean) {
        val now = 1_000_000_000L
        shoot("account-sync", dark, ready = { true }) {
            androidx.compose.material3.Surface {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp),
                ) {
                    SyncStatusSection(SyncInfo(SyncStatus.Synced(now - 10_000)), now, onRetry = {})
                    SyncStatusSection(SyncInfo(SyncStatus.Offline(3), coversFull = true, setAside = 2), now, onRetry = {})
                    SyncStatusSection(SyncInfo(SyncStatus.Failed(3)), now, onRetry = {})
                }
            }
        }
        for (text in listOf("Synced just now", "Offline · 3 changes waiting", "Cover photos not syncing: storage full", "2 changes couldn't be synced", "Retry")) {
            compose.onNodeWithText(text).assertExists()
        }
    }

    /** The first sign-in on a phone that already has books. */
    private fun accountCombining(dark: Boolean) {
        shoot("account-combining", dark, ready = { true }) {
            androidx.compose.material3.Surface {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(16.dp)) {
                    SyncStatusSection(SyncInfo(SyncStatus.Syncing, merging = 120 to 340), 0L, onRetry = {})
                }
            }
        }
        compose.onNodeWithText("Combining your libraries… 120 of 340").assertExists()
    }

    /** Signing out while the library syncs; [check]: what "Remove" would lose. */
    private fun signOutDialog(dark: Boolean, check: SignOutCheck = SignOutCheck(), name: String = "sign-out-dialog") {
        // Over a dimmed screen, as the dialog shows (Robolectric can't draw the dialog's own window).
        shoot(name, dark, ready = { true }) {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f)).padding(40.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                KeepLibraryCard(check, onKeep = {}, onRemove = {}, startRemoving = check != SignOutCheck())
            }
        }
        for (text in listOf("Sign out?", "Cancel")) compose.onNodeWithText(text).assertExists()
    }

    /** Quotes: every quote, newest first, on its book's cloth (for the store listing). */
    private fun quotes(dark: Boolean, look: Look = Look.LIBRAVIO) {
        sampleLibrary()
        val quotes = QuoteRepository(db.quoteDao(), clock = { 0L })
        runBlocking {
            val samples = listOf(
                Triple("Stoner", "John Williams", "He had come to the university a stranger, and he would leave it a stranger, but it had been his home."),
                Triple("Memorial do Convento", "José Saramago", "Dentro de nós há uma coisa que não tem nome, essa coisa é o que somos."),
                Triple("Solaris", "Stanisław Lem", "We don't want to conquer the cosmos, we simply want to extend the boundaries of Earth to the frontiers of the cosmos."),
                Triple("O Castelo", "Franz Kafka", "Era já tarde da noite quando K. chegou."),
            )
            for ((i, sample) in samples.withIndex()) {
                val id = repo.observeBooks(null, "").first().first { it.title == sample.first }.id
                QuoteRepository(db.quoteDao(), clock = { 1_000L * (samples.size - i) }).add(id, sample.third, if (i % 2 == 0) 12 + i * 40 else null)
            }
        }
        val vm = com.mcosta.mybooks.ui.quotes.QuotesViewModel(quotes, repo)
        shoot(named("quotes", look), dark, ready = { vm.state.value != null }, look = look) {
            com.mcosta.mybooks.ui.quotes.QuotesScreen(vm, onOpenBook = {})
        }
        compose.onNodeWithText("Quotes · 4").assertExists()
    }

    /** A bookcase with books on its shelves (for the store listing). */
    private fun bookcase(dark: Boolean) {
        sampleLibrary()
        val values = mutableMapOf<String, String>()
        val prefs = object : com.mcosta.mybooks.data.Preferences {
            override fun get(key: String) = values[key]
            override fun set(key: String, value: String) {
                values[key] = value
            }
        }
        val store = com.mcosta.mybooks.physical.BookcaseStore(prefs, { values.keys.toList() }, {})
        val placed = BookRepository(db.bookDao(), object : BookLookupService {
            override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
        }, bookcases = store)
        val case = com.mcosta.mybooks.physical.Bookcase(
            "w", "By the window", "Living room",
            listOf(
                com.mcosta.mybooks.physical.BookcaseColumn("c1", listOf("s1", "s2", "s3", "s4", "s5")),
                com.mcosta.mybooks.physical.BookcaseColumn("c2", listOf("s6", "s7", "s8", "s9", "s10")),
            ),
        )
        runBlocking {
            store.save(case)
            // More books than the sample library has, so the shelves look lived in.
            val more = listOf(
                "A Cidade e as Serras" to "Eça de Queirós", "O Primo Basílio" to "Eça de Queirós", "Mensagem" to "Fernando Pessoa",
                "Livro do Desassossego" to "Fernando Pessoa", "Os Lusíadas" to "Luís de Camões", "Levantado do Chão" to "José Saramago",
                "A Jangada de Pedra" to "José Saramago", "Sinais de Fogo" to "Jorge de Sena", "Nome de Guerra" to "Almada Negreiros",
                "Aparição" to "Vergílio Ferreira", "Finisterra" to "Carlos de Oliveira", "Para Sempre" to "Vergílio Ferreira",
                "Dune" to "Frank Herbert", "Fundação" to "Isaac Asimov", "Neuromante" to "William Gibson", "O Hobbit" to "J.R.R. Tolkien",
                "Anna Karénina" to "Lev Tolstói", "Guerra e Paz" to "Lev Tolstói", "Crime e Castigo" to "Fiódor Dostoiévski",
                "O Idiota" to "Fiódor Dostoiévski", "Ulisses" to "James Joyce", "Mrs Dalloway" to "Virginia Woolf",
            )
            for ((title, author) in more) placed.save(Book(title = title, authors = author, status = ReadingStatus.READ))
            val extra = more.map { it.first }
            val shelves = mapOf(
                "s1" to listOf("Memorial do Convento", "Ensaio sobre a Cegueira", "Os Maias"),
                "s2" to listOf("A Irmandade do Anel", "As Duas Torres", "O Regresso do Rei"),
                "s3" to listOf("Solaris", "Stoner"),
                "s4" to listOf("O Castelo", "A Montanha Mágica"),
            ).mapValues { (shelf, titles) ->
                titles + when (shelf) {
                    "s1" -> extra.subList(0, 3)
                    "s2" -> extra.subList(3, 5)
                    "s3" -> extra.subList(5, 7)
                    "s4" -> extra.subList(7, 9)
                    else -> emptyList()
                }
            } + mapOf(
                "s5" to extra.subList(9, 12), "s6" to extra.subList(12, 14), "s7" to extra.subList(14, 16),
                "s8" to extra.subList(16, 18), "s9" to extra.subList(18, 20), "s10" to extra.subList(20, 22),
            )
            for ((shelf, titles) in shelves) for (title in titles) {
                val book = placed.observeBooks(null, "").first().first { it.title == title }
                placed.placeAtEnd(book.id, shelf)
            }
        }
        val vm = com.mcosta.mybooks.ui.physical.PhysicalLibraryViewModel(placed, store)
        shoot("bookcase", dark, ready = { vm.state.value.books.size >= 30 }) {
            com.mcosta.mybooks.ui.physical.BookcaseScreen(vm, "w", onBack = {}, onEdit = {}, onOpenShelf = {})
        }
        compose.onNodeWithText("By the window", substring = true).assertExists()
    }

    /** New in Portugal: a month's genres (for the store listing). */
    private fun releasesMonth(dark: Boolean, name: String = "releases-month") {
        val index = """{"months":[{"month":"2026-11","complete":true,"total":1184,"genres":{"novel":312,"crime":64,"fantasy":41,"poetry":96,"children":148,"history":87,"biography":52,"essays":73,"scifi":19,"science":66}}]}"""
        val month = """{"version":1,"month":"2026-11","books":[{"id":"7","isbn":"9789722116959","title":"Ensaio sobre a Lucidez","authors":["José Saramago"],"translators":[],"publisher":"Porto Editora","place":"Porto","year":2026,"genre":"novel"}]}"""
        val http = io.ktor.client.HttpClient(io.ktor.client.engine.mock.MockEngine { request ->
            val path = request.url.encodedPath
            val body = when {
                path.endsWith("index.json") -> index
                path.endsWith("2026-11.json") -> month
                else -> null
            }
            if (body == null) respondError(io.ktor.http.HttpStatusCode.NotFound)
            else respond(body, io.ktor.http.HttpStatusCode.OK, io.ktor.http.headersOf(io.ktor.http.HttpHeaders.ContentType, "application/json"))
        })
        val dir = context.filesDir.toOkioPath() / "releases-month-shot"
        val releases = com.mcosta.mybooks.data.releases.ReleasesRepository(com.mcosta.mybooks.data.releases.ReleasesClient(http), FileSystem.SYSTEM, dir)
        val vm = com.mcosta.mybooks.ui.releases.ReleasesViewModel(releases)
        shoot(name, dark, ready = { compose.onAllNodesWithText("Novel", substring = true).fetchSemanticsNodes().isNotEmpty() }) {
            val me: @Composable () -> Unit = {
                androidx.compose.material3.IconButton(onClick = {}) { com.mcosta.mybooks.ui.social.PersonAvatar(null, size = 32.dp) }
            }
            CompositionLocalProvider(com.mcosta.mybooks.ui.social.LocalMeButton provides me) {
                com.mcosta.mybooks.ui.releases.ReleasesScreen(vm, onOpenGenre = { _, _ -> }, onOpenName = { _, _, _ -> }, onSearch = {})
            }
        }
    }

    /** Signing out with changes the last sync couldn't send: "Remove" says what it loses. */
    private fun signOutDialogPending(dark: Boolean) {
        signOutDialog(dark, SignOutCheck(waiting = 3, unconfirmed = true), "sign-out-dialog-pending")
        compose.onNodeWithText("3 changes haven't reached your account yet. Removing now loses them.").assertExists()
        compose.onNodeWithText("Remove anyway and sign out").assertExists()
    }

    /** Signing out with ebook files on the phone (they never sync). */
    private fun signOutDialogEbooks(dark: Boolean) {
        signOutDialog(dark, SignOutCheck(ebookFiles = true), "sign-out-dialog-ebooks")
        compose.onNodeWithText("Ebook files are only on this phone and will be deleted.").assertExists()
        compose.onNodeWithText("Remove and sign out").assertExists()
    }

    /** A book whose ebook was added on another device: its record synced, its file didn't. */
    private fun ebookElsewhere(dark: Boolean) {
        val id = sampleLibrary()
        runBlocking { db.ebookDao().upsert(com.mcosta.mybooks.data.db.EbookEntity(id, EbookFormat.EPUB, "memorial-do-convento.epub", 1_234_567, day("2026-10-02"))) }
        val ebooks = EbookRepository(db.ebookDao(), db.bookmarkDao(), EbookFiles(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "ebooks"), repo)
        val vm = BookDetailViewModel(repo, id, CoroutineScope(SupervisorJob() + Dispatchers.Default), ebookRepo = ebooks)
        shoot("ebook-elsewhere", dark, ready = { vm.book.value != null && vm.ebook.value != null && vm.isEbook.value == true }) {
            BookDetailScreen(vm, onBack = {}, onEdit = {}, onRead = {}, onAddEbookFile = {}, ebookElsewhere = true)
        }
        compose.onNodeWithText("Ebook on another device").assertExists()
    }

    @Test fun coverPhotoMenuLight() = coverPhotoMenu(dark = false)
    @Test fun widgetShelfLight() = widgetShelf(dark = false)
    @Test fun celebrationConfettiLight() = celebration(dark = false)
    @Test fun widgetShelfDark() = widgetShelf(dark = true)
    /** A wide home screen (4 cells on a big phone): the covers are narrower than their spots. */
    @Test fun widgetShelfWideLight() = widgetShelf(dark = false, widthDp = 400, heightDp = 200, name = "widget-shelf-wide")
    @Test fun editFormLight() = editForm(dark = false)
    @Test fun editFormDark() = editForm(dark = true)
    @Test fun coverPhotoMenuDark() = coverPhotoMenu(dark = true)
    @Test fun accountSyncLight() = accountSync(dark = false)
    @Test fun accountCombiningDark() = accountCombining(dark = true)
    @Test fun signOutDialogLight() {
        signOutDialog(dark = false)
        compose.onNodeWithText("Sign out").assertExists()
    }
    @Test fun signOutDialogPendingLight() = signOutDialogPending(dark = false)
    @Test fun signOutDialogPendingDark() = signOutDialogPending(dark = true)
    @Test fun signOutDialogEbooksLight() = signOutDialogEbooks(dark = false)
    @Config(qualifiers = TALL) @Test fun ebookElsewhereLight() = ebookElsewhere(dark = false)

    @Config(qualifiers = TALL) @Test fun quotesLight() = quotes(dark = false)
    @Config(qualifiers = TALL) @Test fun bookcaseLight() = bookcase(dark = false)
    @Config(qualifiers = TALL) @Test fun releasesMonthLight() = releasesMonth(dark = false)
    /** Signing in, as the webapp's page (no quote). */
    private fun signIn(dark: Boolean) {
        val social = TestSocial()
        val vm = SignInViewModel(social.services.auth, social.services.profiles)
        shoot("sign-in", dark, ready = { compose.onAllNodesWithText("Send code").fetchSemanticsNodes().isNotEmpty() }) {
            SignInScreen(vm, onBack = null, onDone = {})
        }
    }

    /** The owls: the opening on Christmas Day, an empty shelf and no quotes, one above the other. */
    private fun owls(dark: Boolean, look: Look) {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        val shelf = LibraryViewModel(repo, null, ReadingStatus.READ)
        val quotes = com.mcosta.mybooks.ui.quotes.QuotesViewModel(QuoteRepository(db.quoteDao(), clock = { 0L }), repo)
        val opening = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalPlatformServices provides services) {
                MyBooksTheme(look) {
                    Column {
                        Box(Modifier.weight(1f)) {
                            if (opening.value) LaunchIntro(reduceMotion = false, occasion = Occasion.CHRISTMAS) {}
                        }
                        Box(Modifier.weight(1f)) { LibraryScreen(shelf, title = "Read", onOpenBook = {}) }
                        Box(Modifier.weight(1f)) { com.mcosta.mybooks.ui.quotes.QuotesScreen(quotes, onOpenBook = {}) }
                    }
                }
            }
        }
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.onAllNodesWithTag(OWL_MASCOT_TAG).fetchSemanticsNodes().size == 2
        }
        // The opening fades by itself, so stop the clock while it shows.
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { opening.value = true }
        // With the clock stopped, the change must be announced by hand.
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(1_800)
        compose.onNodeWithTag(LAUNCH_INTRO_TAG).assertExists()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "owls-${look.name.lowercase()}-${if (dark) "dark" else "light"}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Config(qualifiers = TALL) @Test fun owlsLibravio() = owls(dark = false, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun owlsLibravioDark() = owls(dark = true, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun owlsReadingRoom() = owls(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun owlsClassic() = owls(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun owlsClassicDark() = owls(dark = false, look = Look.CLASSIC_DARK)
    @Config(qualifiers = TALL) @Test fun owlsCardCatalogue() = owls(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun owlsInk() = owls(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun owlsPaperback() = owls(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun owlsAzulejo() = owls(dark = false, look = Look.AZULEJO)
    @Config(qualifiers = TALL) @Test fun signInLight() = signIn(dark = false)
    @Config(qualifiers = TALL) @Test fun signInDark() = signIn(dark = true)
    @Config(qualifiers = TALL) @Test fun homeLight() = home(dark = false)
    @Config(qualifiers = TALL) @Test fun homeDark() = home(dark = true)
    @Config(qualifiers = TALL) @Test fun homeReadingRoom() = home(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun homeClassic() = home(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun homeClassicDark() = home(dark = false, look = Look.CLASSIC_DARK)
    @Config(qualifiers = TALL) @Test fun homeCardCatalogue() = home(dark = true, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun homeInk() = home(dark = true, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun homePaperback() = home(dark = true, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun homeAzulejo() = home(dark = true, look = Look.AZULEJO)
    @Config(qualifiers = TALL) @Test fun readingLibravio() = bookReading(dark = false, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun readingLibravioDark() = bookReading(dark = true, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun readingReadingRoom() = bookReading(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun readingAzulejo() = bookReading(dark = false, look = Look.AZULEJO)
    @Config(qualifiers = TALL) @Test fun readingCardCatalogue() = bookReading(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun readingPaperback() = bookReading(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun readingInk() = bookReading(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun stoppedLibravio() = stopped(dark = false, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun stoppedLibravioDark() = stopped(dark = true, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun stoppedReadingRoom() = stopped(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun stoppedClassic() = stopped(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun stoppedClassicDark() = stopped(dark = false, look = Look.CLASSIC_DARK)
    @Config(qualifiers = TALL) @Test fun stoppedCardCatalogue() = stopped(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun stoppedInk() = stopped(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun stoppedPaperback() = stopped(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun stoppedAzulejo() = stopped(dark = false, look = Look.AZULEJO)
    @Test fun homeEmptyLibravio() = homeEmpty(dark = false, look = Look.LIBRAVIO)
    @Test fun homeEmptyLibravioDark() = homeEmpty(dark = true, look = Look.LIBRAVIO)
    @Test fun homeEmptyReadingRoom() = homeEmpty(dark = false, look = Look.READING_ROOM)
    @Test fun homeEmptyClassic() = homeEmpty(dark = false, look = Look.CLASSIC)
    @Test fun homeEmptyClassicDark() = homeEmpty(dark = false, look = Look.CLASSIC_DARK)
    @Test fun homeEmptyCardCatalogue() = homeEmpty(dark = false, look = Look.CARD_CATALOGUE)
    @Test fun homeEmptyInk() = homeEmpty(dark = false, look = Look.INK)
    @Test fun homeEmptyPaperback() = homeEmpty(dark = false, look = Look.PAPERBACK)
    @Test fun homeEmptyAzulejo() = homeEmpty(dark = false, look = Look.AZULEJO)
    @Test fun challengeDonePaper() = challengeDone(dark = false)
    @Test fun challengeDonePaperDark() = challengeDone(dark = true)
    @Test fun challengeDoneReadingRoom() = challengeDone(dark = false, look = Look.READING_ROOM)
    @Test fun challengeDoneClassic() = challengeDone(dark = false, look = Look.CLASSIC)
    @Test fun challengeDoneClassicDark() = challengeDone(dark = false, look = Look.CLASSIC_DARK)
    @Test fun challengeDoneCardCatalogue() = challengeDone(dark = false, look = Look.CARD_CATALOGUE)
    @Test fun challengeDoneInk() = challengeDone(dark = false, look = Look.INK)
    @Test fun challengeDonePaperback() = challengeDone(dark = false, look = Look.PAPERBACK)
    @Test fun challengeDoneAzulejo() = challengeDone(dark = false, look = Look.AZULEJO)
    @Test fun challengeDoneDates() = challengeDone(dark = false, dates = true)
    @Test fun challengeDoneHopping() = challengeDone(dark = false, hopping = true)
    @Test fun owlPageTurning() = pageTurning()
    @Test fun owlOpeningTurn() = openingTurn()
    @Config(qualifiers = TALL) @Test fun challengesArchiveLibravio() = challengesArchive(dark = false, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun challengesArchiveLibravioDark() = challengesArchive(dark = true, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun challengesArchiveReadingRoom() = challengesArchive(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun challengesArchiveClassic() = challengesArchive(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun challengesArchiveClassicDark() = challengesArchive(dark = false, look = Look.CLASSIC_DARK)
    @Config(qualifiers = TALL) @Test fun challengesArchiveCardCatalogue() = challengesArchive(dark = true, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun challengesArchiveInk() = challengesArchive(dark = true, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun challengesArchivePaperback() = challengesArchive(dark = true, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun challengesArchiveAzulejo() = challengesArchive(dark = true, look = Look.AZULEJO)
    @Test fun shelfLight() = shelf(dark = false)
    @Test fun shelfDark() = shelf(dark = true)
    @Config(qualifiers = TALL) @Test fun bookPageLight() = bookPage(dark = false)
    @Config(qualifiers = TALL) @Test fun bookPageDark() = bookPage(dark = true)
    @Config(qualifiers = TALL) @Test fun seriesBookLight() = seriesBook(dark = false)
    @Test fun tagLight() = tag(dark = false)
    @Test fun scanDetailsPaper() = scanDetails(dark = false)
    @Test fun scanDetailsPaperDark() = scanDetails(dark = true)
    @Test fun scanDetailsReadingRoom() = scanDetails(dark = false, look = Look.READING_ROOM)
    @Test fun scanDetailsClassic() = scanDetails(dark = false, look = Look.CLASSIC)
    @Test fun scanDetailsClassicDark() = scanDetails(dark = false, look = Look.CLASSIC_DARK)
    @Test fun scanDetailsCardCatalogue() = scanDetails(dark = false, look = Look.CARD_CATALOGUE)
    @Test fun scanDetailsInk() = scanDetails(dark = false, look = Look.INK)
    @Test fun scanDetailsPaperback() = scanDetails(dark = false, look = Look.PAPERBACK)
    @Test fun scanDetailsAzulejo() = scanDetails(dark = false, look = Look.AZULEJO)

    @Test fun scanSeveralLight() = batchScan(dark = false)
    @Config(qualifiers = TALL) @Test fun scanPileLight() = scanPile(dark = false)
    @Config(qualifiers = TALL) @Test fun scanPileDark() = scanPile(dark = true)
    @Config(qualifiers = TALL) @Test fun scanPileClassic() = scanPile(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun scanPileReadingRoom() = scanPile(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun scanPileAzulejo() = scanPile(dark = false, look = Look.AZULEJO)
    @Config(qualifiers = TALL) @Test fun scanPileCardCatalogue() = scanPile(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun scanPilePaperback() = scanPile(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun scanPileInk() = scanPile(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun yearReviewLight() = yearReview(dark = false)
    @Config(qualifiers = TALL) @Test fun yearReviewDark() = yearReview(dark = true)
    @Config(qualifiers = TALL) @Test fun quotesReadingRoom() = quotes(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun quotesAzulejo() = quotes(dark = false, look = Look.AZULEJO)
    @Config(qualifiers = TALL) @Test fun quotesCardCatalogue() = quotes(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun quotesPaperback() = quotes(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun quotesInk() = quotes(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun quotesClassic() = quotes(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun yearReviewReadingRoom() = yearReview(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun yearReviewAzulejo() = yearReview(dark = false, look = Look.AZULEJO)
    @Config(qualifiers = TALL) @Test fun yearReviewCardCatalogue() = yearReview(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun yearReviewPaperback() = yearReview(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun yearReviewInk() = yearReview(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun yearReviewClassic() = yearReview(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun settingsLibravio() = settings(dark = false, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun settingsLibravioDark() = settings(dark = true, look = Look.LIBRAVIO)
    @Config(qualifiers = TALL) @Test fun settingsReadingRoom() = settings(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun settingsAzulejo() = settings(dark = false, look = Look.AZULEJO)
    @Config(qualifiers = TALL) @Test fun settingsCardCatalogue() = settings(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun settingsPaperback() = settings(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun settingsInk() = settings(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun settingsClassic() = settings(dark = false, look = Look.CLASSIC)
    @Test fun scanSeveralDark() = batchScan(dark = true)
    @Test fun classicsLight() = classics(dark = false)
    @Test fun protectedLight() = protectedFile(dark = false)
    @Test fun protectedDark() = protectedFile(dark = true)

    private companion object {
        const val TALL = "w411dp-h1600dp-xxhdpi"
    }
    @Test fun readingActivityLight() = readingActivity(dark = false)
    @Test fun readingActivityDark() = readingActivity(dark = true)
    @Config(qualifiers = TALL) @Test fun searchEverywhereLight() = searchEverywhere(dark = false)
    @Config(qualifiers = TALL) @Test fun releaseBookAuthorDark() = releaseBookAuthor(dark = true)
    @Config(qualifiers = TALL) @Test fun catalogBookDetailsLight() = catalogBookDetails(dark = false)
    @Config(qualifiers = TALL) @Test fun communityLight() = community(dark = false)
    @Config(qualifiers = TALL) @Test fun communityDark() = community(dark = true)
    @Config(qualifiers = TALL) @Test fun communityReadingRoom() = community(dark = false, look = Look.READING_ROOM)
    @Config(qualifiers = TALL) @Test fun communityClassic() = community(dark = false, look = Look.CLASSIC)
    @Config(qualifiers = TALL) @Test fun communityClassicDark() = community(dark = false, look = Look.CLASSIC_DARK)
    @Config(qualifiers = TALL) @Test fun communityCardCatalogue() = community(dark = false, look = Look.CARD_CATALOGUE)
    @Config(qualifiers = TALL) @Test fun communityInk() = community(dark = false, look = Look.INK)
    @Config(qualifiers = TALL) @Test fun communityPaperback() = community(dark = false, look = Look.PAPERBACK)
    @Config(qualifiers = TALL) @Test fun communityAzulejo() = community(dark = false, look = Look.AZULEJO)
    @Test fun leaveQuestionLibravio() = leaveQuestion(dark = false, look = Look.LIBRAVIO)
    @Test fun leaveQuestionLibravioDark() = leaveQuestion(dark = true, look = Look.LIBRAVIO)
    @Test fun leaveQuestionReadingRoom() = leaveQuestion(dark = false, look = Look.READING_ROOM)
    @Test fun leaveQuestionClassic() = leaveQuestion(dark = false, look = Look.CLASSIC)
    @Test fun leaveQuestionClassicDark() = leaveQuestion(dark = false, look = Look.CLASSIC_DARK)
    @Test fun leaveQuestionCardCatalogue() = leaveQuestion(dark = false, look = Look.CARD_CATALOGUE)
    @Test fun leaveQuestionInk() = leaveQuestion(dark = false, look = Look.INK)
    @Test fun leaveQuestionPaperback() = leaveQuestion(dark = false, look = Look.PAPERBACK)
    @Test fun leaveQuestionAzulejo() = leaveQuestion(dark = false, look = Look.AZULEJO)
    @Config(qualifiers = "w320dp-h640dp-xxhdpi") @Test fun releasesMonthNarrow() = releasesMonth(dark = false, name = "releases-month-narrow")
    @Test fun friendsWithBookLight() = friendsWithBook(dark = false)
}
