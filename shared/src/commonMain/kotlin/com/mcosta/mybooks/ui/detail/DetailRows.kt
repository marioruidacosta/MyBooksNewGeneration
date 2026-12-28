package com.mcosta.mybooks.ui.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max

/** Label and value per line, in two columns only as wide as their words, so that the block can stand in the middle. */
@Composable
internal fun DetailRows(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodyMedium
    // A wrapped text measures as wide as it was allowed to be: its lines say how wide it is.
    val lines = remember(rows.size) { arrayOfNulls<TextLayoutResult>(rows.size) }
    Layout(
        {
            rows.forEachIndexed { i, (label, value) ->
                Text(label, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, onTextLayout = { lines[i] = it })
            }
        },
        modifier,
    ) { cells, limits ->
        val between = 16.dp.roundToPx()
        val under = 6.dp.roundToPx()
        val room = limits.maxWidth
        val labels = rows.indices.map { cells[it * 2].measure(Constraints(maxWidth = room / 2)) }
        val start = (labels.maxOfOrNull { it.width } ?: 0) + between
        val values = rows.indices.map { cells[it * 2 + 1].measure(Constraints(maxWidth = (room - start).coerceAtLeast(0))) }
        val end = rows.indices.maxOfOrNull { i ->
            lines[i]?.let { text -> ceil((0 until text.lineCount).maxOf(text::getLineRight)).toInt() }?.coerceAtMost(values[i].width) ?: values[i].width
        } ?: 0
        val heights = rows.indices.map { max(labels[it].height, values[it].height) }
        layout((start + end).coerceIn(limits.minWidth, room), (heights.sum() + under * (rows.size - 1).coerceAtLeast(0)).coerceAtLeast(limits.minHeight)) {
            var y = 0
            for (i in rows.indices) {
                labels[i].placeRelative(0, y)
                values[i].placeRelative(start, y)
                y += heights[i] + under
            }
        }
    }
}
