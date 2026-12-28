package com.mcosta.mybooks.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcosta.mybooks.data.Look

/** The parts of the app Paperback gives a colour each: a page opens with a block of it, and progress is drawn in it. */
enum class PageColour(internal val value: Long) {
    HOME(0xFFD33A1F),
    COMMUNITY(0xFF0B6E5A),
    ADD(0xFF1F55C4),
    NEW_BOOKS(0xFF6B3FB5),
    SHELVES(0xFF9A4B00),
}

/** Corners as round as the part is high. */
val Pill = 99.dp

/**
 * What a look has beyond Material's colour roles: its bars and tabs, its main button, its progress, its corners and frames.
 * The six looks have one ([lookStyle]); Classic and the wallpaper's colours don't, and keep Material's parts as they were.
 * The colours are the website's, by its names in web/src/looks.css; how the parts are drawn is in ui/look.
 */
@Immutable
data class LookStyle(
    val look: Look,
    val bar: Color, val onBar: Color, val word: Color, val barError: Color,
    val tabs: Color, val onTabs: Color, val tabOn: Color,
    /** Who is signed in, in the bar. */
    val face: Color, val onFace: Color,
    /** The main button, which in some looks isn't the links' colour. */
    val button: Color, val onButton: Color,
    val progress: Color, val track: Color,
    val gold: Color, val starOn: Color, val heroStar: Color,
    /** The Network view's two kinds of name. */
    val mapAuthor: Color, val mapTag: Color,
    /** The line round what the library's drawings show, and between it, where the look has too few colours to tell it apart. */
    val mapEdge: Color = Color.Unspecified,
    /** Fields, small boxes and pop-up menus. */
    val corner: Dp,
    val card: Dp,
    val buttonCorner: Dp = corner,
    val chip: Dp = corner,
    /** The line round a card, and the finer one inside it, that far in (none when 0). */
    val cardLine: Dp = 0.dp, val cardLineColour: Color = Color.Transparent,
    val innerFrame: Color = Color.Unspecified, val innerFrameInset: Dp = 0.dp,
    /** The line under the top bar and over the tabs. */
    val barLine: Dp = 0.dp, val barLineColour: Color = Color.Transparent,
    /** What the open tab stands on. */
    val tabOnBack: Color = tabs,
    /** This page's colour, where the look has one a page. */
    val page: Color = Color.Unspecified,
) {
    /** This style on a page of [part]: only Paperback changes with it. */
    fun on(part: PageColour): LookStyle = if (look != Look.PAPERBACK) this else Color(part.value).let { copy(page = it, progress = it, tabOnBack = it) }
}

