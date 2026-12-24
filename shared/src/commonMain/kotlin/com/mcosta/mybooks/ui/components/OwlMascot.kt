package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.domain.currentOccasion
import com.mcosta.mybooks.resources.Res
import com.mcosta.mybooks.resources.allDrawableResources
import org.jetbrains.compose.resources.painterResource

const val OWL_MASCOT_TAG = "owl-mascot"
const val OWL_TITLE_TAG = "owl-title"

/**
 * The owl's pictures, drawn by scripts/draw-owl.py into composeResources/drawable: each plain, and dressed for every
 * occasion. [TITLE] is the face again, small, for the top bar: a large picture scaled down that far looks rough.
 */
enum class Owl(val file: String) { FACE("owl_face"), READING("owl_reading"), TITLE("owl_title") }

/** The name of [owl]'s picture in [outfit] (an occasion's id); the plain owl's when there is none. */
fun owlFile(owl: Owl, outfit: String?): String =
    "${owl.file}_${outfit?.replace('-', '_')}".takeIf { it in Res.allDrawableResources } ?: owl.file

/** [owl] dressed for [occasion], or plain. */
@Composable
fun owlPainter(owl: Owl, occasion: Occasion? = null): Painter =
    painterResource(Res.allDrawableResources.getValue(owlFile(owl, occasion?.id)))

/**
 * The reading owl, Libravio's mascot, above an empty screen's words; dressed for [occasion] when given (sign-in).
 * Decoration only: screen readers skip it.
 */
@Composable
fun OwlMascot(modifier: Modifier = Modifier, occasion: Occasion? = null) {
    Image(owlPainter(Owl.READING, occasion), contentDescription = null, modifier = modifier.size(96.dp).testTag(OWL_MASCOT_TAG))
}

/** The owl's face, dressed for the day, left of the app's name in the top bar. Decoration only: screen readers skip it. */
@Composable
fun OwlTitle(modifier: Modifier = Modifier) {
    val occasion = remember { currentOccasion() }
    Image(owlPainter(Owl.TITLE, occasion), contentDescription = null, modifier = modifier.size(32.dp).testTag(OWL_TITLE_TAG))
}
