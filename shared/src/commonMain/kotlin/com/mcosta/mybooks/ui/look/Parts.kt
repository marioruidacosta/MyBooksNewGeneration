package com.mcosta.mybooks.ui.look

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mcosta.mybooks.data.Look
import com.mcosta.mybooks.ui.theme.LocalLookStyle
import com.mcosta.mybooks.ui.theme.LookStyle

/*
 * Material's parts, drawn in the look. They have Material's names and are used in its place: a screen imports them from here
 * instead of from androidx.compose.material3, and stays as it was. In Classic and the wallpaper's colours (no LookStyle) each
 * is Material's own, unchanged.
 */

/** The page's colours, where a bar's are used around ([InBar]): what opens from a bar is drawn in the page's. */
private val LocalPageScheme = staticCompositionLocalOf<ColorScheme?> { null }

/** The look's top bar as Material's roles: whatever stands in it, a button or a label, takes the bar's colours. */
@Composable
internal fun InBar(style: LookStyle, content: @Composable () -> Unit) {
    val page = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalPageScheme provides page) {
        MaterialTheme(
            page.copy(
                primary = style.onBar, onPrimary = style.bar, secondary = style.onBar, tertiary = style.onBar, onSurface = style.onBar, onSurfaceVariant = style.onBar,
                onBackground = style.onBar, surface = style.bar, background = style.bar, error = style.barError, outline = style.onBar.copy(alpha = 0.6f),
            ),
            content = content,
        )
    }
}

@Composable
private fun OnPage(content: @Composable () -> Unit) {
    val page = LocalPageScheme.current
    if (page == null) content()
    else CompositionLocalProvider(LocalPageScheme provides null) { MaterialTheme(page) { CompositionLocalProvider(LocalContentColor provides page.onSurface, content = content) } }
}

private fun LookStyle.frame(): BorderStroke? = if (cardLine > 0.dp) BorderStroke(cardLine, cardLineColour) else null

/** The finer line inside a card's own. */
private fun Modifier.innerFrame(style: LookStyle): Modifier = if (style.innerFrameInset == 0.dp) this else drawWithContent {
    drawContent()
    val inset = (style.cardLine + style.innerFrameInset).toPx() + 0.5f.dp.toPx()
    drawRoundRect(
        style.innerFrame, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset),
        CornerRadius((style.card.toPx() - inset).coerceAtLeast(0f)), Stroke(1.dp.toPx()),
    )
}

/** A card's paper, corners and frame, for what isn't a Material card. */
@Composable
fun Modifier.lookCard(style: LookStyle, shape: Shape = RoundedCornerShape(style.card)): Modifier =
    clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow).then(style.frame()?.let { Modifier.border(it, shape) } ?: Modifier).innerFrame(style)

@Composable
private fun LookCard(style: LookStyle, modifier: Modifier, onClick: (() -> Unit)?, corners: Shape? = null, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = corners ?: RoundedCornerShape(style.card)
    val colors = CardDefaults.cardColors(scheme.surfaceContainerLow, scheme.onSurface)
    val elevation = CardDefaults.cardElevation(if (style.cardLine == 0.dp) 2.dp else 0.dp)
    val framed = modifier.innerFrame(style)
    if (onClick == null) androidx.compose.material3.Card(framed, shape, colors, elevation, style.frame(), content)
    else androidx.compose.material3.Card(onClick, framed, shape = shape, colors = colors, elevation = elevation, border = style.frame(), content = content)
}

@Composable
fun Card(modifier: Modifier = Modifier, colors: CardColors? = null, shape: Shape? = null, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) androidx.compose.material3.Card(modifier, colors = colors ?: CardDefaults.cardColors(), content = content) else LookCard(style, modifier, null, shape, content)
}

@Composable
fun OutlinedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) androidx.compose.material3.OutlinedCard(modifier, content = content) else LookCard(style, modifier, null, content = content)
}

@Composable
fun OutlinedCard(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) androidx.compose.material3.OutlinedCard(onClick, modifier, content = content) else LookCard(style, modifier, onClick, content = content)
}

@Composable
fun ElevatedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) androidx.compose.material3.ElevatedCard(modifier, content = content) else LookCard(style, modifier, null, content = content)
}

@Composable
fun ElevatedCard(onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape? = null, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) androidx.compose.material3.ElevatedCard(onClick, modifier, content = content) else LookCard(style, modifier, onClick, shape, content)
}

