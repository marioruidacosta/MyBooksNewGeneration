package com.mcosta.mybooks

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.mcosta.mybooks.brainshelf.Status
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.social.model.ActivityKind
import com.mcosta.mybooks.social.model.BrainshelfDayCard
import com.mcosta.mybooks.social.model.FeedEntry
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.social.FeedEntryCard
import com.mcosta.mybooks.ui.theme.MyBooksTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.time.Instant

/** A posted Brainshelf day in the Community feed, in every look, under build/screenshots/brainshelf. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h400dp-xxhdpi")
class FeedBrainshelfShotTest {
    @get:Rule
    val compose = createComposeRule()

    private val entry = FeedEntry(
        id = 8, actor = Person("a", "ana", "Ana Lima", null), kind = ActivityKind.BRAINSHELF_DAY, rating = null, progress = null,
        createdAt = Instant.fromEpochSeconds(1_800_000_000), book = null, review = null, likeCount = 3, likedByMe = false,
        brainshelfDay = BrainshelfDayCard("2026-12-20", 9, listOf(Status.SOLVED, Status.FAILED, Status.GAVE_UP, Status.SOLVED, Status.SOLVED, Status.SOLVED), 340, 5),
    )

    @Test
    fun everyLook() {
        val out = File("build/screenshots/brainshelf").apply { mkdirs() }
        var look by mutableStateOf(Look.entries.first())
        compose.setContent {
            MyBooksTheme(look) {
                Surface { FeedEntryCard(entry, onPerson = {}, onBook = {}, onLike = {}, onLikers = {}, onReport = {}, onOpenBrainshelf = {}) }
            }
        }
        for (l in Look.entries) {
            look = l
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(out, "${l.name.lowercase()}-feed-day.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
