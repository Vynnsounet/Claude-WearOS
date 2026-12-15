package com.medipote.app.ui.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.data.SleepStageType
import com.medipote.app.domain.PhaseReport
import com.medipote.app.domain.Sleep
import com.medipote.app.domain.SleepPhases
import com.medipote.app.ui.stats.InsightsCard
import com.medipote.app.ui.stats.StatCard
import java.time.LocalDate

private val ORDER = listOf(SleepStageType.DEEP, SleepStageType.LIGHT, SleepStageType.REM)

/** Averages of the phases over 7 and 30 days, the nights one by one, and what they say. Nothing when no night has phases. */
@Composable
fun SleepPhasesStats(state: AppState, today: LocalDate) {
    val week = remember(state.sleep, today) { SleepPhases.report(state, today, 7) }
    val month = remember(state.sleep, today) { SleepPhases.report(state, today, 30) }
    if (week == null && month == null) return
    StatCard(
        "Phases du sommeil",
        subtitle = "Moyenne par nuit. Les repères sont ceux d'un adulte, à titre indicatif : chaque personne est différente, et une montre ne fait qu'estimer les phases.",
    ) {
        week?.let { PeriodBlock("7 derniers jours", it) }
        month?.let { PeriodBlock("30 derniers jours", it) }
        (month ?: week)?.let { NightsChart(it) }
        val r = month ?: week
        if (r != null && r.count >= 2) {
            val best = r.bestDeep
            val worst = r.worstDeep
            if (best != null && worst != null && best.date != worst.date) {
                Text(
                    "Plus de sommeil profond : ${nightLabel(best.date)} (${Sleep.format(best.phaseMinutes(SleepStageType.DEEP))}). " +
                        "Moins : ${nightLabel(worst.date)} (${Sleep.format(worst.phaseMinutes(SleepStageType.DEEP))}).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    InsightsCard(remember(state.sleep, today) { SleepPhases.insights(state, today) }, "Phases du sommeil : ce qu'on remarque")
}

@Composable
private fun PeriodBlock(title: String, r: PhaseReport) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$title · ${r.count} nuit${if (r.count > 1) "s" else ""}", style = MaterialTheme.typography.titleSmall)
        val colors = ORDER.associateWith { PhaseColors.of(it) }
        val summary = ORDER.joinToString(", ") { "${it.label} ${r.share.getValue(it)} %" }
        Canvas(
            Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(7.dp)).semantics { contentDescription = "Répartition des phases : $summary" },
        ) {
            var x = 0f
            ORDER.forEach { t ->
                val w = size.width * r.share.getValue(t) / 100f
                drawRect(colors.getValue(t), Offset(x, 0f), Size(w, size.height))
                x += w
            }
        }
        ORDER.forEach { t ->
            val pct = r.share.getValue(t)
            val pos = SleepPhases.position(t, pct)
            Row(verticalAlignment = Alignment.Top) {
                val c = colors.getValue(t)
                Canvas(Modifier.padding(top = 4.dp).size(12.dp)) { drawRoundRect(c, cornerRadius = CornerRadius(3.dp.toPx())) }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(t.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${Sleep.format(r.minutes.getValue(t))} · $pct %", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        when (pos) { -1 -> "en dessous du repère"; 1 -> "au-dessus du repère"; else -> "dans le repère" } + " (${SleepPhases.REFERENCE.getValue(t).let { "${it.low} à ${it.high} %" }})",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pos == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** One column per night, the three phases stacked: deep at the bottom. */
@Composable
private fun NightsChart(r: PhaseReport) {
    val nights = r.nights.takeLast(30)
    val colors = ORDER.associateWith { PhaseColors.of(it) }
    val tallest = nights.maxOf { n -> ORDER.sumOf { n.phaseMinutes(it) } }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Nuit par nuit", style = MaterialTheme.typography.titleSmall)
        Canvas(
            Modifier.fillMaxWidth().height(120.dp).semantics {
                contentDescription = "Phases nuit par nuit : " + nights.joinToString("; ") { n -> nightLabel(n.date) + " " + ORDER.joinToString(", ") { "${it.label} ${Sleep.format(n.phaseMinutes(it))}" } }
            },
        ) {
            val slot = size.width / nights.size
            val bar = (slot * 0.7f).coerceAtMost(26.dp.toPx())
            nights.forEachIndexed { i, n ->
                var y = size.height
                ORDER.forEach { t ->
                    val h = size.height * n.phaseMinutes(t) / tallest
                    y -= h
                    drawRect(colors.getValue(t), Offset(slot * i + (slot - bar) / 2, y), Size(bar, h))
                }
            }
        }
        PhasesLegend(emptyMap())
    }
}
