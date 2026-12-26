package com.medipote.app.ui.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.data.Awakening
import com.medipote.app.data.SleepNight
import com.medipote.app.domain.Naps
import com.medipote.app.domain.Reports
import com.medipote.app.domain.Rules
import com.medipote.app.domain.Sleep
import com.medipote.app.domain.SleepReport
import com.medipote.app.ui.components.DateField
import com.medipote.app.ui.components.SectionTitle
import com.medipote.app.ui.components.TimePickerModal
import com.medipote.app.ui.components.capitalized
import com.medipote.app.ui.components.dayMonth
import com.medipote.app.ui.components.hourMinute
import com.medipote.app.ui.stats.BarChart
import com.medipote.app.ui.stats.InsightsCard
import com.medipote.app.ui.stats.PeriodSelector
import com.medipote.app.ui.stats.RankedBars
import com.medipote.app.ui.stats.StatCard
import com.medipote.app.ui.stats.StatTile
import com.medipote.app.ui.stats.decimal
import com.medipote.app.ui.stats.pct
import com.medipote.app.ui.theme.AppTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private val nightTitle = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)
private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRANCE)

/** "Nuit du 11 au 12 novembre" */
fun nightLabel(date: LocalDate): String {
    val before = date.minusDays(1)
    return if (before.month == date.month) "Nuit du ${before.dayOfMonth} au ${date.format(nightTitle)}"
    else "Nuit du ${before.format(nightTitle)} au ${date.format(nightTitle)}"
}

@Composable
private fun sleepColor() = MaterialTheme.colorScheme.primary

/**
 * Awake time must stand out from sleep whatever the accent: the theme's second colour when it is
 * clearly different, else the most different of a few warm and cool alternatives.
 */
@Composable
private fun awakeColor(): androidx.compose.ui.graphics.Color =
    distinctFrom(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)

private val AWAKE_ALTERNATIVES = listOf(0xFFFFB300, 0xFFFB8C00, 0xFF4FC3F7, 0xFFF06292, 0xFF26A69A, 0xFFFFE082)
    .map { androidx.compose.ui.graphics.Color(it) }

/** Perceptual-ish distance between two colours ("redmean"), 0 for the same colour up to about 765. */
internal fun colorDistance(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
    val r1 = a.red * 255f; val g1 = a.green * 255f; val b1 = a.blue * 255f
    val r2 = b.red * 255f; val g2 = b.green * 255f; val b2 = b.blue * 255f
    val rmean = (r1 + r2) / 2f
    val dr = r1 - r2; val dg = g1 - g2; val db = b1 - b2
    return kotlin.math.sqrt((2f + rmean / 256f) * dr * dr + 4f * dg * dg + (2f + (255f - rmean) / 256f) * db * db)
}

internal const val MIN_AWAKE_DISTANCE = 220f

