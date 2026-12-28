package com.mcosta.mybooks.reader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withStarted
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mcosta.mybooks.AppContainer
import com.mcosta.mybooks.ContainerOwner
import com.mcosta.mybooks.domain.EbookFormat
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.library.Libraries
import com.mcosta.mybooks.library.LibraryHandle
import com.mcosta.mybooks.library.LibrarySpace
import com.mcosta.mybooks.reader.ui.ReaderActions
import com.mcosta.mybooks.reader.ui.ReaderBars
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import com.mcosta.mybooks.social.model.SessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.r2.navigator.OverflowableNavigator
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.SelectableNavigator
import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.pdf.PdfNavigatorFactory
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File
import com.mcosta.mybooks.ui.theme.WithoutBars

/** What the reader's bars show. */
data class ReaderChrome(
    val title: String = "",
    val label: String = "",
    val visible: Boolean = true,
    val format: EbookFormat? = null,
    /** 0–1 through the book, for the position slider. */
    val progression: Double = 0.0,
    val contents: List<TocRow> = emptyList(),
)

/**
 * Reads a book's EPUB or PDF with Readium, from where reading stopped. Swipe or tap the side edges to turn pages;
 * a tap in the middle shows or hides the bars. The place is saved as it moves (see [ReaderViewModel]).
 */
class ReaderActivity : FragmentActivity(), ReaderActions {
    private val bookId by lazy { intent.getLongExtra(EXTRA_BOOK, -1L) }
    private val chrome = MutableStateFlow(ReaderChrome())
    private val readAloudUi = MutableStateFlow(ReadAloudUi())
    private var readAloud: ReadiumReadAloud? = null
    private val container by lazy { (application as ContainerOwner).container }
    private val looks by lazy { ReadingLooks(container.preferences) }
    private var publication: Publication? = null
    private var navigator: VisualNavigator? = null
    /** Readium links by the target given to [TocEntry], to go back from the contents. */
    private val links = mutableMapOf<String, Link>()

    /** The library the book was opened from: kept, and held open, for as long as the reader shows it. */
    private val library: ReaderLibrary<LibrarySpace> by viewModels {
        viewModelFactory { initializer { ReaderLibrary(container.libraries, container.applicationScope) } }
    }

