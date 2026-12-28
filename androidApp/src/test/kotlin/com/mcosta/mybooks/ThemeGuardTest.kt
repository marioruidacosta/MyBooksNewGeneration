package com.mcosta.mybooks

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.data.authors.AuthorInfo
import com.mcosta.mybooks.data.covers.CoverStore
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.sync.SignOutCheck
import com.mcosta.mybooks.ui.LocalCoverStore
import com.mcosta.mybooks.ui.components.BookCover
import com.mcosta.mybooks.ui.detail.AuthorPanel
import com.mcosta.mybooks.ui.detail.BookHeader
import com.mcosta.mybooks.ui.look.OutlinedTextField
import com.mcosta.mybooks.ui.social.KeepLibraryCard
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.LookStyle
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import java.io.File
import kotlin.math.abs
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What must hold in every theme: what stands in the middle, whole words on covers, and windows and fields in the theme's own colours. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class ThemeGuardTest {
    @get:Rule
    val compose = createComposeRule()

    private val looks = Look.entries - Look.WALLPAPER
    private var look by mutableStateOf(Look.CLASSIC_LIGHT)
    private var style: LookStyle? = null
    private var paper = Color.Unspecified
    private var field = Color.Unspecified

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        val covers = CoverStore(FileSystem.SYSTEM, ApplicationProvider.getApplicationContext<Context>().filesDir.toOkioPath() / "covers")
        CompositionLocalProvider(LocalCoverStore provides covers) {
            MyBooksTheme(look) {
                style = LocalLookStyle.current
                paper = MaterialTheme.colorScheme.surfaceContainerLow
                field = MaterialTheme.colorScheme.surfaceContainerLowest
                Surface { content() }
            }
        }
    }

    /** Checks every look and names all that fail, not only the first. */
    private fun everyLook(check: (Look) -> String?) {
        val wrong = looks.mapNotNull { each ->
            look = each
            compose.waitForIdle()
            var fault = check(each)
            // The look's typefaces load beside the first drawing, which is in the phone's own: what counts is how it settles.
            repeat(20) {
                if (fault == null) return@repeat
                Thread.sleep(100)
                compose.waitForIdle()
                fault = check(each)
            }
            fault?.let { "$each: $it" }
        }
        assertTrue(wrong.joinToString("\n", "\n"), wrong.isEmpty())
    }

    /** Where a text's own letters are, in dp from the root's left and top. */
    private class Words(val text: String, val left: Float, val right: Float, val top: Float, val bottom: Float, val boxRight: Float, val layout: TextLayoutResult)

    private fun words(root: SemanticsNode = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().first()): List<Words> {
        val density = compose.density.density
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return all(root).mapNotNull { n ->
            val found = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(found)
            val layout = found.firstOrNull() ?: return@mapNotNull null
            val at = n.positionInRoot
            val lines = 0 until layout.lineCount
            // Asked for, a centred text is laid out over all the room there was; drawn, it is only as wide as its box.
            val spare = if (layout.layoutInput.style.textAlign == TextAlign.Center) (layout.multiParagraph.width - n.size.width) / 2 else 0f
            Words(
                layout.layoutInput.text.text, (at.x - spare + lines.minOf(layout::getLineLeft)) / density, (at.x - spare + lines.maxOf(layout::getLineRight)) / density,
                at.y / density, (at.y + layout.size.height) / density, (at.x + layout.size.width) / density, layout,
            )
        }
    }

    private fun brokenWord(t: Words): String? = (0 until t.layout.lineCount - 1).firstNotNullOfOrNull { line ->
        val end = t.layout.getLineEnd(line)
        if (end in 1 until t.text.length && t.text[end - 1].isLetter() && t.text[end].isLetter()) "\"${t.text}\" breaks before \"${t.text.drop(end).take(6)}\"" else null
    }

    private val short = listOf("Publisher" to "Caminho", "Pages" to "336")
    private val full = listOf(
        "Publisher" to "Livros do Brasil, Colecção Dois Mundos", "Edition" to "Edição comemorativa dos cem anos do autor", "Translator" to "Maria do Carmo Figueira",
        "Published" to "2004", "Pages" to "1336", "Language" to "Portuguese", "ISBN" to "9789722116959", "Written" to "1995", "Set in" to "An unnamed city",
        "Awards" to "Prémio Literário José Saramago, Grande Prémio", "Characters" to "The doctor's wife, the girl with dark glasses",
    )
    private var details by mutableStateOf(short)
    private var author by mutableStateOf<AuthorPanel?>(null)

    private fun header(title: String = "Dune", authors: String = "Frank Herbert") = show {
        Column(Modifier.testTag("header")) { BookHeader(null, title, authors, details, author, onAuthorShown = {}, onOpenBook = {}) }
    }

    private fun swipe() {
        compose.onNodeWithTag("header").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * 0.9f, height * 0.3f), androidx.compose.ui.geometry.Offset(width * 0.1f, height * 0.3f), 100) }
        compose.waitForIdle()
    }

    /** A paragraph fills its box with uneven lines, so there the box counts. How the words of the panel in the cover's place stand: in the middle, or how far they lean. */
    private fun leaning(isPanel: (Words) -> Boolean, whole: Boolean): String? {
        val block = words().filter(isPanel)
        val left = block.minOf { it.left }
        val right = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.width / compose.density.density - block.maxOf { if (it.text.length > 100) it.boxRight else it.right }
        if (abs(left - right) > 10) return "$left dp free at its left, $right dp at its right"
        if (!whole) return null
        // The cover's place: 225 dp, from the top of the header.
        val place = words().first { it.text == "Dune" && it !in block }
        val middle = (block.minOf { it.top } + block.maxOf { it.bottom }) / 2
        return if (middle in 90f..150f) null else "its middle is $middle dp down (title at ${place.top})"
    }

    @Test
    fun theDetailsStandInTheMiddle() {
        header()
        swipe()
        for (rows in listOf(short, full)) {
            details = rows
            val panel = rows.flatMap { listOf(it.first, it.second) }.toSet()
            everyLook { leaning({ it.text in panel }, whole = rows === short) }
        }
    }

    @Test
    fun theAuthorStandsInTheMiddle() {
        val name = "Frank Herbert"
        author = AuthorPanel(name, loading = false)
        header(authors = "")
        swipe()
        swipe()
        everyLook { leaning({ it.text == name || it.text.startsWith("No other books") }, whole = true) }
        val life = "Frank Herbert was a writer from Tacoma, best known for a long series of novels about a desert planet, its sand, its spice and its rulers. He also worked as a photographer."
        author = AuthorPanel(
            name, info = AuthorInfo(name = name, description = "American writer", extract = life, photoUrl = null, pageUrl = "https://example.org"), loading = false,
            otherBooks = listOf(Book(id = 2, title = "Dune Messiah", authors = name, status = ReadingStatus.READ, rating = 4)),
        )
        everyLook { leaning({ it.text == life || it.text == name || it.text == "Dune Messiah" }, whole = false) }
    }

    /** How far right of the page's left edge the middle of the cover itself is, in dp: the outermost thing 150 dp wide around the title drawn on it. */
    private fun coverMiddle(title: String): Float {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        val density = compose.density.density
        return all(compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().first()).firstNotNullOf { n ->
            if (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == title } != true) return@firstNotNullOf null
            generateSequence(n.layoutInfo) { it.parentInfo }.lastOrNull { abs(it.width / density - 150) < 1 }?.let { (it.coordinates.positionInRoot().x + it.width / 2) / density }
        }
    }

    /** The cover, the title and the author under it, on a wide and on a narrow phone, with short and with long names. */
    private fun coverAndNames() {
        var names by mutableStateOf("Dune" to "Frank Herbert")
        show { BookHeader(null, names.first, names.second, short, null, onAuthorShown = {}, onOpenBook = {}) }
        for (each in listOf(names, "As Intermitências da Morte e Outras Histórias Completas" to "José Saramago, Maria do Carmo Figueira")) {
            names = each
            everyLook {
                val page = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.width / compose.density.density / 2
                val title = words().last { it.text == each.first }
                val author = words().last { it.text == each.second }
                val middles = listOf("cover" to coverMiddle(each.first), "title" to (title.left + title.right) / 2, "author" to (author.left + author.right) / 2)
                val off = middles.filter { abs(it.second - page) > 2 }.map { "the ${it.first}'s middle is at ${it.second} dp, the page's at $page" }
                (off + listOfNotNull(brokenWord(title), if (title.top < 225) "the title is beside the cover, not under it" else null)).takeIf { it.isNotEmpty() }?.joinToString()
            }
        }
    }

    @Test
    fun theCoverTheTitleAndTheAuthorStandInTheMiddle() = coverAndNames()

    @Test
    @Config(qualifiers = "w320dp-h740dp-xhdpi")
    fun theyStandInTheMiddleOfANarrowPhoneToo() = coverAndNames()

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xhdpi")
    fun aDrawnCoverKeepsItsWordsWhole() {
        val titles = listOf("Middlemarch", "As Intermitências da Morte", "Memorial do Convento", "MORTE EM VENEZA E WALDEN", "Constantinopolitanamente", "O Regresso do Rei", "Guerra e CONVENTO", "Norwegian Wood, Good Women")
        var large by mutableStateOf(false)
        show {
            val plain = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(plain.density, if (large) 1.5f else 1f)) {
                Column(Modifier.fillMaxSize(), Arrangement.spacedBy(4.dp)) {
                    // As many beside each other as the phone has room for: one squeezed in is no cover of that width.
                    for ((width, beside) in listOf(40 to 8, 96 to 4, 120 to 3)) for (row in titles.chunked(beside)) {
                        Row { for (t in row) BookCover(null, Modifier.width(width.dp).height((width * 3 / 2).dp), title = t, authors = "") }
                    }
                }
            }
        }
        for (size in listOf(false, true)) {
            large = size
            everyLook { words().mapNotNull(::brokenWord).distinct().takeIf { it.isNotEmpty() }?.joinToString() }
        }
    }

    /** A question stands on the look's card, in its line. */
    @Test
    fun signingOutAsksInTheLooksOwnWindow() {
        show { Box(Modifier.fillMaxSize().padding(24.dp)) { Box(Modifier.testTag("window")) { KeepLibraryCard(SignOutCheck(), onKeep = {}, onRemove = {}) } } }
        everyLook {
            val own = style ?: return@everyLook null
            val picture = compose.onNodeWithTag("window").captureToImage().asAndroidBitmap()
            val middle = picture.height / 2
            val line = picture.getPixel(1, middle)
            when {
                picture.getPixel(24, middle) != paper.toArgb() -> "stands on ${hex(picture.getPixel(24, middle))}, not on the card's ${hex(paper.toArgb())}"
                own.cardLine > 0.dp && line != own.cardLineColour.toArgb() -> "its edge is ${hex(line)}, not ${hex(own.cardLineColour.toArgb())}"
                else -> null
            }
        }
    }

    private fun hex(colour: Int) = "#%08x".format(colour)

    /** Material's own windows have no frame and another colour: a screen takes them from the look. */
    @Test
    fun noScreenOpensMaterialsOwnWindow() {
        val screens = File("../shared/src/commonMain/kotlin").walk().filter { it.extension == "kt" && it.parentFile.name != "look" }
        val own = Regex("""import androidx\.compose\.material3\.(AlertDialog|BasicAlertDialog|AlertDialogDefaults|DatePickerDialog)\b""")
        val wrong = screens.filter { own.containsMatchIn(it.readText()) }.map { it.name }.toList()
        assertEquals(emptyList<String>(), wrong)
    }

    /** Cast by the cover's own uneven corners, a shadow is a grey box without blur. */
    @Test
    fun noCoverCastsItsShadowFromUnevenCorners() {
        val uneven = Regex("""[sS]hadow\([^()]*coverShape""")
        assertEquals(emptyList<String>(), File("../shared/src/commonMain/kotlin").walk().filter { it.extension == "kt" && uneven.containsMatchIn(it.readText()) }.map { it.name }.toList())
    }

    /** Below its line a field's label stands on the field's colour, not on a patch of the page's. */
    @Test
    fun aFieldsLabelStandsOnTheField() {
        show { Box(Modifier.fillMaxSize().padding(24.dp)) { Box(Modifier.testTag("field")) { OutlinedTextField("Stoner", {}, Modifier.fillMaxWidth(), label = { Text("Title") }) } } }
        everyLook {
            if (style == null) return@everyLook null
            val label = words(compose.onNodeWithTag("field", useUnmergedTree = true).fetchSemanticsNode()).first { it.text == "Title" }
            val picture = compose.onNodeWithTag("field").captureToImage().asAndroidBitmap()
            val density = compose.density.density
            fun at(x: Float, y: Float) = picture.getPixel(((x - 24) * density).toInt(), ((y - 24) * density).toInt())
            // Beside the word, a little under the line it interrupts.
            val beside = at(label.left - 2, label.bottom - 2)
            if (beside == field.toArgb()) null else "${hex(beside)} beside the label, the field is ${hex(field.toArgb())}"
        }
    }
}
