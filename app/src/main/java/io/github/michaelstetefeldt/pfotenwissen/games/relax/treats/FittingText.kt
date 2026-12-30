package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.offset

/** Text that gets smaller instead of taking more than [maxLines]: a large font must not push anything off a small screen. */
@Composable
internal fun FittingText(text: String, maxLines: Int, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) {
    // In dp: how small it may get if there is no other way does not depend on the font size of the phone.
    val smallest = with(LocalDensity.current) { 9.dp.toSp() }
    Text(
        text,
        color = color,
        autoSize = SizeWithSomeAir(smallest, style.fontSize),
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        style = style.copy(lineHeight = 1.2.em),
    )
}

/**
 * [TextAutoSize.StepBased] for a slightly narrower line. For the full one it now and then takes a size with which a word is
 * a pixel too wide, above all with a large font: its last letter then wraps into a line that is not shown ("Zug zurüc").
 */
private data class SizeWithSomeAir(val smallest: TextUnit, val largest: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val narrower = constraints.offset(horizontal = -1 - constraints.maxWidth / 50)
        return with(TextAutoSize.StepBased(smallest, largest)) { getFontSize(narrower, text) }
    }
}

/** The same style, but not larger than [size], whatever font size the phone is set to. */
@Composable
internal fun TextStyle.atMost(size: Dp): TextStyle =
    with(LocalDensity.current) { copy(fontSize = min(fontSize.toDp(), size).toSp(), lineHeight = 1.2.em) }

/** How wide [text] gets in one line. That depends on the phone: its font may be a wide one. */
@Composable
internal fun TextStyle.widthOf(text: String): Dp {
    val layout = rememberTextMeasurer().measure(text, this, softWrap = false)
    return with(LocalDensity.current) { layout.size.width.toDp() }
}
