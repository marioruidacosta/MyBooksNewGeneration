package com.mcosta.mybooks

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.BookRepository
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.SaveResult
import com.mcosta.mybooks.data.authors.AuthorBook
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.data.db.createAndroidDatabase
import com.mcosta.mybooks.data.lookup.BookLookupService
import com.mcosta.mybooks.data.lookup.LookupResult
import com.mcosta.mybooks.data.releases.AllMonths
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.physical.Bookcase
import com.mcosta.mybooks.physical.newBookcase
import com.mcosta.mybooks.platform.ActivityResults
import com.mcosta.mybooks.platform.AndroidSpeechInput
import com.mcosta.mybooks.platform.Listening
import com.mcosta.mybooks.platform.SpeechInput
import com.mcosta.mybooks.platform.SpeechProblem
import com.mcosta.mybooks.platform.SpokenLanguage
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.components.LocalReduceMotion
import com.mcosta.mybooks.ui.library.LibraryScreen
import com.mcosta.mybooks.ui.library.LibraryViewModel
import com.mcosta.mybooks.ui.library.OutsideSearchViewModel
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import com.mcosta.mybooks.ui.voice.LocalSpeechInput
import com.mcosta.mybooks.ui.voice.SpokenField
import com.mcosta.mybooks.ui.voice.VoiceAct
import com.mcosta.mybooks.ui.voice.VoiceViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.io.File
import java.time.Duration

