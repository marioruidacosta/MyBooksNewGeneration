package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

const val OWL_MASCOT_TAG = "owl-mascot"
const val OWL_TITLE_TAG = "owl-title"

/** The reading owl, Libravio's mascot, above an empty screen's words. Decoration only: screen readers skip it. */
@Composable
fun OwlMascot(modifier: Modifier = Modifier) {
    Image(OwlReading, contentDescription = null, modifier = modifier.size(96.dp).testTag(OWL_MASCOT_TAG))
}

/** The owl's face left of the app's name in the top bar, as on the website. Decoration only: screen readers skip it. */
@Composable
fun OwlTitle(modifier: Modifier = Modifier) {
    Image(OwlFace, contentDescription = null, modifier = modifier.size(32.dp).testTag(OWL_TITLE_TAG))
}
