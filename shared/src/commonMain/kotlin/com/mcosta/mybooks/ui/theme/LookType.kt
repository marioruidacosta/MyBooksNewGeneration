package com.mcosta.mybooks.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.resources.Res
import com.mcosta.mybooks.resources.albert_sans
import com.mcosta.mybooks.resources.alegreya_sans_bold
import com.mcosta.mybooks.resources.alegreya_sans_medium
import com.mcosta.mybooks.resources.alegreya_sans_regular
import com.mcosta.mybooks.resources.archivo
import com.mcosta.mybooks.resources.courier_prime_bold
import com.mcosta.mybooks.resources.courier_prime_regular
import com.mcosta.mybooks.resources.eb_garamond
import com.mcosta.mybooks.resources.eb_garamond_italic
import com.mcosta.mybooks.resources.figtree
import com.mcosta.mybooks.resources.literata
import com.mcosta.mybooks.resources.literata_italic
import com.mcosta.mybooks.resources.marcellus
import com.mcosta.mybooks.resources.source_serif
import com.mcosta.mybooks.resources.source_serif_italic
import com.mcosta.mybooks.resources.zilla_slab_bold
import com.mcosta.mybooks.resources.zilla_slab_regular
import com.mcosta.mybooks.resources.zilla_slab_semibold
import org.jetbrains.compose.resources.FontResource
import org.jetbrains.compose.resources.Font as ResourceFont

/** A look's typefaces, the website's (web/src/looks.css). They are cut to Latin letters; the licences are in composeResources/files/font-licences.txt. */
@Immutable
class LookFonts(
    /** Headings: one weight, whichever is asked for, so none is ever smeared into a false bold. */
    val head: FontFamily,
    /** The headings' typeface at its true weights, for longer text set in it (a quote). */
    val serif: FontFamily,
    val body: FontFamily,
    /** The largest headings and the app's name, where the look has a cut of its own for them. */
    val poster: FontFamily = head,
    /** Facts typed on a card (Card Catalogue). */
    val typed: FontFamily = body,
    val spacing: TextUnit = 0.sp,
    val posterSpacing: TextUnit = spacing,
    val textWeight: FontWeight = FontWeight.Normal,
    /** How much larger than Material's its text is set: some typefaces are small for their size. */
    val scale: Float = 1f,
)

/** The look's typefaces, or null in Classic and the wallpaper's colours, which have the phone's own. */
val LocalLookFonts = staticCompositionLocalOf<LookFonts?> { null }

