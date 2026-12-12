package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import com.mcosta.mybooks.domain.Occasion
import com.mcosta.mybooks.domain.currentOccasion
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

const val OWL_MASCOT_TAG = "owl-mascot"
const val OWL_TITLE_TAG = "owl-title"

/**
 * The reading owl, Libravio's mascot, above an empty screen's words; dressed for [occasion] when given (sign-in).
 * Decoration only: screen readers skip it.
 */
@Composable
fun OwlMascot(modifier: Modifier = Modifier, occasion: Occasion? = null) {
    Image(occasion?.readingOwl ?: OwlReading, contentDescription = null, modifier = modifier.size(96.dp).testTag(OWL_MASCOT_TAG))
}

/** The owl's face, dressed for the day, left of the app's name in the top bar. Decoration only: screen readers skip it. */
@Composable
fun OwlTitle(modifier: Modifier = Modifier) {
    val occasion = remember { currentOccasion() }
    Image(occasion.owlFace, contentDescription = null, modifier = modifier.size(32.dp).testTag(OWL_TITLE_TAG))
}

/** The owl's face dressed for [this] occasion. */
val Occasion.owlFace: ImageVector
    get() = when (this) {
        Occasion.CHRISTMAS -> OwlFaceChristmas
        Occasion.THREE_KINGS -> OwlFaceThreeKings
        Occasion.CARNIVAL -> OwlFaceCarnival
        Occasion.EASTER -> OwlFaceEaster
        Occasion.WINTER -> OwlFaceWinter
        Occasion.SPRING -> OwlFaceSpring
        Occasion.SUMMER -> OwlFaceSummer
        Occasion.AUTUMN -> OwlFaceAutumn
        Occasion.NEW_YEAR -> OwlFaceNewYear
        Occasion.FREEDOM_DAY -> OwlFaceFreedomDay
        Occasion.WORKERS_DAY -> OwlFaceWorkersDay
        Occasion.CORPUS_CHRISTI -> OwlFaceCorpusChristi
        Occasion.PORTUGAL_DAY -> OwlFacePortugalDay
        Occasion.ASSUMPTION -> OwlFaceAssumption
        Occasion.REPUBLIC_DAY -> OwlFaceRepublicDay
        Occasion.ALL_SAINTS -> OwlFaceAllSaints
        Occasion.RESTORATION_DAY -> OwlFaceRestorationDay
        Occasion.IMMACULATE_CONCEPTION -> OwlFaceImmaculateConception
    }

/** The reading owl, with its book, dressed for [this] occasion. */
val Occasion.readingOwl: ImageVector
    get() = when (this) {
        Occasion.CHRISTMAS -> OwlReadingChristmas
        Occasion.THREE_KINGS -> OwlReadingThreeKings
        Occasion.CARNIVAL -> OwlReadingCarnival
        Occasion.EASTER -> OwlReadingEaster
        Occasion.WINTER -> OwlReadingWinter
        Occasion.SPRING -> OwlReadingSpring
        Occasion.SUMMER -> OwlReadingSummer
        Occasion.AUTUMN -> OwlReadingAutumn
        Occasion.NEW_YEAR -> OwlReadingNewYear
        Occasion.FREEDOM_DAY -> OwlReadingFreedomDay
        Occasion.WORKERS_DAY -> OwlReadingWorkersDay
        Occasion.CORPUS_CHRISTI -> OwlReadingCorpusChristi
        Occasion.PORTUGAL_DAY -> OwlReadingPortugalDay
        Occasion.ASSUMPTION -> OwlReadingAssumption
        Occasion.REPUBLIC_DAY -> OwlReadingRepublicDay
        Occasion.ALL_SAINTS -> OwlReadingAllSaints
        Occasion.RESTORATION_DAY -> OwlReadingRestorationDay
        Occasion.IMMACULATE_CONCEPTION -> OwlReadingImmaculateConception
    }
