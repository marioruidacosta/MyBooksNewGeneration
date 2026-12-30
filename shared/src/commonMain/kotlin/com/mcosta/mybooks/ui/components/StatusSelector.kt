package com.mcosta.mybooks.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mcosta.mybooks.domain.ReadingStatus
import com.mcosta.mybooks.ui.library.label
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.ui.look.OutlinedButton
import com.mcosta.mybooks.ui.look.segmentShape

/**
 * Reading / To read / Read / To buy segmented buttons, with Did not finish as wide as all of them below (five don't fit side
 * by side on a phone). A Read book was finished, so there it isn't offered.
 */
@Composable
fun StatusSelector(status: ReadingStatus, onChange: (ReadingStatus) -> Unit, modifier: Modifier = Modifier) {
    val options = ReadingStatus.entries - ReadingStatus.DID_NOT_FINISH
    // Only a tap glides the highlight: a status that arrives with the book (opening Edit) just shows.
    var tapped by remember { mutableStateOf(false) }
    Column(modifier) {
        BoxWithConstraints {
            // On a narrow phone the tick would push "Reading" out of its button: the colour says it there.
            val room = maxWidth >= 368.dp
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { i, option ->
                    // The highlight glides to the new choice: each segment's colour follows its own 0..1 selection.
                    val gliding = selectionProgress(status == option)
                    val selected = if (tapped) gliding else if (status == option) 1f else 0f
                    val active = MaterialTheme.colorScheme.secondaryContainer
                    val inactive = MaterialTheme.colorScheme.surface
                    SegmentedButton(
                        selected = status == option,
                        onClick = { tapped = true; onChange(option) },
                        shape = segmentShape(i, options.size),
                        modifier = Modifier.testTag("status-${option.name}").semantics { this[SelectionWeight] = selected },
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = lerp(inactive, active, selected),
                            inactiveContainerColor = lerp(inactive, active, selected),
                        ),
                        icon = { if (room) SegmentedButtonDefaults.Icon(status == option) },
                        label = { SegmentLabel(option.label()) },
                    )
                }
            }
        }
        if (status != ReadingStatus.READ) {
            val stopped = status == ReadingStatus.DID_NOT_FINISH
            val gliding = selectionProgress(stopped)
            val colors = MaterialTheme.colorScheme
            val selected = if (tapped) gliding else if (stopped) 1f else 0f
            OutlinedButton(
                onClick = { tapped = true; onChange(ReadingStatus.DID_NOT_FINISH) },
                modifier = Modifier.fillMaxWidth().testTag("status-${ReadingStatus.DID_NOT_FINISH.name}")
                    .semantics { this.selected = stopped; this[SelectionWeight] = selected },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = lerp(colors.surface, colors.secondaryContainer, selected),
                    contentColor = if (stopped) colors.onSecondaryContainer else colors.onSurface,
                ),
                // The line of the buttons above it.
                border = BorderStroke(SegmentedButtonDefaults.BorderWidth, colors.outline),
            ) {
                if (stopped) Icon(Icons.Filled.Check, contentDescription = null, Modifier.padding(end = 8.dp).size(SegmentedButtonDefaults.IconSize))
                Text(ReadingStatus.DID_NOT_FINISH.label())
            }
        }
    }
}

/** What a segmented button says: always one line, in its middle. */
@Composable
internal fun SegmentLabel(text: String) = Text(text, Modifier.wrapContentWidth(unbounded = true), maxLines = 1, softWrap = false)
