package com.mcosta.mybooks

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.physical.ShelfDivider
import com.mcosta.mybooks.physical.shelfItems
import com.mcosta.mybooks.ui.physical.CoverFlow
import com.mcosta.mybooks.ui.physical.CurvedShelf
import com.mcosta.mybooks.ui.physical.Segments
import com.mcosta.mybooks.ui.physical.ShelfView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A shelf as Cover Flow and as a curved shelf, in a few looks, saved as images. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ShelfViewsShotTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File(System.getenv("SHELF_SHOTS") ?: "build/screenshots").apply { mkdirs() }
    private val authors = listOf("Miguel Sousa Tavares", "José Saramago", "Eça de Queirós", "Sophia de Mello Breyner", "Agustina Bessa-Luís")
    private val books = (1..14).map { Book(id = it.toLong(), title = "Book number $it", authors = authors[it % authors.size]) }

    @Test
    fun everyView() {
        var look by mutableStateOf(Look.LIBRAVIO)
        var curve by mutableStateOf(false)
        compose.setContent {
            MyBooksTheme(look) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize()) {
                        Segments(ShelfView.entries, ShelfView.FLOW, { it.label }, {}, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                        Segments(ShelfDivider.entries, ShelfDivider.NONE, { it.label }, {}, Modifier.fillMaxWidth().padding(16.dp, 8.dp))
                        if (curve) CurvedShelf(shelfItems(books, ShelfDivider.LETTER), {})
                        else CoverFlow(books, {}, Modifier.height(560.dp))
                    }
                }
            }
        }
        for (l in listOf(Look.CLASSIC, Look.READING_ROOM, Look.CARD_CATALOGUE)) for (c in listOf(false, true)) {
            look = l
            curve = c
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(out, "shelf-${if (c) "curve" else "flow"}-${l.name.lowercase()}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
