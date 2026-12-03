package app.readyin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

/** A slim slider: 4 dp track, small round thumb. Calls [onValueChangeFinished] when the finger lifts. */
@Composable
fun ThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: () -> Unit = {},
) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = LocalReaderColors.current.guide
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    val span = valueRange.endInclusive - valueRange.start
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Canvas(
        modifier.fillMaxWidth().height(28.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                setProgress { v -> change(v.coerceIn(valueRange)); finish(); true }
            }
            .pointerInput(valueRange) {
                val pad = 10.dp.toPx()
                fun at(x: Float) = valueRange.start + ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * span
                detectTapGestures(onTap = { change(at(it.x)); finish() })
            }
            .pointerInput(valueRange) {
                val pad = 10.dp.toPx()
                fun at(x: Float) = valueRange.start + ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * span
                detectHorizontalDragGestures(
                    onDragStart = { change(at(it.x)) },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                    onHorizontalDrag = { c, _ -> change(at(c.position.x)) },
                )
            },
    ) {
        val pad = 10.dp.toPx()
        val h = 4.dp.toPx()
        val cy = size.height / 2f
        val w = size.width - 2 * pad
        val r = CornerRadius(h / 2f)
        drawRoundRect(inactive, Offset(pad, cy - h / 2f), Size(w, h), r)
        drawRoundRect(active, Offset(pad, cy - h / 2f), Size(w * fraction, h), r)
        drawCircle(active, 8.dp.toPx(), Offset(pad + w * fraction, cy))
    }
}