/** A button in the look. A disabled one is faint, but in Ink, where nothing is grey, dashed and in italics. */
@Composable
private fun LookButton(
    style: LookStyle, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, shape: Shape?, back: Brush, ink: Color, line: BorderStroke?, padding: PaddingValues,
    content: @Composable RowScope.() -> Unit,
) {
    val corners = shape ?: RoundedCornerShape(style.buttonCorner)
    val scheme = MaterialTheme.colorScheme
    val dashed = !enabled && style.look == Look.INK
    val drawn = when {
        dashed -> Modifier.drawWithContent {
            drawContent()
            val w = 2.dp.toPx()
            drawRect(Color.Black, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * w, 2 * w))))
        }
        !enabled -> Modifier.background(scheme.onSurface.copy(alpha = 0.12f), corners)
        line == null -> Modifier.background(back, corners)
        else -> Modifier.background(back, corners).border(line, corners)
    }
    val text = if (dashed) TextStyle(fontStyle = FontStyle.Italic) else TextStyle.Default
    CompositionLocalProvider(LocalContentColor provides if (enabled || dashed) ink.takeIf { enabled } ?: Color.Black else scheme.onSurface.copy(alpha = 0.6f)) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge.merge(text)) {
            Row(
                modifier.minimumInteractiveComponentSize().clip(corners).then(drawn).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    .defaultMinSize(ButtonDefaults.MinWidth, ButtonDefaults.MinHeight).padding(padding),
                Arrangement.Center, Alignment.CenterVertically, content,
            )
        }
    }
}

@Composable
fun Button(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null, colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit,
) {
    val style = LocalLookStyle.current
    if (style == null) {
        androidx.compose.material3.Button(onClick, modifier, enabled, shape ?: ButtonDefaults.shape, colors ?: ButtonDefaults.buttonColors(), contentPadding = contentPadding, content = content)
    } else {
        // Reading Room's are brass: lit from above, with a darker rim.
        val brass = colors == null && style.look == Look.READING_ROOM
        LookButton(
            style, onClick, modifier, enabled, shape,
            if (brass) Brush.verticalGradient(listOf(Color(0xFFE6BD6C), style.button)) else SolidColor(colors?.containerColor ?: style.button),
            colors?.contentColor ?: style.onButton, if (brass) BorderStroke(1.5.dp, Color(0xFF8F6A28)) else null, contentPadding, content,
        )
    }
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape? = null, colors: ButtonColors? = null, border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit,
) {
    val style = LocalLookStyle.current
    if (style == null) {
        androidx.compose.material3.OutlinedButton(
            onClick, modifier, enabled, shape ?: ButtonDefaults.outlinedShape, colors ?: ButtonDefaults.outlinedButtonColors(),
            border = border ?: ButtonDefaults.outlinedButtonBorder(enabled), contentPadding = contentPadding, content = content,
        )
    } else {
        val scheme = MaterialTheme.colorScheme
        // On Card Catalogue's grey green a button is a piece of its cards' paper. One with its own line stands on a colour of its own: a quote's cloth.
        val back = colors?.containerColor?.takeIf { it.alpha > 0f } ?: if (style.look == Look.CARD_CATALOGUE && border == null) scheme.surfaceContainerLow else Color.Transparent
        LookButton(style, onClick, modifier, enabled, shape, SolidColor(back), colors?.contentColor ?: scheme.primary, border ?: style.buttonLine(scheme), contentPadding, content)
    }
}

/** The line round a button or a field: 2 dp in the looks drawn with a heavy line, else 1.5. */
internal fun LookStyle.buttonLine(scheme: ColorScheme) = BorderStroke(if (look == Look.PAPERBACK || look == Look.INK) 2.dp else 1.5.dp, scheme.outline)

@Composable
fun FilledTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) androidx.compose.material3.FilledTonalButton(onClick, modifier, enabled, content = content)
    else MaterialTheme.colorScheme.let { LookButton(style, onClick, modifier, enabled, null, SolidColor(it.primaryContainer), it.onPrimaryContainer, null, ButtonDefaults.ContentPadding, content) }
}

