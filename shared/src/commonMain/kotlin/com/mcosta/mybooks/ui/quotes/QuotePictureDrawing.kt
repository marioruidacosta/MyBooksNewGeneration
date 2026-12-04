package com.mcosta.mybooks.ui.quotes

import com.mcosta.mybooks.APP_NAME
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.asPainter
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.mcosta.mybooks.ui.components.coverColorArgb
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max

private val PAPER = Color(0xFFFBF7F0)
private val INK = Color(0xFF1E1B16)
private val INK_SOFT = Color(0xFF4E473D)
private val MARK = Color(0xFF80776B)
private val ON_CLOTH = Color(0xFFF7F1E6)

/**
 * A book's cover for its quote's picture, or null when it has none or it can't be loaded (the generated one is drawn).
 * A hardware bitmap is fine: the picture is recorded into a GraphicsLayer, which draws on the GPU.
 */
suspend fun loadPictureCover(context: PlatformContext, model: String?): Painter? {
    if (model == null) return null
    return withCoverTimeout {
        val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(model).build())
        (result as? SuccessResult)?.image?.asPainter(context)
    }
}

/** How long a cover may take, as on the website: past that the generated cover is drawn, so sharing never waits on it. */
private const val COVER_TIMEOUT_MS = 6_000L

/** [load]'s cover, or null when it fails or takes longer than six seconds. */
internal suspend fun withCoverTimeout(load: suspend () -> Painter?): Painter? = try {
    withTimeoutOrNull(COVER_TIMEOUT_MS) { load() }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/**
 * The picture is drawn at one pixel per dp and per sp, whatever the phone's screen or its text-size setting (whose large
 * sizes don't scale in a straight line): 54 px is 54 px.
 */
private val PICTURE_DENSITY = Density(1f, 1f)

/** What measures and draws the picture's text, at the picture's own density. */
fun pictureMeasurer(fonts: FontFamily.Resolver): TextMeasurer = TextMeasurer(fonts, PICTURE_DENSITY, LayoutDirection.Ltr)

/** The text style for [px] pixels of the picture. */
private fun style(px: Int, family: FontFamily, color: Color, italic: Boolean = false, weight: FontWeight = FontWeight.Normal) =
    TextStyle(
        fontSize = px.sp,
        fontFamily = family,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontWeight = weight,
        color = color,
    )

private fun styleOf(font: PictureFont, px: Int): TextStyle = when (font) {
    PictureFont.QUOTE -> style(px, FontFamily.Serif, INK)
    PictureFont.TITLE -> style(px, FontFamily.Serif, INK, italic = true, weight = FontWeight.Bold)
    PictureFont.AUTHOR -> style(px, FontFamily.SansSerif, INK_SOFT)
}

/** The width of one line, never wrapped: the layout's lines are the lines drawn. */
private fun TextMeasurer.line(text: String, style: TextStyle) = measure(text, style, softWrap = false, maxLines = 1)

/** Where [item]'s picture is laid out, measured with [measurer] (a [pictureMeasurer]). */
fun layoutFor(item: QuoteItem, measurer: TextMeasurer): QuotePictureLayout =
    layoutQuotePicture(item.quote.text, item.book.title, item.book.authors, item.quote.page) { text, font, size ->
        measurer.line(text, styleOf(font, size.toInt())).size.width.toFloat()
    }

private fun DrawScope.shadowRect(x: Float, y: Float, w: Float, h: Float) {
    drawRect(Color.Black.copy(alpha = 0.10f), Offset(x + 2f, y + 6f), Size(w, h))
    drawRect(Color.Black.copy(alpha = 0.12f), Offset(x + 1f, y + 3f), Size(w, h))
}

/** The cover, cut to the frame's shape (as ContentScale.Crop). */
private fun DrawScope.cover(painter: Painter, x: Float, y: Float, w: Float, h: Float) {
    shadowRect(x, y, w, h)
    val intrinsic = painter.intrinsicSize
    val scale = if (intrinsic.isUnspecified() || intrinsic.width <= 0f || intrinsic.height <= 0f) 1f
    else max(w / intrinsic.width, h / intrinsic.height)
    val drawn = if (scale == 1f && intrinsic.isUnspecified()) Size(w, h) else Size(intrinsic.width * scale, intrinsic.height * scale)
    clipRect(x, y, x + w, y + h) {
        translate(x + (w - drawn.width) / 2, y + (h - drawn.height) / 2) {
            with(painter) { draw(drawn) }
        }
    }
}

private fun Size.isUnspecified() = this == Size.Unspecified

/** The generated cover: the title's cloth colour with the title on it. */
private fun DrawScope.generated(title: String, measurer: TextMeasurer, x: Float, y: Float, w: Float, h: Float) {
    shadowRect(x, y, w, h)
    drawRect(Color(coverColorArgb(title)), Offset(x, y), Size(w, h))
    val text = measurer.measure(
        title,
        style(20, FontFamily.Serif, ON_CLOTH),
        overflow = TextOverflow.Clip,
        maxLines = 7,
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = (w - 16).toInt(), maxHeight = (h - 16).toInt()),
    )
    drawText(text, topLeft = Offset(x + 8, y + 10))
}

