package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

const val OWL_MASCOT_TAG = "owl-mascot"

/** The reading owl, Libravio's mascot, above an empty screen's words. Decoration only: screen readers skip it. */
@Composable
fun OwlMascot(modifier: Modifier = Modifier) {
    Image(OwlReading, contentDescription = null, modifier = modifier.size(96.dp).testTag(OWL_MASCOT_TAG))
}