/** A segmented button's corners at [index] of [count]: the look's buttons', or Material's. */
@Composable
fun segmentShape(index: Int, count: Int): Shape {
    val style = LocalLookStyle.current ?: return SegmentedButtonDefaults.itemShape(index, count)
    return SegmentedButtonDefaults.itemShape(index, count, RoundedCornerShape(style.buttonCorner))
}

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier, dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null, title: @Composable (() -> Unit)? = null, text: @Composable (() -> Unit)? = null, properties: DialogProperties = DialogProperties(),
) {
    val style = LocalLookStyle.current
    if (style == null) {
        androidx.compose.material3.AlertDialog(onDismissRequest, confirmButton, modifier, dismissButton, icon, title, text, properties = properties)
    } else {
        OnPage {
            val scheme = MaterialTheme.colorScheme
            androidx.compose.material3.AlertDialog(
                onDismissRequest, confirmButton, modifier.framed(style, style.card), dismissButton, icon, title, text, properties = properties,
                containerColor = scheme.surfaceContainerLow, iconContentColor = scheme.primary, tonalElevation = 0.dp,
            )
        }
    }
}

/** A window drawn by hand, as [AlertDialog] would be: the look's card in its line, or Material's own. */
@Composable
fun DialogCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) Surface(modifier, AlertDialogDefaults.shape, AlertDialogDefaults.containerColor, tonalElevation = AlertDialogDefaults.TonalElevation, content = content)
    else OnPage { Surface(modifier.framed(style, style.card), RoundedCornerShape(style.card), MaterialTheme.colorScheme.surfaceContainerLow, content = content) }
}

/** The window round a calendar; its [colors] are for the calendar inside it too. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, dismissButton: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.(colors: DatePickerColors) -> Unit,
) {
    val style = LocalLookStyle.current
    if (style == null) {
        androidx.compose.material3.DatePickerDialog(onDismissRequest, confirmButton, dismissButton = dismissButton) { content(DatePickerDefaults.colors()) }
    } else {
        OnPage {
            val colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            androidx.compose.material3.DatePickerDialog(
                onDismissRequest, confirmButton, Modifier.framed(style, style.card), dismissButton, RoundedCornerShape(style.card), tonalElevation = 0.dp, colors = colors,
            ) { content(colors) }
        }
    }
}

private fun Modifier.framed(style: LookStyle, corner: Dp) = (style.frame()?.let { border(it, RoundedCornerShape(corner)) } ?: this).innerFrame(style)

@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, containerColor: Color = Color.Unspecified, content: @Composable ColumnScope.() -> Unit) {
    val style = LocalLookStyle.current
    if (style == null) {
        androidx.compose.material3.DropdownMenu(
            expanded, onDismissRequest, modifier, containerColor = if (containerColor == Color.Unspecified) androidx.compose.material3.MenuDefaults.containerColor else containerColor, content = content,
        )
    } else {
        OnPage {
            androidx.compose.material3.DropdownMenu(
                expanded, onDismissRequest, modifier, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp, border = style.frame(), content = content,
            )
        }
    }
}

/** A field's label interrupts the line, and the field with it: below the line it gets the field's colour back. */
@Composable
private fun OnField(field: Color, label: @Composable () -> Unit) = Box(
    Modifier.drawBehind {
        val beside = 4.dp.toPx()
        drawRect(field, Offset(-beside, size.height / 2), Size(size.width + 2 * beside, size.height / 2))
    },
) { label() }

/** A text field on the look's field colour, with its line and corners. */
@Composable
fun OutlinedTextField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, readOnly: Boolean = false, textStyle: TextStyle? = null,
    label: @Composable (() -> Unit)? = null, placeholder: @Composable (() -> Unit)? = null, leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null, prefix: @Composable (() -> Unit)? = null, suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null, isError: Boolean = false, visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default, singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE, minLines: Int = 1, shape: Shape? = null,
) {
    val style = LocalLookStyle.current
    val field = MaterialTheme.colorScheme.surfaceContainerLowest
    androidx.compose.material3.OutlinedTextField(
        value, onValueChange, modifier, enabled, readOnly, textStyle ?: androidx.compose.material3.LocalTextStyle.current,
        if (style == null || label == null) label else ({ OnField(field, label) }), placeholder, leadingIcon, trailingIcon, prefix,
        suffix, supportingText, isError, visualTransformation, keyboardOptions, keyboardActions, singleLine, maxLines, minLines,
        shape = shape ?: OutlinedTextFieldDefaults.shape,
        colors = if (style == null) OutlinedTextFieldDefaults.colors()
        else OutlinedTextFieldDefaults.colors(focusedContainerColor = field, unfocusedContainerColor = field, errorContainerColor = field, disabledContainerColor = field),
    )
}
