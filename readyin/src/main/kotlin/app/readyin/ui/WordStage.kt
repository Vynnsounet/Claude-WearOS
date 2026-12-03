package app.readyin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

private class WordLayout(val left: TextLayoutResult, val pivot: TextLayoutResult, val right: TextLayoutResult, val sizePx: Float)

private fun layoutWord(measurer: TextMeasurer, text: String, pivot: Int, family: FontFamily, sizePx: Float, halfWidth: Float, density: Float): WordLayout {
    val p = pivot.coerceIn(0, (text.length - 1).coerceAtLeast(0))
    val left = text.substring(0, p)
    val mid = if (text.isEmpty()) "" else text[p].toString()
    val right = if (text.isEmpty()) "" else text.substring(p + 1)
    var size = sizePx
    var result: WordLayout? = null
    // Long words shrink so both halves always fit on either side of the pivot.
    repeat(3) {
        val style = TextStyle(fontFamily = family, fontSize = (size / density).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) })
        val c = Constraints()
        val l = measurer.measure(left, style, softWrap = false, maxLines = 1, constraints = c)
        val m = measurer.measure(mid, style, softWrap = false, maxLines = 1, constraints = c)
        val r = measurer.measure(right, style, softWrap = false, maxLines = 1, constraints = c)
        result = WordLayout(l, m, r, size)
        val need = maxOf(l.size.width, r.size.width) + m.size.width / 2f
        if (need <= halfWidth) return result!!
        size *= (halfWidth / need) * 0.98f
    }
    return result!!
}

/**
 * One word with its pivot letter locked to the horizontal centre, between two guide rules with
 * a small tick above and below the pivot (the layout of the reference video).
 */
@Composable
fun WordCanvas(
    text: String,
    pivot: Int,
    pivotColor: Color,
    family: FontFamily,
    fontSizeSp: Float,
    guides: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalReaderColors.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current.density
    BoxWithConstraints(modifier.semantics { contentDescription = text }) {
        val widthPx = constraints.maxWidth.toFloat()
        val layout = remember(text, pivot, family, fontSizeSp, widthPx, density) {
            layoutWord(measurer, text, pivot, family, fontSizeSp * density, widthPx / 2f - 16f * density, density)
        }
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val l = layout
            val boxH = l.sizePx * 1.25f
            val textTop = cy - l.pivot.size.height / 2f
            val pw = l.pivot.size.width
            if (guides) {
                val stroke = 1.5.dp.toPx()
                val tick = l.sizePx * 0.32f
                val top = cy - boxH
                val bottom = cy + boxH
                drawLine(colors.guide, Offset(0f, top), Offset(size.width, top), stroke)
                drawLine(colors.guide, Offset(0f, bottom), Offset(size.width, bottom), stroke)
                drawLine(colors.guide, Offset(cx, top), Offset(cx, top + tick), stroke * 1.4f)
                drawLine(colors.guide, Offset(cx, bottom - tick), Offset(cx, bottom), stroke * 1.4f)
            }
            drawText(l.left, colors.fg, Offset(cx - pw / 2f - l.left.size.width, textTop))
            drawText(l.pivot, pivotColor, Offset(cx - pw / 2f, textTop))
            drawText(l.right, colors.fg, Offset(cx + pw / 2f, textTop))
        }
    }
}
