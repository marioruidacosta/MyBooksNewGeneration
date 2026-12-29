package com.mcosta.mybooks.ui.social.clubs

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun line(name: String, path: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    .build()

/** A thumb up or, [turned], down; [chosen] with a light fill. */
private fun thumb(name: String, turned: Boolean, chosen: Boolean): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addGroup(rotate = if (turned) 180f else 0f, pivotX = 12f, pivotY = 12f)
    .addPath(
        addPathNodes(
            "M7.5 11v9H4.3a.8.8 0 0 1-.8-.8v-7.4a.8.8 0 0 1 .8-.8zM7.5 11l4-7.5c1.5 0 2.5 1 2.5 2.5V9.5h4.7a1.8 1.8 0 0 1 1.8 2.1l-1.2 7a1.8 1.8 0 0 1-1.8 1.4h-10",
        ),
        fill = if (chosen) SolidColor(Color.Black) else null, fillAlpha = 0.22f,
        stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
    .clearGroup()
    .build()

/** The clubs' line icons, the same drawings as the website's (ClubUi.tsx). */
internal object ClubIcons {
    val calendar = line("calendar", "M6 5.5h12a2 2 0 0 1 2 2V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7.5a2 2 0 0 1 2-2zM4 10h16M8.5 3.5v4M15.5 3.5v4")
    val pen = line("pen", "M5 19l1-4L16.5 4.5a1.8 1.8 0 0 1 3 3L9 18z")
    val check = line("check", "M4.5 12.5l5 5 10-11")
    val plus = line("plus", "M12 5v14M5 12h14")
    val people = line(
        "people",
        "M9 12a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 19.5c0-3.5 3-5.5 6.5-5.5s6.5 2 6.5 5.5M16 5.2a3.5 3.5 0 0 1 0 6.6M18 14.3c2.2.7 3.5 2.5 3.5 5.2",
    )
    val undo = line("undo", "M9 6L4.5 10.5 9 15M4.5 10.5H15a4.5 4.5 0 0 1 0 9h-3")
    val close = line("close", "M6 6l12 12M18 6L6 18")
    val up = line("up", "M12 19V5M6 11l6-6 6 6")
    val down = line("down", "M12 5v14M6 13l6 6 6-6")
    val forward = line("forward", "M9 5l7 7-7 7")
    val like = thumb("like", turned = false, chosen = false)
    val likeChosen = thumb("like-chosen", turned = false, chosen = true)
    val dislike = thumb("dislike", turned = true, chosen = false)
    val dislikeChosen = thumb("dislike-chosen", turned = true, chosen = true)
    val book = line("book", "M5 5.5A2 2 0 0 1 7 3.5h12v14H7a2 2 0 0 0-2 2zM5 19.5a2 2 0 0 0 2 1h12v-3")
}