/**
 * [item]'s picture recorded into [layer] at exactly 1080 pixels wide: paper, the book's cloth band, the quote, the cover
 * (or the generated one) with the credit, and a small mark. Each line is drawn as the layout made it.
 */
fun drawQuotePicture(layer: GraphicsLayer, item: QuoteItem, layout: QuotePictureLayout, cover: Painter?, measurer: TextMeasurer) {
    val p = QuotePicture
    layer.record(PICTURE_DENSITY, LayoutDirection.Ltr, IntSize(p.WIDTH, layout.height)) {
        drawRect(PAPER)
        drawRect(Color(coverColorArgb(item.book.title)), size = Size(p.WIDTH.toFloat(), p.BAND.toFloat()))

        val quoteStyle = styleOf(PictureFont.QUOTE, layout.quoteSize)
        val quoteLine = layout.quoteSize * p.QUOTE_LINE_HEIGHT.toFloat()
        layout.quoteLines.forEachIndexed { i, line ->
            val text = measurer.line(line, quoteStyle)
            drawText(text, topLeft = Offset(p.MARGIN_X.toFloat(), layout.top + i * quoteLine + (quoteLine - text.size.height) / 2))
        }

        val row = layout.top + layout.quoteLines.size * quoteLine + p.GAP
        val coverX = p.MARGIN_X.toFloat()
        if (cover != null) cover(cover, coverX, row, p.COVER_WIDTH.toFloat(), p.COVER_HEIGHT.toFloat())
        else generated(item.book.title, measurer, coverX, row, p.COVER_WIDTH.toFloat(), p.COVER_HEIGHT.toFloat())

        val titleLine = p.TITLE_SIZE * p.CREDIT_LINE_HEIGHT.toFloat()
        val authorLine = p.AUTHOR_SIZE * p.CREDIT_LINE_HEIGHT.toFloat()
        val textHeight = layout.titleLines.size * titleLine + p.CREDIT_GAP + layout.authorLines.size * authorLine
        val textX = (p.MARGIN_X + p.COVER_WIDTH + p.COVER_GAP).toFloat()
        var y = row + max(0f, (p.COVER_HEIGHT - textHeight) / 2)
        val titleStyle = styleOf(PictureFont.TITLE, p.TITLE_SIZE)
        for (line in layout.titleLines) {
            val text = measurer.line(line, titleStyle)
            drawText(text, topLeft = Offset(textX, y + (titleLine - text.size.height) / 2))
            y += titleLine
        }
        y += p.CREDIT_GAP
        val authorStyle = styleOf(PictureFont.AUTHOR, p.AUTHOR_SIZE)
        for (line in layout.authorLines) {
            val text = measurer.line(line, authorStyle)
            drawText(text, topLeft = Offset(textX, y + (authorLine - text.size.height) / 2))
            y += authorLine
        }

        val mark = measurer.line(APP_NAME, style(p.MARK_SIZE, FontFamily.SansSerif, MARK, weight = FontWeight.SemiBold))
        drawText(
            mark,
            topLeft = Offset(p.WIDTH - p.MARK_INSET - mark.size.width.toFloat(), layout.height - p.MARK_INSET - mark.size.height.toFloat()),
        )
    }
}