@OptIn(ExperimentalTextApi::class)
@Composable
private fun variable(resource: FontResource, weight: Int, declared: Int = weight, style: FontStyle = FontStyle.Normal, width: Float? = null): Font = ResourceFont(
    resource, FontWeight(declared), style,
    if (width == null) FontVariation.Settings(FontVariation.weight(weight)) else FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

/** One weight of [resource], whatever weight is asked for. */
@Composable
private fun oneWeight(resource: FontResource, weight: Int, width: Float? = null) = FontFamily(variable(resource, weight, 400, width = width), variable(resource, weight, 700, width = width))

/** The weights the app uses, of a typeface that has them all. */
@Composable
private fun weights(resource: FontResource, italic: FontResource? = null) = FontFamily(
    listOf(400, 500, 600, 700, 800).map { variable(resource, it) } +
        (if (italic == null) emptyList() else listOf(400, 700).map { variable(italic, it, style = FontStyle.Italic) }),
)

@Composable
internal fun lookFonts(look: Look): LookFonts? = when (look) {
    Look.LIBRAVIO -> LookFonts(oneWeight(Res.font.literata, 650), weights(Res.font.literata, Res.font.literata_italic), weights(Res.font.figtree), spacing = (-0.015).em)
    Look.READING_ROOM -> LookFonts(
        oneWeight(Res.font.eb_garamond, 600), weights(Res.font.eb_garamond, Res.font.eb_garamond_italic),
        FontFamily(
            ResourceFont(Res.font.alegreya_sans_regular, FontWeight.Normal), ResourceFont(Res.font.alegreya_sans_medium, FontWeight.Medium),
            ResourceFont(Res.font.alegreya_sans_bold, FontWeight.Bold),
        ),
        scale = 1.0625f,
    )
    Look.AZULEJO -> FontFamily(ResourceFont(Res.font.marcellus, FontWeight.Normal), ResourceFont(Res.font.marcellus, FontWeight.Bold)).let { LookFonts(it, it, weights(Res.font.albert_sans)) }
    Look.CARD_CATALOGUE -> {
        val bold = ResourceFont(Res.font.zilla_slab_bold, FontWeight.Bold)
        val text = FontFamily(ResourceFont(Res.font.zilla_slab_regular, FontWeight.Normal), ResourceFont(Res.font.zilla_slab_semibold, FontWeight.SemiBold), bold)
        LookFonts(
            FontFamily(ResourceFont(Res.font.zilla_slab_bold, FontWeight.Normal), bold), text, text,
            typed = FontFamily(ResourceFont(Res.font.courier_prime_regular, FontWeight.Normal), ResourceFont(Res.font.courier_prime_bold, FontWeight.Bold)),
            scale = 1.04f,
        )
    }
    Look.PAPERBACK -> LookFonts(
        oneWeight(Res.font.archivo, 800), weights(Res.font.archivo), weights(Res.font.archivo), poster = oneWeight(Res.font.archivo, 900, width = 84f),
        spacing = (-0.025).em, posterSpacing = (-0.02).em,
    )
    Look.INK -> weights(Res.font.source_serif, Res.font.source_serif_italic).let {
        LookFonts(oneWeight(Res.font.source_serif, 900), it, it, spacing = (-0.02).em, textWeight = FontWeight(450), scale = 1.03f)
    }
    Look.CLASSIC, Look.CLASSIC_LIGHT, Look.CLASSIC_DARK, Look.WALLPAPER -> null
}

/** Classic's and the wallpaper's: headings and titles in the phone's serif typeface; body text stays sans-serif. */
private val BookTypography = Typography().run {
    fun TextStyle.serif() = copy(fontFamily = FontFamily.Serif)
    copy(
        displayLarge = displayLarge.serif(), displayMedium = displayMedium.serif(), displaySmall = displaySmall.serif(),
        headlineLarge = headlineLarge.serif(), headlineMedium = headlineMedium.serif(), headlineSmall = headlineSmall.serif(),
        titleLarge = titleLarge.serif(), titleMedium = titleMedium.serif(),
    )
}

/** Material's sizes in the look's typefaces. */
@Composable
internal fun lookTypography(fonts: LookFonts?): Typography = if (fonts == null) BookTypography else remember(fonts) {
    Typography().run {
        fun TextStyle.sized() = copy(fontSize = fontSize * fonts.scale, lineHeight = lineHeight * fonts.scale)
        fun TextStyle.poster() = sized().copy(fontFamily = fonts.poster, letterSpacing = fonts.posterSpacing)
        fun TextStyle.head() = sized().copy(fontFamily = fonts.head, letterSpacing = fonts.spacing)
        fun TextStyle.text() = sized().copy(fontFamily = fonts.body, fontWeight = fonts.textWeight, letterSpacing = 0.sp)
        fun TextStyle.label() = sized().copy(fontFamily = fonts.body, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
        copy(
            displayLarge = displayLarge.poster(), displayMedium = displayMedium.poster(), displaySmall = displaySmall.poster(),
            headlineLarge = headlineLarge.poster(), headlineMedium = headlineMedium.poster(), headlineSmall = headlineSmall.poster(),
            titleLarge = titleLarge.head(), titleMedium = titleMedium.head(), titleSmall = titleSmall.label(),
            bodyLarge = bodyLarge.text(), bodyMedium = bodyMedium.text(), bodySmall = bodySmall.text(),
            labelLarge = labelLarge.label(), labelMedium = labelMedium.label(), labelSmall = labelSmall.label(),
        )
    }
}

/** The headings' typeface where text sets its own size: the look's, or the phone's serif. */
val headFamily: FontFamily @Composable get() = LocalLookFonts.current?.head ?: FontFamily.Serif

/** The headings' typeface at its true weights, for longer text (a quote): the look's, or the phone's serif. */
val serifFamily: FontFamily @Composable get() = LocalLookFonts.current?.serif ?: FontFamily.Serif
