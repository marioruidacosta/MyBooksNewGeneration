package com.mcosta.mybooks

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.mcosta.mybooks.domain.Book
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.domain.cardData
import com.mcosta.mybooks.domain.yearReview
import com.mcosta.mybooks.ui.activity.ReviewPicture
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The picture Share sends, drawn at its real size with a full year, saved as an image to look at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w480dp-h1000dp-xxhdpi")
class ReviewPictureShotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aFullYearFitsTheChatPicture() {
        // The longest layout: a challenge done, three favourites, a fact on two lines, 25 books (two rows of covers and "+11").
        val books = (0 until 25).map { i ->
            Book(
                title = if (i == 3) "Contos Completos 1: 1945-1966" else "A Violência e o Escárnio $i",
                authors = "Someone", status = ReadingStatus.READ, rating = 5, pageCount = if (i == 3) 877 else 200 + i,
                dateRead = LocalDate(2026, 1 + i % 11, 1 + i).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            )
        }
        val card = cardData(yearReview(books, 2026, TimeZone.UTC, goal = 25))
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(3f, fontScale = 1f)) {
                Box(Modifier.testTag("picture")) { ReviewPicture(card) }
            }
        }
        compose.waitForIdle()
        val picture = compose.onNodeWithTag("picture").fetchSemanticsNode().boundsInRoot
        assertEquals(1080f to 1350f, picture.width to picture.height)
        // Nothing is pushed out: the name at the bottom is still inside the picture.
        val brand = compose.onNodeWithText(APP_NAME).fetchSemanticsNode().boundsInRoot
        assertTrue("$brand in $picture", brand.height > 0f && brand.bottom <= picture.bottom)
        compose.onNodeWithText("+11").assertExists()
        val out = File(System.getenv("REVIEW_SHOTS") ?: "build/screenshots").apply { mkdirs() }
        val bitmap = compose.onNodeWithTag("picture").captureToImage().asAndroidBitmap()
        File(out, "review-picture.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
