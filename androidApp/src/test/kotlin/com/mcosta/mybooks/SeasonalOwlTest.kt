package com.mcosta.mybooks

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.ui.components.Owl
import com.mcosta.mybooks.ui.components.owlFile
import com.mcosta.mybooks.ui.components.owlPainter
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SeasonalOwlTest {
    @get:Rule
    val compose = createComposeRule()

    private val plainAndDressed = listOf<Occasion?>(null) + Occasion.entries

    @Test
    fun everyOccasionHasItsOwnPicture() {
        assertEquals("owl_face_three_kings", owlFile(Owl.FACE, Occasion.THREE_KINGS.id))
        assertEquals("owl_reading", owlFile(Owl.READING, null))
        val drawn = File("../shared/src/commonMain/composeResources/drawable").list()!!.toSet()
        val wanted = Owl.entries.flatMap { owl -> plainAndDressed.map { "${owlFile(owl, it?.id)}.webp" } }
        assertEquals(wanted.toSet(), drawn)
    }

    @Test
    fun everyOccasionDrawsADifferentOwl() {
        var owl by mutableStateOf(Owl.FACE)
        var occasion by mutableStateOf<Occasion?>(null)
        compose.setContent { Image(owlPainter(owl, occasion), null, Modifier.size(96.dp).testTag("owl")) }
        for (o in Owl.entries) {
            val pictures = plainAndDressed.map {
                owl = o
                occasion = it
                compose.waitForIdle()
                val b = compose.onNodeWithTag("owl").captureToImage().asAndroidBitmap()
                IntArray(b.width * b.height).also { px -> b.getPixels(px, 0, b.width, 0, 0, b.width, b.height) }.toList()
            }
            assertTrue("$o: a picture is blank", pictures.all { it.toSet().size > 50 })
            assertEquals("$o: two occasions look the same", plainAndDressed.size, pictures.toSet().size)
        }
    }

    @Test
    fun anUnknownOutfitShowsThePlainOwl() {
        assertEquals("owl_face", owlFile(Owl.FACE, "nothing"))
        assertEquals("owl_reading_christmas", owlFile(Owl.READING, "christmas"))
    }
}