    private val viewModel: ReaderViewModel by viewModels {
        viewModelFactory {
            initializer {
                val space = library.space
                ReaderViewModel(
                    load = {
                        val state = space.ebooks.observe(bookId).first()
                        if (state == null || !state.fileOnPhone) null
                        else {
                            space.ebooks.opened(bookId)
                            ReaderFile(
                                state.ebook.format, space.ebooks.fileOf(state.ebook).toString(), state.ebook.position,
                                askFinished = space.ebooks.finishPromptOnOpen(bookId),
                            )
                        }
                    },
                    save = { position, progression -> space.ebooks.savePosition(bookId, position, progression) },
                    markRead = { space.repository.setStatus(bookId, ReadingStatus.READ) },
                    scope = library.writes,
                    bookmarks = space.ebooks.observeBookmarks(bookId),
                    addBookmark = { position, label -> space.ebooks.addBookmark(bookId, position, label) },
                    deleteBookmark = { space.ebooks.deleteBookmark(it) },
                    quotes = space.quotes.observe(bookId),
                    addHighlight = { text, position -> space.quotes.addHighlight(bookId, text, position) },
                    deleteQuote = { space.quotes.delete(it) },
                    forgetFinish = { space.ebooks.forgetFinishPrompt(bookId) },
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Fragments are not restored: the book is opened again, at its saved place.
        super.onCreate(null)
        // Another library is shown now (signed in or out): this book belongs to the one left behind.
        if (library.gone) return finish()
        lifecycleScope.launch {
            library.untilLeft()
            finish()
        }
        // No book without an account: signed out (the session ended while reading, or the reader came back from
        // Recents after it did), the reader closes and the app shows its sign-in screen.
        container.social?.auth?.session?.let { session ->
            lifecycleScope.launch {
                session.first { it == SessionState.SignedOut }
                finish()
            }
        }
        enableEdgeToEdge()
        val frame = FragmentContainerView(this).apply { id = View.generateViewId() }
        val bars = ComposeView(this).apply {
            setContent {
                MyBooksTheme { WithoutBars { ReaderBars(chrome, looks.look, readAloudUi, viewModel, this@ReaderActivity, onBack = { finish() }) } }
            }
        }
        setContentView(
            FrameLayout(this).apply {
                addView(frame, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                addView(bars, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            },
        )
        lifecycleScope.launch {
            val load = viewModel.load.first { it !is ReaderLoad.Loading }
            if (load !is ReaderLoad.Ready) return@launch fail((load as ReaderLoad.Failed).message)
            val opened = open(load.file) ?: return@launch fail("Couldn't open this book. Go back, then try again or add its file again.")
            publication = opened
            show(opened, load.file, frame.id)
        }
    }

    private suspend fun open(file: ReaderFile): Publication? {
        val http = DefaultHttpClient()
        val assets = AssetRetriever(contentResolver, http)
        val opener = PublicationOpener(DefaultPublicationParser(this, http, assets, PdfiumDocumentFactory(this)))
        val asset = assets.retrieve(File(file.path)).getOrNull() ?: return null
        return opener.open(asset, allowUserInteraction = false).getOrNull()
    }

    private fun tocEntry(link: Link): TocEntry {
        val target = link.href.toString() + "#" + links.size
        links[target] = link
        return TocEntry(link.title.orEmpty(), target, link.children.map(::tocEntry))
    }

    private suspend fun show(publication: Publication, file: ReaderFile, containerId: Int) {
        // The search works on this copy of the book (a recreated reader opened a new one).
        viewModel.useSearch(if (file.format == EbookFormat.EPUB) ReadiumSearch { publication } else null)
        val start = viewModel.openAt(file)?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }
        val pages = publication.positions().size
        chrome.value = chrome.value.copy(
            title = publication.metadata.title.orEmpty(),
            format = file.format,
            contents = flattenContents(publication.tableOfContents.map(::tocEntry)),
        )
        supportFragmentManager.fragmentFactory = when (file.format) {
            EbookFormat.EPUB -> EpubNavigatorFactory(publication).createFragmentFactory(
                initialLocator = start,
                initialPreferences = looks.look.value.toEpub(),
                configuration = EpubNavigatorFragment.Configuration { selectionActionModeCallback = HighlightActionMode(::highlightSelection) },
            )
            EbookFormat.PDF -> PdfNavigatorFactory(publication, PdfiumEngineProvider()).createFragmentFactory(initialLocator = start)
        }
        val fragmentClass = when (file.format) {
            EbookFormat.EPUB -> EpubNavigatorFragment::class.java
            EbookFormat.PDF -> PdfNavigatorFragment::class.java
        }
        // Opening can take seconds; if the reader went to the background meanwhile, show the book when it's back.
        lifecycle.withStarted { supportFragmentManager.commitNow { add(containerId, fragmentClass, Bundle(), NAVIGATOR) } }
        val nav = supportFragmentManager.findFragmentByTag(NAVIGATOR) as VisualNavigator
        navigator = nav
        (nav as? OverflowableNavigator)?.let { nav.addInputListener(DirectionalNavigationAdapter(it)) }
        (nav as? DecorableNavigator)?.let { decorable ->
            decorable.addDecorationListener(
                HIGHLIGHTS,
                object : DecorableNavigator.Listener {
                    override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
                        val id = quoteIdOf(event.decoration.id) ?: return false
                        viewModel.showHighlight(id)
                        return true
                    }
                },
            )
            lifecycleScope.launch { viewModel.highlights.collect { decorable.applyDecorations(highlightDecorations(it), HIGHLIGHTS) } }
        }
        nav.addInputListener(object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                val width = window.decorView.width.takeIf { it > 0 } ?: return false
                // The middle third shows or hides the bars; the edges turn pages (DirectionalNavigationAdapter).
                if (event.point.x < width / 3f || event.point.x > width * 2f / 3f) return false
                chrome.value = chrome.value.copy(visible = !chrome.value.visible)
                return true
            }
        })
        lifecycleScope.launch {
            viewModel.goTo.collect { json ->
                runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()?.let { nav.go(it, animated = false) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                nav.currentLocator.collect { locator ->
                    val progression = locator.locations.totalProgression ?: locator.locations.progression ?: 0.0
                    viewModel.position(
                        locator.toJSON().toString(), progression,
                        bookmarkLabel(file.format, locator.title, locator.locations.position, progression),
                    )
                    chrome.value = chrome.value.copy(
                        progression = progression,
                        label = positionLabel(file.format, locator.title, locator.locations.position, progression, pages),
                    )
                }
            }
        }
    }

    /** "Highlight" in the selection menu: the selected text becomes a quote at its place. */
    private fun highlightSelection() {
        val selectable = navigator as? SelectableNavigator ?: return
        lifecycleScope.launch {
            val selection = selectable.currentSelection() ?: return@launch
            viewModel.highlight(selection.locator.text.highlight.orEmpty(), selection.locator.toJSON().toString())
            selectable.clearSelection()
        }
    }

    override fun toggleReadAloud() {
        if (readAloudUi.value.active) return stopReadAloud()
        // Still starting (a quick second tap): one voice only.
        if (readAloud != null) return
        val pub = publication ?: return
        val nav = navigator ?: return
        val aloud = ReadiumReadAloud(
            application, pub, lifecycleScope,
            onUtterance = { locator ->
                // The sentence being read is marked, and the page follows it.
                lifecycleScope.launch {
                    (nav as? DecorableNavigator)?.applyDecorations(
                        listOf(Decoration("tts", locator, Decoration.Style.Highlight(tint = READING_TINT))), READ_ALOUD,
                    )
                }
                nav.go(locator, animated = false)
            },
            onEnded = { stopReadAloud() },
        )
        readAloud = aloud
        lifecycleScope.launch {
            val started = aloud.start(nav.currentLocator.value, readAloudUi.value.speed)
            if (started && readAloud !== aloud) {
                aloud.stop()                                  // the reader stopped it while it was starting
            } else if (started) {
                readAloudUi.value = readAloudUi.value.copy(active = true, playing = true)
            } else {
                readAloud = null
                Toast.makeText(this@ReaderActivity, "This book can't be read aloud on this phone", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun playPause() {
        val aloud = readAloud ?: return
        val playing = !readAloudUi.value.playing
        if (playing) aloud.play() else aloud.pause()
        readAloudUi.value = readAloudUi.value.copy(playing = playing)
    }

    override fun cycleSpeed() {
        val speed = nextSpeed(readAloudUi.value.speed)
        readAloud?.setSpeed(speed)
        readAloudUi.value = readAloudUi.value.copy(speed = speed)
    }

    private fun stopReadAloud() {
        readAloud?.stop()
        readAloud = null
        readAloudUi.value = readAloudUi.value.copy(active = false, playing = false)
        val nav = navigator as? DecorableNavigator ?: return
        lifecycleScope.launch { nav.applyDecorations(emptyList(), READ_ALOUD) }
    }

    override fun goTo(entry: TocEntry) {
        links[entry.target]?.let { navigator?.go(it, animated = false) }
    }

    override fun seek(progression: Double) {
        val pub = publication ?: return
        lifecycleScope.launch { pub.locateProgression(progression)?.let { navigator?.go(it, animated = false) } }
    }

    override fun setLook(look: ReadingLook) {
        looks.set(look)
        (navigator as? EpubNavigatorFragment)?.submitPreferences(look.toEpub())
    }

    private fun ReadingLook.toEpub() = EpubPreferences(
        fontFamily = when (font) {
            LookFont.BOOK -> null
            LookFont.SERIF -> FontFamily.SERIF
            LookFont.SANS -> FontFamily.SANS_SERIF
        },
        fontSize = fontSize,
        lineHeight = lineHeight,
        // The book's own styles would override the chosen font and spacing.
        publisherStyles = if (font == LookFont.BOOK && lineHeight == null) null else false,
        theme = when (theme) {
            LookTheme.LIGHT -> Theme.LIGHT
            LookTheme.SEPIA -> Theme.SEPIA
            LookTheme.DARK -> Theme.DARK
        },
    )

    private fun fail(message: String) {
        viewModel.failed(message)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onStop() {
        stopReadAloud()
        if (!library.gone) viewModel.leave()
        super.onStop()
    }

    override fun onDestroy() {
        publication?.close()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_BOOK = "book-id"
        private const val NAVIGATOR = "navigator"
        private const val READ_ALOUD = "read-aloud"
        private val READING_TINT = android.graphics.Color.rgb(127, 207, 197)

        fun start(context: Context, bookId: Long) {
            context.startActivity(Intent(context, ReaderActivity::class.java).putExtra(EXTRA_BOOK, bookId))
        }
    }
}

/**
 * The library a reader opened its book from, held open ([Libraries.hold]) until the reader is gone and its last saves
 * (run in [writes]) are written: a switch closes it only then.
 */
internal class ReaderLibrary<S : LibraryHandle>(
    private val libraries: Libraries<S>,
    private val appScope: CoroutineScope,
) : ViewModel() {
    val space: S = libraries.active.value
    private val hold = libraries.hold(space)

    /** The library was switched away from before the reader opened: it closes at once. */
    val gone: Boolean get() = hold == null

    private val writesJob = SupervisorJob(appScope.coroutineContext[Job])

    /** Where the reader's saves run: they finish after it closes, and the library is let go after them. */
    val writes = CoroutineScope(appScope.coroutineContext + writesJob)

    /** Returns once another library is the active one: the reader then closes. */
    suspend fun untilLeft() {
        libraries.active.first { it !== space }
    }

    /** The reader is gone: its saves finish, then the library is let go. */
    fun release() {
        appScope.launch {
            writesJob.complete()
            writesJob.join()
            hold?.release()
        }
    }

    override fun onCleared() = release()
}
