package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.data.Look
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.social.model.Person
import com.mcosta.mybooks.ui.social.PersonAvatar
import com.mcosta.mybooks.ui.social.initials

/** Colours for the pictures of people without a photo, so that they can be told apart on a line. The website's ClubUi.tsx has the same. */
private val TINTS = listOf(Color(0xFF8B4A3B), Color(0xFF33506B), Color(0xFF2F5D50), Color(0xFF5B4A6E), Color(0xFF7A5C2E), Color(0xFF6E4B5A))

/** Someone's colour: always the same one, on every device. */
internal fun tintIndex(id: String): Int = id.sumOf { it.code } % TINTS.size

/** Someone's picture in a club; what is beside it says who they are. */
@Composable
internal fun Face(person: Person, size: Dp, modifier: Modifier = Modifier) = PersonAvatar(
    person.avatarUrl, modifier.clearAndSetSemantics {}, size,
    initials = initials(person.displayName, person.username).take(1), tint = TINTS[tintIndex(person.id)],
)

/** A line of [width] around a picture, in [color]; [gap] away from it. Square where the pictures are (Paperback). */
@Composable
internal fun Modifier.ringed(color: Color, width: Dp, gap: Dp = 0.dp): Modifier {
    val square = LocalLookStyle.current?.look == Look.PAPERBACK
    return drawBehind {
        val out = (gap + width).toPx()
        if (square) drawRect(color, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out)) else drawCircle(color, size.minDimension / 2 + out)
    }
}

private const val MAX_FACES = 5

/** The first members, one over the other, on [around]. The number of members is said beside them. */
@Composable
internal fun Faces(people: List<Person>, around: Color) = Row(horizontalArrangement = Arrangement.spacedBy((-7).dp), verticalAlignment = Alignment.CenterVertically) {
    for (person in people.take(MAX_FACES)) Face(person, 28.dp, Modifier.ringed(around, 2.dp))
}
