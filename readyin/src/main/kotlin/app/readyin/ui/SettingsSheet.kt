package app.readyin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.readyin.AppViewModel
import app.readyin.R
import app.readyin.data.FontChoice
import app.readyin.data.HighlightPalette
import app.readyin.data.Settings
import app.readyin.data.ThemeMode
import app.readyin.model.Tokenizer
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val s by vm.settings.collectAsState()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall)

            Header(R.string.section_look)
            Preview(s)
            Spacer(Modifier.height(10.dp))
            Label(R.string.theme)
            ChipRow(
                listOf(
                    ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.PAPER to R.string.theme_paper, ThemeMode.LIGHT to R.string.theme_light,
                    ThemeMode.NIGHT to R.string.theme_night, ThemeMode.BLACK to R.string.theme_black,
                ),
                s.theme,
            ) { v -> vm.updateSettings { copy(theme = v) } }
            Label(R.string.font)
            ChipRow(listOf(FontChoice.SERIF to R.string.font_serif, FontChoice.SANS to R.string.font_sans, FontChoice.MONO to R.string.font_mono), s.font) { v ->
                vm.updateSettings { copy(font = v) }
            }
            Label(R.string.text_size, "${(s.fontScale * 100).roundToInt()}%")
            ThinSlider(s.fontScale, { v -> vm.updateSettings { copy(fontScale = (v * 20).roundToInt() / 20f) } }, valueRange = 0.7f..1.6f)
            Label(R.string.highlight_colors)
            Swatches(s.highlight) { list -> vm.updateSettings { copy(highlight = list) } }
            Text(stringResource(R.string.highlight_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SwitchRow(R.string.show_guides, s.guides) { v -> vm.updateSettings { copy(guides = v) } }

            Header(R.string.section_reading)
            Label(R.string.pacing, "${(s.pacing * 100).roundToInt()}%")
            ThinSlider(s.pacing, { v -> vm.updateSettings { copy(pacing = (v * 10).roundToInt() / 10f) } }, valueRange = 0f..1.5f)
            Text(stringResource(R.string.pacing_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Label(R.string.countdown, stringResource(R.string.seconds, s.countdownSeconds))
            ThinSlider(s.countdownSeconds.toFloat(), { v -> vm.updateSettings { copy(countdownSeconds = v.roundToInt()) } }, valueRange = 0f..6f)
            Label(R.string.chapter_pause, stringResource(R.string.seconds, s.chapterPauseSeconds))
            ThinSlider(s.chapterPauseSeconds.toFloat(), { v -> vm.updateSettings { copy(chapterPauseSeconds = v.roundToInt()) } }, valueRange = 0f..10f)
            Label(R.string.section_pause, stringResource(R.string.seconds, s.sectionPauseSeconds))
            ThinSlider(s.sectionPauseSeconds.toFloat(), { v -> vm.updateSettings { copy(sectionPauseSeconds = v.roundToInt()) } }, valueRange = 0f..10f)
            Label(R.string.image_pause)
            ChipRow(
                listOf(0, 3, 5, 10, 20).map { it to 0 }, s.imagePauseSeconds,
                labelOf = { v -> if (v == 0) stringResource(R.string.image_tap) else stringResource(R.string.seconds, v) },
            ) { v -> vm.updateSettings { copy(imagePauseSeconds = v) } }
            SwitchRow(R.string.show_context, s.showContextWhenPaused) { v -> vm.updateSettings { copy(showContextWhenPaused = v) } }

            Header(R.string.section_screen)
            SwitchRow(R.string.keep_screen_on, s.keepScreenOn) { v -> vm.updateSettings { copy(keepScreenOn = v) } }
            SwitchRow(R.string.immersive, s.immersive) { v -> vm.updateSettings { copy(immersive = v) } }
        }
    }
}

@Composable
private fun Header(res: Int) {
    Spacer(Modifier.height(22.dp))
    Text(stringResource(res).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.4.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Label(res: Int, value: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(res), style = MaterialTheme.typography.bodyLarge)
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(res: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(res), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(options: List<Pair<T, Int>>, selected: T, labelOf: @Composable (T) -> String = { "" }, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, res) in options) {
            FilterChip(
                selected = value == selected, onClick = { onSelect(value) },
                label = { Text(if (res != 0) stringResource(res) else labelOf(value)) },
            )
        }
    }
}

/** Multi-select palette: the order of selection is the order the colours cycle through. */
@Composable
private fun Swatches(selected: List<Int>, onChange: (List<Int>) -> Unit) {
    val colors = LocalReaderColors.current
    FlowRow(Modifier.padding(top = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (c in HighlightPalette) {
            val order = selected.indexOf(c)
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(c))
                    .border(if (order >= 0) BorderStroke(3.dp, colors.fg) else BorderStroke(1.dp, colors.guide), CircleShape)
                    .clickable {
                        onChange(if (order >= 0) (if (selected.size > 1) selected - c else selected) else selected + c)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (order >= 0 && selected.size > 1) Text("${order + 1}", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Preview(s: Settings) {
    val colors = LocalReaderColors.current
    val words = listOf("rapide", "lecture", "reading", "focus")
    Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(colors.bg).padding(vertical = 14.dp)) {
        words.take(3).forEachIndexed { i, w ->
            WordCanvas(
                w, Tokenizer.pivot(w), Color(s.highlight[i % s.highlight.size]), fontFamilyOf(s.font), 22f * s.fontScale, false,
                Modifier.weight(1f).height((22f * s.fontScale * 2f).dp),
            )
        }
    }
}