private val LIBRAVIO_LIGHT = LookStyle(
    Look.LIBRAVIO,
    bar = Color(0xFF1F5D5B), onBar = Color(0xFFEAF5F2), word = Color(0xFFFFFFFF), barError = Color(0xFFFFD0D0),
    tabs = Color(0xFF1F5D5B), onTabs = Color(0xFFEAF5F2), tabOn = Color(0xFFFFFFFF),
    face = Color(0xFFF8E9CF), onFace = Color(0xFF5B2A1A), button = Color(0xFFF2B632), onButton = Color(0xFF231503),
    progress = Color(0xFF8F4630), track = Color(0xFFECDCD4), gold = Color(0xFFF2B632), starOn = Color(0xFF8A5A00), heroStar = Color(0xFFF7C64C),
    mapAuthor = Color(0xFF8F4630), mapTag = Color(0xFF1F6FB0),
    corner = 14.dp, card = 20.dp, buttonCorner = Pill, chip = Pill,
)
private val LIBRAVIO_DARK = LookStyle(
    Look.LIBRAVIO,
    bar = Color(0xFF18494A), onBar = Color(0xFFEAF5F2), word = Color(0xFFFFFFFF), barError = Color(0xFFFFD0D0),
    tabs = Color(0xFF18494A), onTabs = Color(0xFFEAF5F2), tabOn = Color(0xFFFFFFFF),
    face = Color(0xFFF8E9CF), onFace = Color(0xFF5B2A1A), button = Color(0xFFF2B632), onButton = Color(0xFF231503),
    progress = Color(0xFFE58D6C), track = Color(0xFF33403F), gold = Color(0xFFF2B632), starOn = Color(0xFFF2B632), heroStar = Color(0xFFF7C64C),
    mapAuthor = Color(0xFFE58D6C), mapTag = Color(0xFF7DB4EA),
    corner = 14.dp, card = 20.dp, buttonCorner = Pill, chip = Pill,
)
private val READING_ROOM = LookStyle(
    Look.READING_ROOM,
    bar = Color(0xFF4A2B1B), onBar = Color(0xFFE8D3AE), word = Color(0xFFF0CF8A), barError = Color(0xFFFFC3B5),
    tabs = Color(0xFF4A2B1B), onTabs = Color(0xFFE8D3AE), tabOn = Color(0xFFFFE3A0),
    face = Color(0xFFE0B45F), onFace = Color(0xFF2A1A08), button = Color(0xFFC4923D), onButton = Color(0xFF1D1304),
    progress = Color(0xFFDCAE5A), track = Color(0xFF0C1A13), gold = Color(0xFFE6BB62), starOn = Color(0xFFE6BB62), heroStar = Color(0xFFEFC873),
    mapAuthor = Color(0xFFD9AC5A), mapTag = Color(0xFF8FB4E0),
    corner = 5.dp, card = 5.dp,
    cardLine = 1.dp, cardLineColour = Color(0xFF6F6338), innerFrame = Color(0xFF4D5236), innerFrameInset = 3.dp,
    barLine = 2.dp, barLineColour = Color(0xFFA67C36),
)
private val AZULEJO = LookStyle(
    Look.AZULEJO,
    bar = Color(0xFF1B49A8), onBar = Color(0xFFEEF4FF), word = Color(0xFFFFFFFF), barError = Color(0xFFFFD9D9),
    tabs = Color(0xFF1B49A8), onTabs = Color(0xFFEEF4FF), tabOn = Color(0xFFFFD76A),
    face = Color(0xFFFFD76A), onFace = Color(0xFF3A2A00), button = Color(0xFF1B49A8), onButton = Color(0xFFFFFFFF),
    progress = Color(0xFFF0A91B), track = Color(0xFFDBE5F5), gold = Color(0xFFF0A91B), starOn = Color(0xFF8F5C00), heroStar = Color(0xFF8F5C00),
    mapAuthor = Color(0xFFB8600B), mapTag = Color(0xFF1B49A8),
    corner = 3.dp, card = 3.dp,
    cardLine = 2.dp, cardLineColour = Color(0xFF1B49A8), innerFrame = Color(0xFF9DB6E2), innerFrameInset = 3.dp,
)
private val CARD_CATALOGUE = LookStyle(
    Look.CARD_CATALOGUE,
    bar = Color(0xFF4A3A2C), onBar = Color(0xFFF4E8CB), word = Color(0xFFFDF0CF), barError = Color(0xFFFFC9C0),
    tabs = Color(0xFF4A3A2C), onTabs = Color(0xFFF4E8CB), tabOn = Color(0xFFFFD98A),
    face = Color(0xFFFDF5DE), onFace = Color(0xFF4A3A2C), button = Color(0xFF24416B), onButton = Color(0xFFFFFFFF),
    progress = Color(0xFF24416B), track = Color(0xFFE3D8B6), gold = Color(0xFFC98A12), starOn = Color(0xFF704800), heroStar = Color(0xFF704800),
    mapAuthor = Color(0xFF9C1622), mapTag = Color(0xFF24416B),
    corner = 4.dp, card = 6.dp,
    barLine = 3.dp, barLineColour = Color(0xFFB08D4F),
)
private val PAPERBACK = LookStyle(
    Look.PAPERBACK,
    bar = Color(0xFFFFFFFF), onBar = Color(0xFF141418), word = Color(0xFF141418), barError = Color(0xFFB8004A),
    tabs = Color(0xFF141418), onTabs = Color(0xFFC9C9D0), tabOn = Color(0xFFFFFFFF), tabOnBack = Color(0xFFD33A1F),
    face = Color(0xFF141418), onFace = Color(0xFFFFFFFF), button = Color(0xFF141418), onButton = Color(0xFFFFFFFF),
    progress = Color(0xFFD33A1F), track = Color(0xFFE4E4E6), gold = Color(0xFFF3B400), starOn = Color(0xFF141418), heroStar = Color(0xFFFFFFFF),
    mapAuthor = Color(0xFFD33A1F), mapTag = Color(0xFF2A55C9),
    corner = 0.dp, card = 0.dp,
    cardLine = 2.dp, cardLineColour = Color(0xFF141418), barLine = 2.dp, barLineColour = Color(0xFF141418),
    page = Color(PageColour.HOME.value),
)
private val INK = LookStyle(
    Look.INK,
    bar = Color(0xFFFFFFFF), onBar = Color(0xFF000000), word = Color(0xFF000000), barError = Color(0xFF000000),
    tabs = Color(0xFFFFFFFF), onTabs = Color(0xFF000000), tabOn = Color(0xFFFFFFFF), tabOnBack = Color(0xFF000000),
    face = Color(0xFF000000), onFace = Color(0xFFFFFFFF), button = Color(0xFF000000), onButton = Color(0xFFFFFFFF),
    progress = Color(0xFF000000), track = Color(0xFFFFFFFF), gold = Color(0xFF000000), starOn = Color(0xFF000000), heroStar = Color(0xFF000000),
    mapAuthor = Color(0xFF000000), mapTag = Color(0xFFFFFFFF), mapEdge = Color(0xFF000000),
    corner = 0.dp, card = 0.dp,
    cardLine = 2.5.dp, cardLineColour = Color.Black, barLine = 4.dp, barLineColour = Color.Black,
)

/** [look]'s own style, or null for Classic and the wallpaper's colours, which have Material's parts. */
fun lookStyle(look: Look, systemDark: Boolean): LookStyle? = when (look) {
    Look.LIBRAVIO -> if (systemDark) LIBRAVIO_DARK else LIBRAVIO_LIGHT
    Look.READING_ROOM -> READING_ROOM
    Look.AZULEJO -> AZULEJO
    Look.CARD_CATALOGUE -> CARD_CATALOGUE
    Look.PAPERBACK -> PAPERBACK
    Look.INK -> INK
    Look.CLASSIC, Look.CLASSIC_LIGHT, Look.CLASSIC_DARK, Look.WALLPAPER -> null
}

/** The ring of [look]'s dot in Settings, round its paper: its top bar's colour, or Classic's accent. Paperback's and Ink's bars are white: their Home's red and their ink. */
fun lookRing(look: Look, systemDark: Boolean): Color {
    val colors = lookColors(look, systemDark)
    val style = lookStyle(look, systemDark) ?: return colors.primary
    return if (style.bar != colors.background) style.bar else style.page.takeOrElse { colors.onBackground }
}

/** The look's own style where the app is drawn, or null: Classic, the wallpaper's colours, and Brainshelf's arcade. */
val LocalLookStyle = staticCompositionLocalOf<LookStyle?> { null }