/** Speaking to the search and to a note, with the phone's speech to text standing in. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class VoiceUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "voice-${System.nanoTime()}.db"
    private val db = createAndroidDatabase(context, dbName)
    private val repo = BookRepository(db.bookDao(), object : BookLookupService {
        override suspend fun lookup(isbn: String): LookupResult = LookupResult.NotFound
    }, ebooks = db.ebookDao())
    private val bookcases = MutableStateFlow(emptyList<Bookcase>())
    private var openedShelf: String? = null
    private var look by mutableStateOf(Look.LIBRAVIO)

    private val speech = object : SpeechInput {
        override var language = SpokenLanguage.ENGLISH
        var heard: ((String, Boolean) -> Unit)? = null
        var end: ((SpeechProblem?) -> Unit)? = null
        var times = 0
        override fun listen(onText: (String, Boolean) -> Unit, onEnd: (SpeechProblem?) -> Unit): Listening {
            times++
            heard = onText
            end = onEnd
            return object : Listening {
                override fun stop() = onEnd(null)
                override fun abandon() { heard = null }
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun save(book: Book) = runBlocking { (repo.save(book) as SaveResult.Saved).id }
    private fun stored(id: Long) = runBlocking { repo.getBook(id)!! }
    private fun shows(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun until(condition: () -> Boolean) {
        compose.waitUntil(20_000) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); condition() }
        compose.waitForIdle()
    }

    private fun search(speech: SpeechInput? = this.speech) {
        val library = LibraryViewModel(repo, null, null)
        val outside = OutsideSearchViewModel(
            releases = { AllMonths(emptyList(), emptyList(), null) },
            online = { listOf(AuthorBook("Dune Messiah", "Frank Herbert", 1969, null, null, null, null, null), AuthorBook("Dune", "Frank Herbert", 1965, "Ace", null, null, "Sand.", 688)) },
        )
        val voice = VoiceViewModel(repo, bookcases)
        compose.setContent {
            CompositionLocalProvider(
                LocalCoverStore provides CoverStore(FileSystem.SYSTEM, context.filesDir.toOkioPath() / "covers"),
                LocalSpeechInput provides speech, LocalReduceMotion provides true,
            ) {
                MyBooksTheme(look = look) { LibraryScreen(library, title = "Search", onOpenBook = {}, outside = outside, voice = voice, onOpenShelf = { openedShelf = it }) }
            }
        }
        until { voice.library.value.books.isNotEmpty() }
    }

    private fun say(words: String) {
        compose.onNodeWithContentDescription("Speak").performClick()
        compose.waitForIdle()
        compose.runOnIdle { speech.heard!!(words, false); speech.heard!!(words, true) }
        compose.waitForIdle()
    }

    private val emma = Book(title = "Emma", authors = "Jane Austen", status = ReadingStatus.READING, pageCount = 248, currentPage = 132, progressPercent = 53, dateStarted = 1)

    @Test
    fun thePageChangesOnlyAfterUpdateAndCanBeUndone() {
        val id = save(emma)
        search()
        say("I'm on page 150 of Emma.")
        assertTrue(shows("Page 132 to 150 of 248"))
        assertEquals(132, stored(id).currentPage)
        compose.onNodeWithText("Update").performClick()
        until { stored(id).currentPage == 150 && shows("Undo") }
        compose.onNodeWithText("Undo").performClick()
        until { stored(id).currentPage == 132 }
        assertEquals(53, stored(id).progressPercent)
    }

    @Test
    fun theNextPhraseIsTheNextSearch() {
        save(emma)
        save(Book(title = "Piranesi", authors = "Susanna Clarke"))
        search()
        say("Piranesi.")
        until { shows("Susanna Clarke") && !shows("Jane Austen") }
        assertTrue(shows("Listening…"))
        compose.runOnIdle { speech.heard!!("Emma", false); speech.heard!!("Emma", true) }
        until { shows("Jane Austen") && !shows("Susanna Clarke") }
        assertEquals(1, speech.times)
        // Another language drops a phrase half said.
        compose.runOnIdle { speech.heard!!("Pira", false) }
        compose.onNodeWithText("Português").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextContains("Emma")
        compose.onNodeWithText("Stop").performClick()
        compose.waitForIdle()
        assertTrue(shows("Jane Austen") && !shows("Listening…"))
    }

    @Test
    fun aCommandPausesListeningUntilItIsAnswered() {
        save(emma)
        search()
        say("I'm on page 150 of Emma")
        assertTrue(!shows("Listening…"))
        assertEquals(null, speech.heard)
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertTrue(shows("Listening…"))
        assertEquals(2, speech.times)
        compose.runOnIdle { speech.heard!!("I'm on page 160 of Emma", true) }
        compose.waitForIdle()
        compose.onNodeWithText("Update").performClick()
        until { speech.times == 3 && shows("Listening…") }
    }

    @Test
    fun afterFinishedOrTypingItDoesntListenAgain() {
        val id = save(emma)
        search()
        say("I'm on page 150 of Emma")
        compose.onNode(hasSetTextAction()).performTextReplacement("I finished Emma")
        compose.waitForIdle()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(1, speech.times)
        say("I finished Emma")
        compose.onNodeWithText("Mark as read").performClick()
        until { stored(id).status == ReadingStatus.READ }
        compose.waitForIdle()
        assertEquals(2, speech.times)
    }

    @Test
    fun aBookNotBegunIsBegunAtThatPageAndUndoPutsItBack() {
        val id = save(Book(title = "Piranesi", authors = "Susanna Clarke", pageCount = 272))
        search()
        say("I'm on page 10 of Piranesi")
        compose.onNodeWithText("Update").performClick()
        until { stored(id).run { status == ReadingStatus.READING && currentPage == 10 } && shows("Undo") }
        compose.onNodeWithText("Undo").performClick()
        until { stored(id).run { status == ReadingStatus.TO_READ && currentPage == null && dateStarted == null } }
    }

    @Test
    fun correctedWordsAreUnderstoodAgainAndTypedOnesAreASearch() {
        save(emma)
        search()
        say("I'm on page 15 of Emma")
        compose.onNode(hasSetTextAction()).performTextReplacement("I'm on page 151 of Emma")
        compose.waitForIdle()
        assertTrue(shows("Page 132 to 151 of 248"))
        compose.onNode(hasSetTextAction()).performTextReplacement("")
        compose.onNode(hasSetTextAction()).performTextInput("I'm on page 151 of Emma")
        compose.waitForIdle()
        assertTrue(!shows("Update"))
    }

    @Test
    fun aBookToAddIsAddedAfterATapAndCanBeUndone() {
        save(emma)
        search()
        say("Add Dune to buy")
        until { shows("Add this book?") }
        compose.onNodeWithText("Add").performClick()
        fun dune() = runBlocking { repo.allBooks() }.find { it.title == "Dune" }
        until { dune()?.status == ReadingStatus.WISHLIST && shows("Undo") }
        compose.onNodeWithText("Undo").performClick()
        until { dune() == null }
    }

    @Test
    fun tappingTwiceAddsOneBook() {
        val voice = VoiceViewModel(repo, bookcases)
        val act = VoiceAct.Add(Book(title = "Dune", authors = "Frank Herbert"), lookUp = false)
        var done = 0
        voice.add(act) { done++ }
        voice.add(act) { done++ }
        until { done > 0 }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(1, runBlocking { repo.allBooks() }.size)
        // And the next one is added as ever.
        voice.add(VoiceAct.Add(Book(title = "Emma", authors = "Jane Austen"), lookUp = false)) { done++ }
        until { done == 2 }
        assertEquals(2, runBlocking { repo.allBooks() }.size)
    }

    @Test
    fun aFinishedBookIsMarkedAsReadAfterATap() {
        val id = save(emma)
        search()
        say("Acabei Emma")
        compose.onNodeWithText("Mark as read").performClick()
        until { stored(id).status == ReadingStatus.READ }
    }

    @Test
    fun whereABookIsOpensItsShelf() {
        val case = newBookcase("White bookcase", "Hall", 1, 2)
        bookcases.value = listOf(case)
        save(emma.copy(shelfId = case.columns[0].shelves[1]))
        search()
        say("Where is Emma?")
        assertTrue(shows("Hall › White bookcase › Shelf A2"))
        compose.onNodeWithText("Show the shelf").performClick()
        assertEquals(case.columns[0].shelves[1], openedShelf)
    }

    @Test
    fun itListensInTheLanguageChosenAndSaysWhatWentWrong() {
        save(emma)
        search()
        compose.onNodeWithContentDescription("Speak").performClick()
        compose.waitForIdle()
        assertTrue(shows("“I finished Emma”"))
        compose.onNodeWithText("Português").performClick()
        compose.waitForIdle()
        assertTrue(shows("“Acabei Emma”"))
        assertEquals(SpokenLanguage.PORTUGUESE, speech.language)
        compose.runOnIdle { speech.end!!(SpeechProblem.NETWORK) }
        compose.waitForIdle()
        assertTrue(shows(SpeechProblem.NETWORK.message))
    }

    @Test
    fun aPhoneThatCantListenHasNoMicrophone() {
        save(emma)
        search(speech = null)
        compose.onNodeWithContentDescription("Speak").assertDoesNotExist()
    }

    private val saves = mutableListOf<String>()
    private fun note(start: String) = compose.setContent {
        CompositionLocalProvider(LocalSpeechInput provides speech, LocalReduceMotion provides true) {
            MyBooksTheme(look = look) {
                Surface {
                    var text by remember { mutableStateOf(start) }
                    androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) {
                        SpokenField("Speak your notes", text, { text = it }, onDone = { saves += text }) { trailing ->
                            OutlinedTextField(text, { text = it }, trailingIcon = trailing, minLines = 4, modifier = Modifier)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aNoteIsSpokenAfterWhatIsThereAndSavedOnce() {
        note("Slow start.")
        compose.onNodeWithContentDescription("Speak your notes").performClick()
        compose.runOnIdle { speech.heard!!("the end", false) }
        compose.runOnIdle { speech.heard!!("the end is wonderful", true) }
        compose.onNode(hasSetTextAction()).assertTextContains("Slow start. The end is wonderful")
        compose.runOnIdle { speech.heard!!("and sad", true) }
        assertEquals(emptyList<String>(), saves)
        compose.onNodeWithText("Stop").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Slow start. The end is wonderful and sad"), saves)
    }

    private fun words(text: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }

    @Test
    fun thePhonesOwnSpeechToTextIsAskedInTheLanguageAndItsWordsPassedOn() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val input = AndroidSpeechInput(activity, ActivityResults(activity))
        input.language = SpokenLanguage.PORTUGUESE
        val log = mutableListOf<String>()
        val listening = input.listen({ text, final -> log += "$text $final" }, { log += "end $it" })
        shadowOf(Looper.getMainLooper()).idle()
        val phone = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        assertEquals("pt-PT", phone.lastRecognizerIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        phone.triggerOnPartialResults(words("Acabei"))
        phone.triggerOnResults(words("Acabei Emma"))
        // On to the next phrase by itself, also after one it didn't understand.
        phone.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        phone.triggerOnResults(words("Onde está Emma"))
        listening.stop()
        phone.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals(listOf("Acabei false", "Acabei Emma false", "Acabei Emma true", "Onde está Emma false", "Onde está Emma true", "end null"), log)
        assertEquals(SpokenLanguage.PORTUGUESE, AndroidSpeechInput(activity, ActivityResults(activity)).language)
    }

    @Test
    fun theAppMayAskForTheMicrophone() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions.orEmpty().contains(Manifest.permission.RECORD_AUDIO))
    }

    /** Pictures of listening, a card, a choice and a note in every look, for the eye: only when VOICE_SHOTS says where. */
    @Test
    fun pictures() {
        val out = File(System.getenv("VOICE_SHOTS") ?: return).apply { mkdirs() }
        fun shoot(name: String) {
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        save(emma)
        save(Book(title = "Middlemarch", authors = "George Eliot", status = ReadingStatus.READING, pageCount = 880, currentPage = 212, dateStarted = 2))
        search()
        fun everyLook(name: String) = Look.entries.forEach { look = it; shoot("$name-${it.name}") }
        compose.onNodeWithContentDescription("Speak").performClick()
        everyLook("listen")
        compose.runOnIdle { speech.heard!!("Middlemarch", true) }
        until { shows("George Eliot") }
        everyLook("results")
        compose.onNodeWithText("Stop").performClick()
        say("I'm on page 250 of Middlemarch")
        everyLook("confirm")
        say("I'm on page 50")
        everyLook("which")
    }

    @Test
    fun picturesOfANote() {
        val out = File(System.getenv("VOICE_SHOTS") ?: return).apply { mkdirs() }
        note("The last chapter is the one that stays with me")
        compose.onNodeWithContentDescription("Speak your notes").performClick()
        for (each in Look.entries) {
            look = each
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(out, "note-${each.name}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