/** [preferred] when it differs enough from [from], else the most different alternative. */
internal fun distinctFrom(from: androidx.compose.ui.graphics.Color, preferred: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color =
    if (colorDistance(from, preferred) >= MIN_AWAKE_DISTANCE) preferred else AWAKE_ALTERNATIVES.maxBy { colorDistance(from, it) }

/** The night from bedtime to waking up: asleep in the accent colour, awake (falling asleep, awakenings) in a second hue. */
@Composable
fun NightTimeline(night: SleepNight, modifier: Modifier = Modifier, height: Int = 22, labels: Boolean = true) {
    val asleep = sleepColor()
    val awake = awakeColor()
    val gapColor = MaterialTheme.colorScheme.surfaceContainerLow
    val segments = remember(night) { Sleep.segments(night) }
    val total = night.inBedMinutes.coerceAtLeast(1)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height.dp)
                .clip(RoundedCornerShape((height / 3).dp))
                .semantics {
                    contentDescription = if (night.noSleep) {
                        "Nuit blanche, au lit ${night.bedtime.format(hourMinute)}, levé ou levée ${night.wakeTime.format(hourMinute)}"
                    } else {
                        "Coucher ${night.bedtime.format(hourMinute)}, réveil ${night.wakeTime.format(hourMinute)}, " +
                            "${night.awakenings.size} réveil(s) dans la nuit"
                    }
                },
        ) {
            if (segments.isEmpty()) return@Canvas
            segments.forEach { seg ->
                val from = java.time.Duration.between(night.bedtime, seg.start).toMinutes().toFloat() / total
                val w = seg.minutes.toFloat() / total
                // Short awakenings stay visible: at least 2 dp wide.
                val width = (size.width * w).coerceAtLeast(if (seg.asleep) 0f else 2.dp.toPx())
                drawRect(if (seg.asleep) asleep else awake, Offset(size.width * from, 0f), Size(width, size.height))
                // A thin line of background on each side keeps an awakening apart from the sleep around it.
                if (!seg.asleep) {
                    val gap = 1.dp.toPx()
                    drawRect(gapColor, Offset(size.width * from - gap, 0f), Size(gap, size.height))
                    drawRect(gapColor, Offset(size.width * from + width, 0f), Size(gap, size.height))
                }
            }
        }
        if (labels) {
            Row(Modifier.fillMaxWidth()) {
                Text(night.bedtime.format(hourMinute), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(night.wakeTime.format(hourMinute), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The three phases, in three clearly different hues (dark indigo, light blue, pink-violet), for light and dark themes. */
object PhaseColors {
    @Composable
    fun of(t: com.medipote.app.data.SleepStageType): androidx.compose.ui.graphics.Color {
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        return when (t) {
            com.medipote.app.data.SleepStageType.DEEP -> if (dark) androidx.compose.ui.graphics.Color(0xFF8C93FF) else androidx.compose.ui.graphics.Color(0xFF3B3FA8)
            com.medipote.app.data.SleepStageType.LIGHT -> if (dark) androidx.compose.ui.graphics.Color(0xFF7FD0F5) else androidx.compose.ui.graphics.Color(0xFF55B4E6)
            com.medipote.app.data.SleepStageType.REM -> if (dark) androidx.compose.ui.graphics.Color(0xFFFF7DC4) else androidx.compose.ui.graphics.Color(0xFFD1307F)
        }
    }
}

/** The legend: a colored square, the name and the time, in an order that wraps on a narrow screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhasesLegend(values: Map<com.medipote.app.data.SleepStageType, String>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(com.medipote.app.data.SleepStageType.DEEP, com.medipote.app.data.SleepStageType.LIGHT, com.medipote.app.data.SleepStageType.REM).forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val c = PhaseColors.of(t)
                Canvas(Modifier.size(12.dp)) { drawRoundRect(c, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())) }
                Spacer(Modifier.width(6.dp))
                Text("${t.label} ${values[t].orEmpty()}".trim(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** Light, deep and REM sleep over the night, with the time in each, when a watch gave the phases. */
@Composable
fun SleepStagesBar(night: SleepNight, modifier: Modifier = Modifier) {
    if (!night.phased) return
    val colors = com.medipote.app.data.SleepStageType.entries.associateWith { PhaseColors.of(it) }
    val total = night.inBedMinutes.coerceAtLeast(1)
    val summary = com.medipote.app.data.SleepStageType.entries.joinToString(", ") { "${it.label} ${Sleep.format(night.phaseMinutes(it))}" }
    // Totals only (noted by hand): the bar shows the shares, not the hours.
    val sum = com.medipote.app.data.SleepStageType.entries.sumOf { night.phaseMinutes(it) }.coerceAtLeast(1)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Phases du sommeil", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .semantics { contentDescription = "Phases du sommeil : $summary" },
        ) {
            if (night.stages.isNotEmpty()) {
                drawRect(androidx.compose.ui.graphics.Color.Gray.copy(alpha = 0.12f))
                night.stages.forEach { st ->
                    val from = java.time.Duration.between(night.bedtime, st.start).toMinutes().toFloat() / total
                    drawRect(colors.getValue(st.type), Offset(size.width * from, 0f), Size((size.width * st.minutes / total).coerceAtLeast(1f), size.height))
                }
            } else {
                var x = 0f
                listOf(com.medipote.app.data.SleepStageType.DEEP, com.medipote.app.data.SleepStageType.LIGHT, com.medipote.app.data.SleepStageType.REM).forEach { t ->
                    val w = size.width * night.phaseMinutes(t) / sum
                    drawRect(colors.getValue(t), Offset(x, 0f), Size(w, size.height))
                    x += w
                }
            }
        }
        PhasesLegend(com.medipote.app.data.SleepStageType.entries.associateWith { Sleep.format(night.phaseMinutes(it)) })
    }
}

@Composable
private fun TimelineLegend() {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("Sommeil" to sleepColor(), "Éveil" to awakeColor()).forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).let { it }) { Canvas(Modifier.size(10.dp)) { drawRect(color) } }
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** "🙂 bonne · 😄 très reposante · 😐 ni agréable ni désagréable" */
private fun feelings(n: SleepNight): String? = listOfNotNull(
    n.quality?.let { "${Sleep.FACES[it - 1]} ${Sleep.QUALITY_LABELS[it - 1].lowercase()}" },
    n.rested?.let { "${Sleep.FACES[it - 1]} ${Sleep.RESTED_LABELS[it - 1].lowercase()}" },
    n.pleasant?.let { "${Sleep.FACES[it - 1]} ${if (it == 3) "ni agréable ni désagréable" else Sleep.PLEASANT_LABELS[it - 1].lowercase()}" },
).joinToString(" · ").ifEmpty { null }

private fun nightSummary(n: SleepNight): String = buildString {
    if (n.noSleep) {
        append("Au lit ${n.bedtime.format(hourMinute)} · levé·e ${n.wakeTime.format(hourMinute)} · pas dormi")
        return@buildString
    }
    append("Coucher ${n.bedtime.format(hourMinute)} · réveil ${n.wakeTime.format(hourMinute)}")
    append(
        when (n.awakenings.size) {
            0 -> " · aucun réveil"
            1 -> " · 1 réveil (${Sleep.format(n.awakeMinutes)})"
            else -> " · ${n.awakenings.size} réveils (${Sleep.format(n.awakeMinutes)})"
        },
    )
}

private enum class SleepTab(val label: String) { NIGHT("Nuit"), FIGURES("Chiffres"), PHASES("Phases"), ADVICE("Conseils") }

private enum class SleepPeriod(val days: Int, val label: String) { WEEK(7, "7 j"), MONTH(30, "30 j"), QUARTER(90, "90 j") }

@Composable
fun SleepScreen(
    state: AppState,
    now: LocalDateTime,
    onLog: () -> Unit,
    onOpen: (SleepNight) -> Unit,
    /** A day without a note yet (or any day): opens its night to note or correct. */
    onOpenDay: (LocalDate) -> Unit = {},
    onNapStart: () -> Unit = {},
    onNapWake: () -> Unit = {},
    onNapCancel: () -> Unit = {},
    onNapLog: () -> Unit = {},
    onOpenNap: (com.medipote.app.data.Nap) -> Unit = {},
    onNightHelp: () -> Unit = {},
    onBlankNight: () -> Unit = {},
    /** « Ma soirée », noted from this page. */
    onEvening: (LocalDate, List<String>) -> Unit = { _, _ -> },
    onSleepSettings: ((com.medipote.app.data.SleepSettings) -> com.medipote.app.data.SleepSettings) -> Unit = {},
) {
    val today = now.toLocalDate()
    var period by rememberSaveable { mutableStateOf(SleepPeriod.WEEK) }
    var tab by rememberSaveable { mutableStateOf(SleepTab.NIGHT) }
    val report = remember(state.sleep, state.journal, state.settings.sleep, today, period) { Sleep.report(state, today, period.days) }
    val lastNight = state.sleep.firstOrNull { it.date == today }

    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(tab) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Four short pages instead of one long one: tonight, the figures, the phases, the advice.
        PeriodSelector(SleepTab.entries.map { it to it.label }, tab, { tab = it })
        if (tab == SleepTab.NIGHT) {
        // One calm card for the nights that are hard.
        Card(
            onClick = onNightHelp,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🌙", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Nuit difficile ?", style = MaterialTheme.typography.titleSmall)
                    Text("Des idées douces pour t'endormir ou te rendormir.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // The evening still going on (until 4:00): what it holds is read with the night that follows.
        val evening = Rules.gameDay(now)
        EveningCard(state.evenings[evening.toString()].orEmpty(), state.settings.sleep, { onEvening(evening, it) }, onSleepSettings)
        if (lastNight == null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Comment as-tu dormi cette nuit ?", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Heure du coucher, réveils dans la nuit, heure du réveil : ça prend 20 secondes. +${Rules.SLEEP_BONUS} pts",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onLog) {
                        Icon(Icons.Outlined.Bedtime, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Noter ma nuit")
                    }
                    TextButton(onClick = onBlankNight) { Text("🌙  Nuit blanche, je n'ai pas dormi") }
                }
            }
        } else {
            Card(
                onClick = { onOpen(lastNight) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(nightLabel(lastNight.date), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(if (lastNight.noSleep) "Nuit blanche" else Sleep.format(lastNight.asleepMinutes), style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (lastNight.noSleep) "" else "de sommeil",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Text(nightSummary(lastNight), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    feelings(lastNight)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    NightTimeline(lastNight)
                    TimelineLegend()
                    SleepStagesBar(lastNight)
                }
            }
        }

        // Naps: the timer when one is running, else the two ways to note one; today's under the night.
        val napSince = Naps.running(state, now)
        if (napSince != null) NapTimerCard(napSince, now, onWake = onNapWake, onCancel = onNapCancel)
        else NapActions(onStart = onNapStart, onLog = onNapLog)
        Naps.on(state, today).forEach { NapLine(it) { onOpenNap(it) } }

        RecentNightsCard(state, today, onOpen, onOpenDay)
        if (lastNight != null) {
            TextButton(onClick = onLog, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Noter une autre nuit") }
        }
        }
        if (tab == SleepTab.FIGURES) {
            PeriodSelector(SleepPeriod.entries.map { it to it.label }, period, { period = it })

        if (report.count == 0) {
            StatCard("Pas encore de nuit sur cette période") {
                Text(
                    "Note tes nuits pour voir ici ta durée de sommeil moyenne, tes horaires, tes réveils et ce qui les cause.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            NapsCard(report)
        } else {
            SleepTiles(report, more = false)
            NapsCard(report)
            DurationChart(report, today)
            com.medipote.app.ui.components.MoreOptions(
                "Horaires, efficacité, réveils, causes",
                label = "Plus de détails",
            ) {
                SleepTiles(report, more = true)
                AwakeningsCard(report)
                if (report.tags.isNotEmpty()) {
                    StatCard("Ce qui a accompagné tes nuits") { RankedBars(report.tags, report.count) }
                }
            }
            if (report.naps.naps.isNotEmpty()) {
                com.medipote.app.ui.components.MoreOptions(
                    "${report.naps.naps.size} sieste${if (report.naps.naps.size > 1) "s" else ""} sur la période",
                    label = "Voir mes siestes",
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column {
                            report.naps.naps.reversed().forEachIndexed { i, nap ->
                                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                Row(
                                    Modifier.fillMaxWidth().clickable { onOpenNap(nap) }.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(nap.date.format(shortDay).capitalized() + " · " + nap.start.format(hourMinute), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    Text(Sleep.format(nap.minutes), style = MaterialTheme.typography.titleSmall)
                                    nap.feeling?.let { Text("  " + it.emoji, style = MaterialTheme.typography.titleSmall) }
                                }
                            }
                        }
                    }
                }
            }
            com.medipote.app.ui.components.MoreOptions(
                "${report.count} nuit${if (report.count > 1) "s" else ""} sur la période",
                label = "Voir mes nuits précédentes",
            ) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column {
                        report.nights.reversed().forEachIndexed { i, n ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            NightRow(n, report.goalMinutes, naps = Naps.minutesOn(state, n.date)) { onOpen(n) }
                        }
                    }
                }
            }
        
        }
        }
        if (tab == SleepTab.PHASES) {
            if (state.sleep.none { it.phased }) {
                StatCard("Pas encore de phases") {
                    Text(
                        "Les phases (léger, profond, paradoxal) viennent de ta montre, ou tu peux les noter dans le formulaire d'une nuit, à la main ou depuis une capture d'écran.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SleepPhasesStats(state, today)
        }
        if (tab == SleepTab.ADVICE) {
        PeriodSelector(SleepPeriod.entries.map { it to it.label }, period, { period = it })
            if (report.count == 0) {
                StatCard("Pas encore de conseils") {
                    Text("Note quelques nuits pour voir ici ce qu'on remarque et des idées pour mieux dormir.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
            InsightsCard(report.insights)
            com.medipote.app.ui.understand.AdviceCard("🌙  Pour mieux dormir, d'après tes nuits", remember(state.sleep, state.settings.sleep, today) { com.medipote.app.domain.Understand.sleepAdvice(state, today) })
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * The last days, one line each: the night noted (tap to correct it) or « pas encore notée » (tap to note it now).
 * A forgotten night can be added, or one noted in a hurry corrected, days later.
 */
@Composable
private fun RecentNightsCard(state: AppState, today: LocalDate, onOpen: (SleepNight) -> Unit, onOpenDay: (LocalDate) -> Unit) {
    val days = (1..7).map { today.minusDays(it.toLong()) }
    val missing = days.count { d -> state.sleep.none { it.date == d } }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 0.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Les derniers jours", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (missing > 0) "Tu as oublié une nuit ? Touche un jour pour la noter, ou pour corriger celle qui est déjà notée."
                    else "Touche un jour pour corriger sa nuit.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            days.forEachIndexed { i, d ->
                val night = state.sleep.firstOrNull { it.date == d }
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { if (night != null) onOpen(night) else onOpenDay(d) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(d.format(shortDay).capitalized(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (night != null) {
                        Text(Sleep.label(night), style = MaterialTheme.typography.titleSmall)
                        Icon(Icons.Outlined.Edit, "Corriger", Modifier.padding(start = 8.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("pas encore notée", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(Icons.Rounded.Add, "Noter", Modifier.padding(start = 8.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/** Naps of the period, apart from the night's figures; and the day's total (night + naps). */
@Composable
private fun NapsCard(r: SleepReport) {
    val naps = r.naps
    if (naps.naps.isEmpty()) return
    StatCard("😴 Siestes", subtitle = "Comptées à part : elles ne changent pas les chiffres de ta nuit") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            NapFigure("${naps.naps.size}", if (naps.naps.size > 1) "siestes" else "sieste")
            NapFigure(naps.averageMinutes?.let(Sleep::format) ?: "—", "en moyenne")
            NapFigure(Sleep.format(naps.totalMinutes), "au total")
        }
        r.averageDailyTotal?.let { total ->
            Text(
                "Nuit + siestes : ${Sleep.format(total)} de sommeil par jour en moyenne.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun NapFigure(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SleepTiles(r: SleepReport, more: Boolean) {
    if (!more) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile(
            "Sommeil moyen",
            r.averageAsleep?.let(Sleep::format) ?: "—",
            "objectif ${Sleep.format(r.goalMinutes)} · ${r.goalNights}/${r.count} nuits",
            Modifier.weight(1f),
        )
        StatTile(
            "Réveils / nuit",
            r.averageAwakenings?.let { decimal(it) } ?: "—",
            "${r.calmNights} nuit${if (r.calmNights > 1) "s" else ""} sans réveil",
            Modifier.weight(1f),
        )
    }
    if (!more && r.sleeplessNights > 0) StatTile("Nuits blanches", "${r.sleeplessNights}", "sur ${r.count} nuit${if (r.count > 1) "s" else ""} notée${if (r.count > 1) "s" else ""} · comptées pour 0 h de sommeil", Modifier.fillMaxWidth())
    if (!more) {
        // How the nights felt stays in sight.
        if (r.averageQuality != null || r.averageRested != null || r.averagePleasant != null) {
            StatCard("Ressenti des nuits", subtitle = "Moyennes sur 5 · un visage par niveau") {
                FeelingRow("Bonnes", r.averageQuality)
                FeelingRow("Reposantes", r.averageRested)
                FeelingRow("Agréables", r.averagePleasant)
            }
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile(
            "Coucher",
            r.typicalBedtime?.let(Reports::formatTime) ?: "—",
            r.typicalWake?.let { "réveil vers ${Reports.formatTime(it)}" } ?: "horaires variables",
            Modifier.weight(1f),
        )
        StatTile(
            "Efficacité",
            pct(r.averageEfficiency),
            "du temps au lit passé à dormir",
            Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile(
            "D'une traite",
            r.averageLongestStretch?.let(Sleep::format) ?: "—",
            "plus long sommeil sans réveil",
            Modifier.weight(1f),
        )
        StatTile(
            "Endormissement",
            r.averageLatency?.let(Sleep::format) ?: "—",
            "en moyenne",
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun FeelingRow(label: String, value: Float?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(96.dp))
        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
            com.medipote.app.ui.stats.Meter(((value ?: 0f) - 1f) / 4f, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceContainerHighest)
        }
        Text(
            value?.let { "${Sleep.FACES[(it.roundToInt() - 1).coerceIn(0, 4)]} ${decimal(it)}" } ?: "—",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(72.dp).padding(start = 8.dp),
        )
    }
}

/** One question of the night, answered with a face from 1 to 5 (tap again to clear). */
@Composable
private fun RatingRow(question: String, value: Int?, labels: List<String>, onChange: (Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                value?.let { labels[it - 1] } ?: "non noté",
                style = MaterialTheme.typography.labelLarge,
                color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Sleep.FACES.forEachIndexed { i, face ->
                val v = i + 1
                val selected = value == v
                androidx.compose.material3.Surface(
                    onClick = { onChange(if (selected) null else v) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier.weight(1f).height(44.dp).semantics { contentDescription = "$question ${labels[i]}" },
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text(face, style = MaterialTheme.typography.titleLarge, modifier = Modifier.alpha(if (value == null || selected) 1f else 0.45f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationChart(r: SleepReport, today: LocalDate) {
    val byDate = r.nights.associateBy { it.date }
    val goalHours = r.goalMinutes / 60f
    if (r.days <= 30) {
        val dates = (r.days - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val values = dates.map { d -> (byDate[d]?.asleepMinutes ?: 0) / 60f }
        val top = ceil(maxOf(values.max(), goalHours * 1.1f) / 2f) * 2f
        StatCard("Durée de sommeil", subtitle = "Par nuit · pointillés : objectif de ${Sleep.format(r.goalMinutes)}") {
            BarChart(
                values = values,
                axisLabels = if (dates.size <= 7) dates.indices.associateWith { dates[it].format(DateTimeFormatter.ofPattern("EEE", Locale.FRANCE)).trimEnd('.').capitalized() }
                else mapOf(0 to dates.first().format(dayMonth), dates.size / 2 to dates[dates.size / 2].format(dayMonth), dates.lastIndex to "Auj."),
                describe = { i ->
                    val n = byDate[dates[i]]
                    "${dates[i].format(shortDay).capitalized()} · " + (n?.let { if (it.noSleep) "nuit blanche" else "${Sleep.format(it.asleepMinutes)} de sommeil, ${it.awakenings.size} réveil${if (it.awakenings.size > 1) "s" else ""}" } ?: "pas de nuit notée")
                },
                initialSelected = dates.indices.lastOrNull { byDate[dates[it]] != null } ?: dates.lastIndex,
                maxValue = top,
                gridLabel = { "${it.roundToInt()} h" },
                reference = goalHours,
            )
        }
    } else {
        // 90 days: one bar per week (average of the nights logged that week).
        val weeks = (12 downTo 0).map { w ->
            val from = today.minusDays(w * 7L + 6)
            val nights = r.nights.filter { !it.date.isBefore(from) && !it.date.isAfter(from.plusDays(6)) }
            Triple(from, nights.takeIf { it.isNotEmpty() }?.map { it.asleepMinutes }?.average()?.toFloat()?.div(60f), nights.size)
        }
        val values = weeks.map { it.second ?: 0f }
        val top = ceil(maxOf(values.max(), goalHours * 1.1f) / 2f) * 2f
        StatCard("Durée de sommeil", subtitle = "Moyenne par semaine · pointillés : objectif") {
            BarChart(
                values = values,
                axisLabels = mapOf(0 to weeks.first().first.format(dayMonth), 6 to weeks[6].first.format(dayMonth), 12 to "Cette sem."),
                describe = { i ->
                    val (from, avg, n) = weeks[i]
                    "Semaine du ${from.format(dayMonth)} · " + (avg?.let { "${Sleep.format((it * 60).roundToInt())} en moyenne ($n nuit${if (n > 1) "s" else ""})" } ?: "pas de nuit notée")
                },
                maxValue = top,
                gridLabel = { "${it.roundToInt()} h" },
                reference = goalHours,
            )
        }
    }
}

@Composable
private fun AwakeningsCard(r: SleepReport) {
    val total = r.awakeningCount
    StatCard(
        "Réveils dans la nuit",
        subtitle = if (total == 0) null else "$total réveil${if (total > 1) "s" else ""} sur ${r.count} nuit${if (r.count > 1) "s" else ""}" +
            (r.averageAwakeMinutes?.let { " · ${Sleep.format(it)} d'éveil par nuit en moyenne" } ?: ""),
    ) {
        if (total == 0) {
            Text("Aucun réveil noté : des nuits d'une traite 🌙", style = MaterialTheme.typography.bodyMedium)
            return@StatCard
        }
        // From 8 pm to 7 pm so that the night sits in the middle of the chart.
        val order = (0 until 24).map { (it + 20) % 24 }
        val values = order.map { r.awakeningHours[it].toFloat() }
        BarChart(
            values = values,
            axisLabels = mapOf(0 to "20 h", 4 to "0 h", 8 to "4 h", 12 to "8 h", 16 to "12 h"),
            describe = { i ->
                val h = order[i]
                val n = r.awakeningHours[h]
                "Entre $h h et ${(h + 1) % 24} h · $n réveil${if (n > 1) "s" else ""}"
            },
            initialSelected = values.indices.maxBy { values[it] },
            color = awakeColor(),
            height = 110.dp,
        )
        if (r.reasons.isNotEmpty()) {
            HorizontalDivider()
            Text("Causes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RankedBars(r.reasons, total)
        }
    }
}

@Composable
private fun NightRow(n: SleepNight, goal: Int, naps: Int = 0, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(n.date.format(shortDay).capitalized(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                if (n.noSleep) "Nuit blanche" else Sleep.format(n.asleepMinutes),
                style = MaterialTheme.typography.titleSmall,
                color = if (n.asleepMinutes >= goal) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        NightTimeline(n, height = 8, labels = false)
        Text(
            nightSummary(n) + (feelings(n)?.let { " · $it" } ?: "") + if (naps > 0) " · 😴 +${Sleep.format(naps)} de sieste" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ─────────────────────────── Editor ───────────────────────────

private data class AwakeningDraft(val minuteOfDay: Int, val minutes: Int, val reason: String)


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepEditorScreen(
    state: AppState,
    existing: SleepNight?,
    date: LocalDate,
    today: LocalDate,
    onSave: (SleepNight) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    onSettings: ((com.medipote.app.data.SleepSettings) -> com.medipote.app.data.SleepSettings) -> Unit = {},
    /** Another day's night (when the date picked already has one, to correct it instead of replacing it). */
    onOpenDate: (LocalDate) -> Unit = {},
) {
    val initial = remember { existing ?: Sleep.newNight(state, date) }
    var day by rememberSaveable { mutableStateOf(initial.date) }
    var bedMinute by rememberSaveable { mutableIntStateOf(Sleep.minuteOf(initial.bedtime)) }
    var wakeMinute by rememberSaveable { mutableIntStateOf(Sleep.minuteOf(initial.wakeTime)) }
    var latency by rememberSaveable { mutableIntStateOf(initial.latencyMinutes) }
    var blank by rememberSaveable { mutableStateOf(initial.noSleep) }
    val awakenings = remember {
        mutableStateListOf<AwakeningDraft>().apply { addAll(initial.awakenings.map { AwakeningDraft(Sleep.minuteOf(it.at), it.minutes, it.reason) }) }
    }
    var quality by rememberSaveable { mutableStateOf(initial.quality) }
    var rested by rememberSaveable { mutableStateOf(initial.rested) }
    var pleasant by rememberSaveable { mutableStateOf(initial.pleasant) }
    val tags = remember { mutableStateListOf<String>().apply { addAll(com.medipote.app.domain.SleepFactors.noted(state, initial)) } }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    // Time in each phase of sleep (light, deep, REM), noted by hand or read from a screenshot: optional.
    val phaseMinutes = remember {
        mutableStateMapOf<com.medipote.app.data.SleepStageType, Int>().apply {
            com.medipote.app.data.SleepStageType.entries.forEach { put(it, initial.phaseMinutes(it)) }
        }
    }
    var picking by remember { mutableStateOf<Pair<String, Int>?>(null) } // "bed" / "wake" / "a<index>"
    var confirmDelete by remember { mutableStateOf(false) }

    val wake = day.atTime(wakeMinute / 60, wakeMinute % 60)
    val bed = Sleep.bedtimeFor(day, bedMinute, wakeMinute)
    // The phases measured by a watch belong to its times: kept while neither the times nor the phases are changed.
    val keepStages = existing != null && existing.staged && !blank && existing.bedtime == bed && existing.wakeTime == wake &&
        com.medipote.app.data.SleepStageType.entries.all { (phaseMinutes[it] ?: 0) == existing.stageMinutes(it) }
    val night = SleepNight(
        date = day,
        bedtime = bed,
        latencyMinutes = latency,
        wakeTime = wake,
        awakenings = if (blank) emptyList() else awakenings.map { Awakening(Sleep.inNight(wake, it.minuteOfDay), it.minutes, it.reason) },
        noSleep = blank,
        // The phases belong to the times measured: kept while the times are not changed.
        stages = if (keepStages) existing!!.stages else emptyList(),
        phaseTotals = if (blank || keepStages) emptyList() else com.medipote.app.data.SleepStageType.entries.mapNotNull { t ->
            (phaseMinutes[t] ?: 0).takeIf { it > 0 }?.let { com.medipote.app.data.SleepPhaseTotal(t, it) }
        },
        quality = quality,
        rested = rested,
        pleasant = pleasant,
        tags = tags.toList(),
        notes = notes.trim(),
    )
    val problems = Sleep.problems(night)
    val replaces = existing?.date != day && state.sleep.any { it.date == day }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (existing == null) "Noter ma nuit" else "Modifier la nuit")
                        Text(nightLabel(day), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
                actions = { if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Supprimer") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        // Awakenings in time order; a night of the same date is replaced.
                        onSave(night.copy(awakenings = night.awakenings.sortedBy { it.at }))
                    },
                    enabled = problems.isEmpty(),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                ) { Text("Enregistrer") }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Live summary
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (problems.isEmpty() && blank) {
                        Text("Nuit blanche", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Au lit ${Sleep.format(night.inBedMinutes)}, sans dormir. Si le sommeil finit par venir dans la matinée, tu pourras la modifier.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (problems.isEmpty()) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(Sleep.format(night.asleepMinutes), style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.width(8.dp))
                            Text("de sommeil", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 4.dp))
                        }
                        Text(
                            "Au lit ${Sleep.format(night.inBedMinutes)} · efficacité ${pct(night.efficiency)} · " +
                                "plus long sommeil d'une traite : ${Sleep.format(Sleep.longestStretch(night))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Sleep.longNotice(night)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        NightTimeline(night)
                        TimelineLegend()
                        SleepStagesBar(night)
                    } else {
                        problems.forEach {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.WarningAmber, null, tint = AppTheme.status.critical, modifier = Modifier.size(18.dp))
                                Text(it, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            DateField("Réveil le", day, { day = it }, maxDate = today, supporting = if (replaces) "Une nuit est déjà notée pour ce jour : elle sera remplacée." else "Tu peux noter une nuit passée : choisis le jour du réveil.")
            if (replaces) {
                OutlinedButton(onClick = { onOpenDate(day) }, modifier = Modifier.fillMaxWidth()) { Text("Ouvrir la nuit déjà notée ce jour-là") }
            }

            // « Nuit blanche »: no sleep at all; editable later if sleep finally comes.
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.medipote.app.ui.treatments.SwitchRow(
                        "🌙  Nuit blanche", blank,
                        supporting = "Je n'ai pas dormi de la nuit. Tu pourras la modifier si tu t'endors plus tard dans la matinée.",
                    ) { blank = it }
                    if (blank) {
                        OutlinedButton(onClick = { picking = "onset" to ((wakeMinute + 60) % (24 * 60)) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Finalement, je me suis endormi·e plus tard…")
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeCard(if (blank) "Au lit" else "Coucher", bedMinute, Icons.Outlined.Bedtime, Modifier.weight(1f)) { picking = "bed" to bedMinute }
                TimeCard(if (blank) "Levé·e" else "Réveil", wakeMinute, Icons.Outlined.WbSunny, Modifier.weight(1f)) { picking = "wake" to wakeMinute }
            }

            if (!blank) SectionTitle("Réveils dans la nuit") {
                Text("${awakenings.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!blank && awakenings.isEmpty()) {
                Text("Aucun réveil : une nuit d'une traite. Sinon, ajoute chaque réveil avec l'heure à laquelle tu t'es réveillé·e et celle à laquelle tu t'es recouché·e.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!blank) awakenings.forEachIndexed { i, a ->
                AwakeningCard(
                    a,
                    onTime = { picking = "a$i" to a.minuteOfDay },
                    onEndTime = { picking = "e$i" to (a.minuteOfDay + a.minutes) % (24 * 60) },
                    onChange = { awakenings[i] = it },
                    onRemove = { awakenings.removeAt(i) },
                )
            }
            if (!blank) TextButton(onClick = {
                // Halfway through the night, or an hour after the last awakening.
                val sleepStart = bed.plusMinutes(latency.toLong())
                val last = awakenings.lastOrNull()?.let { Sleep.inNight(wake, it.minuteOfDay).plusMinutes(it.minutes + 60L) }
                val at = (last ?: sleepStart.plusMinutes(java.time.Duration.between(sleepStart, wake).toMinutes() / 2)).let { if (it.isBefore(wake)) it else wake.minusMinutes(30) }
                awakenings.add(AwakeningDraft(Sleep.minuteOf(at) / 5 * 5, 15, ""))
            }) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("Ajouter un réveil")
            }

            if (!blank) PhasesCard(
                phaseMinutes, existing?.staged == true, night.inBedMinutes,
                // If the watch's phases last longer than the night, its start was probably cut: the bedtime they point to.
                fitBedtime = { total -> Math.floorMod(wakeMinute - (total + latency + night.awakeMinutes), 24 * 60) },
                onFitBedtime = { bedMinute = it },
            )

            SectionTitle("Comment était ta nuit ?")
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    RatingRow("Bonne ?", quality, Sleep.QUALITY_LABELS) { quality = it }
                    RatingRow("Reposante ?", rested, Sleep.RESTED_LABELS) { rested = it }
                    RatingRow("Agréable ?", pleasant, Sleep.PLEASANT_LABELS) { pleasant = it }
                }
            }

            com.medipote.app.ui.components.MoreOptions(
                listOfNotNull(
                    "endormissement : ".takeIf { !blank }?.plus(if (latency == 0) "tout de suite" else Sleep.format(latency)),
                    tags.size.takeIf { it > 0 }?.let { "$it facteur${if (it > 1) "s" else ""}" },
                    "notes".takeIf { notes.isNotBlank() },
                ).joinToString(" · "),
                initiallyOpen = tags.isNotEmpty() || notes.isNotBlank(),
                label = "Endormissement, facteurs, notes",
            ) {
                if (!blank) SectionTitle("Temps pour t'endormir")
                if (!blank) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Sleep.LATENCY_OPTIONS.forEach { m ->
                        FilterChip(
                            selected = latency == m,
                            onClick = { latency = m },
                            label = { Text(if (m == 0) "Tout de suite" else Sleep.format(m)) },
                        )
                    }
                }
                SectionTitle("Ma soirée")
                FactorPicker(tags.toList(), state.settings.sleep, { tags.clear(); tags.addAll(it) }, onSettings)
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (rêves, sieste…)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            }
        }
    }

    picking?.let { (what, minute) ->
        TimePickerModal(
            minuteOfDay = minute,
            title = when (what) { "bed" -> "Heure du coucher"; "wake" -> "Heure du réveil"; "onset" -> "Heure à laquelle tu t'es endormi·e"; else -> if (what.startsWith("e")) "Heure à laquelle tu t'es recouché·e" else "Heure du réveil nocturne" },
            onDismiss = { picking = null },
        ) { m ->
            when {
                what == "bed" -> bedMinute = m
                what == "wake" -> wakeMinute = m
                what == "onset" -> {
                    // Sleep finally came: the night becomes a normal one, the time before counting as falling asleep.
                    val updated = Sleep.fellAsleepLater(night, m)
                    blank = false
                    latency = updated.latencyMinutes
                    wakeMinute = Sleep.minuteOf(updated.wakeTime)
                }
                // The time sleep started again: the length of the awakening follows (past midnight too).
                what.startsWith("e") -> what.drop(1).toIntOrNull()?.let { i ->
                    awakenings.getOrNull(i)?.let { a -> awakenings[i] = a.copy(minutes = Sleep.awakeningMinutes(a.minuteOfDay, m)) }
                }
                else -> what.drop(1).toIntOrNull()?.let { i -> awakenings.getOrNull(i)?.let { awakenings[i] = it.copy(minuteOfDay = m) } }
            }
            picking = null
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer cette nuit ?") },
            text = { Text("Elle disparaîtra de tes statistiques de sommeil.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

/** The time in each phase of sleep, typed in or read from a screenshot of the watch's app (the person checks before saving). */
@Composable
private fun PhasesCard(minutes: MutableMap<com.medipote.app.data.SleepStageType, Int>, measured: Boolean, inBedMinutes: Int = 0, fitBedtime: (Int) -> Int = { 0 }, onFitBedtime: (Int) -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        reading = true
        message = null
        scope.launch {
            val result = runCatching { PhaseScan.read(context, uri) }
            reading = false
            val text = result.getOrNull()
            val found = text?.let(com.medipote.app.domain.PhaseText::parseRows).orEmpty()
            if (text == null) {
                val why = result.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty().take(90)}" }.orEmpty()
                message = "Impossible de lire cette image ($why). Vérifie que le téléphone est connecté à Internet pour le premier essai, ou saisis les durées à la main."
            } else if (found.isEmpty()) {
                // The text the phone read, to see what is wrong: a screenshot of the zone is enough to improve the reading.
                message = "Aucune phase reconnue : choisis la capture qui montre la liste « Stade de sommeil » (léger, profond, REM avec leur durée). Texte lu : « ${text.replace("\n", " | ").take(200).ifBlank { "rien" }} ». Tu peux aussi saisir les durées à la main."
            } else {
                found.forEach { (t, m) -> minutes[t] = m }
                message = "Lu sur l'image : " + found.entries.joinToString(", ") { "${it.key.label.lowercase()} ${Sleep.format(it.value)}" } + ". Vérifie les durées avant d'enregistrer."
            }
        }
    }
    SectionTitle("Phases du sommeil (facultatif)")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (measured) "Mesurées par ta montre. Si tu les modifies, MédiPote garde tes durées et perd le détail heure par heure."
                else "Le temps passé en sommeil léger, profond et paradoxal, si ta montre te le donne. Laisse vide sinon.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            com.medipote.app.data.SleepStageType.entries.forEach { t ->
                val total = minutes[t] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tint = PhaseColors.of(t)
                    Canvas(Modifier.size(12.dp)) { drawRoundRect(tint, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())) }
                    Text(t.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = if (total == 0) "" else (total / 60).toString(),
                        onValueChange = { v -> minutes[t] = (v.filter(Char::isDigit).take(2).toIntOrNull() ?: 0) * 60 + total % 60 },
                        label = { Text("h") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(76.dp),
                    )
                    OutlinedTextField(
                        value = if (total == 0) "" else (total % 60).toString(),
                        onValueChange = { v -> minutes[t] = total / 60 * 60 + (v.filter(Char::isDigit).take(2).toIntOrNull() ?: 0).coerceAtMost(59) },
                        label = { Text("min") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(84.dp),
                    )
                }
            }
            TextButton(
                onClick = { pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !reading,
            ) { Text(if (reading) "Lecture de l'image…" else "📷  Lire une capture d'écran") }
            // The phases cannot last longer than the night: a total above it comes from a reading or an entry to check.
            val phaseTotal = minutes.values.sum()
            if (inBedMinutes > 0 && phaseTotal > inBedMinutes + 10) {
                Text(
                    "À vérifier : les phases durent ${Sleep.format(phaseTotal)} en tout, plus que la nuit (${Sleep.format(inBedMinutes)} au lit).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
                val fit = fitBedtime(phaseTotal)
                if (phaseTotal < 24 * 60) {
                    TextButton(onClick = { onFitBedtime(fit) }) {
                        Text("Si la montre a raison, caler le coucher vers %02d:%02d".format(fit / 60, fit % 60))
                    }
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun TimeCard(label: String, minute: Int, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = modifier) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("%02d:%02d".format(minute / 60, minute % 60), style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AwakeningCard(a: AwakeningDraft, onTime: () -> Unit, onEndTime: () -> Unit, onChange: (AwakeningDraft) -> Unit, onRemove: () -> Unit) {
    val end = (a.minuteOfDay + a.minutes) % (24 * 60)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Exactly when the night was interrupted, and exactly when sleep started again.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TextButton(onClick = onTime) {
                        Text("Réveillé·e à %02d:%02d".format(a.minuteOfDay / 60, a.minuteOfDay % 60), style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
                    }
                    TextButton(onClick = onEndTime) {
                        Text("Recouché·e à %02d:%02d".format(end / 60, end % 60), style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
                    }
                }
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Retirer ce réveil") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                Text("Éveil de ${Sleep.format(a.minutes)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = { onChange(a.copy(minutes = (a.minutes - 1).coerceAtLeast(1))) }, enabled = a.minutes > 1, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Remove, "1 minute de moins", Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = { onChange(a.copy(minutes = (a.minutes + 1).coerceAtMost(12 * 60))) }, enabled = a.minutes < 12 * 60, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Add, "1 minute de plus", Modifier.size(16.dp))
                }
                Spacer(Modifier.width(12.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(end = 8.dp)) {
                Sleep.AWAKENING_REASONS.forEach { r ->
                    FilterChip(
                        selected = a.reason == r,
                        onClick = { onChange(a.copy(reason = if (a.reason == r) "" else r)) },
                        label = { Text(r) },
                    )
                }
            }
        }
    }
}

/** The Sommeil sub-tab of the statistics: the essentials and the chart; the detail stays in Suivi › Sommeil. */
@Composable
fun SleepStatsTab(state: AppState, today: LocalDate, days: Int, periodLabel: String) {
    val r = remember(state.sleep, state.naps, state.settings.sleep, today, days) { Sleep.report(state, today, days) }
    if (r.count == 0) {
        StatCard("Sommeil") {
            Text(
                "Note quelques nuits pour voir ici ta durée de sommeil, tes horaires et tes réveils.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile(
            "Sommeil moyen", r.averageAsleep?.let(Sleep::format) ?: "—",
            "objectif ${Sleep.format(r.goalMinutes)} · ${r.goalNights}/${r.count} nuits", Modifier.weight(1f),
        )
        StatTile(
            "Réveils / nuit", r.averageAwakenings?.let { decimal(it) } ?: "—",
            "${r.calmNights} nuit${if (r.calmNights > 1) "s" else ""} sans réveil", Modifier.weight(1f),
        )
    }
    if (r.sleeplessNights > 0) StatTile("Nuits blanches", "${r.sleeplessNights}", "sur ${r.count} nuit${if (r.count > 1) "s" else ""} notée${if (r.count > 1) "s" else ""} · comptées pour 0 h de sommeil", Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile("Coucher habituel", r.typicalBedtime?.let(Reports::formatTime) ?: "—", r.bedtimeSpread?.let { "écart moyen : $it min" }, Modifier.weight(1f))
        StatTile("Ressenti", r.averageQuality?.let { "${decimal(it)}/5" } ?: "—", "qualité des nuits", Modifier.weight(1f))
    }
    DurationChart(r, today)
    NapsCard(r)
    com.medipote.app.ui.stats.InsightsCard(r.insights)
    SleepPhasesStats(state, today)
    // The comparison reads three months of nights, whatever the period shown: more nights make it steadier.
    val factorNights = remember(state.sleep, today) { state.sleep.filter { !it.date.isBefore(today.minusDays(89)) && !it.date.isAfter(today) } }
    val effects = remember(state, factorNights) { com.medipote.app.domain.SleepFactors.shown(state, factorNights) }
    FactorEffectsCard(effects, factorNights.size, anyNoted = factorNights.any { com.medipote.app.domain.SleepFactors.noted(state, it).isNotEmpty() })
    Text(
        "Sur $periodLabel · le détail (réveils, causes, nuits une à une) est dans Suivi › Sommeil.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Short summary for the Stats tab. */
@Composable
fun SleepSummaryCard(state: AppState, today: LocalDate, days: Int, periodLabel: String) {
    val r = remember(state.sleep, state.settings.sleep, today, days) { Sleep.report(state, today, days) }
    if (r.count == 0) return
    StatCard("Sommeil", subtitle = "Sur $periodLabel · ${r.count} nuit${if (r.count > 1) "s" else ""} notée${if (r.count > 1) "s" else ""} · détail dans Suivi › Sommeil") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Mini("par nuit", r.averageAsleep?.let(Sleep::format) ?: "—", Modifier.weight(1f))
            Mini("réveils / nuit", r.averageAwakenings?.let { decimal(it) } ?: "—", Modifier.weight(1f))
            Mini("coucher", r.typicalBedtime?.let(Reports::formatTime) ?: "—", Modifier.weight(1f))
        }
        r.insights.firstOrNull { it.tone != com.medipote.app.domain.Tone.INFO }?.let {
            Text(it.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Mini(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
