package com.medipote.app.ui.pill

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.data.PillType
import com.medipote.app.domain.DoseItem
import com.medipote.app.domain.Lateness
import com.medipote.app.domain.PackPhase
import com.medipote.app.domain.PillMissed
import com.medipote.app.domain.PillSituation
import com.medipote.app.domain.PillTone
import com.medipote.app.domain.Schedule
import com.medipote.app.ui.components.InfoButton
import java.time.LocalDateTime

/**
 * « J'ai oublié ma pilule » : what to do, step by step, by type of pill, how late it is, where in the pack, and whether there was sex without a
 * condom. The answers are not kept. Gentle: it happens to everyone. The leaflet and the pharmacist prevail, and a number to call is always there.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PillMissedScreen(
    state: AppState,
    now: LocalDateTime,
    onTake: (DoseItem) -> Unit,
    onCall: (String) -> Unit,
    onBack: () -> Unit,
) {
    val pill = state.treatments.firstOrNull { it.pill != null }
    val knownType = pill?.let(PillMissed::typeOf)
    val detected = remember(state, now) { PillMissed.detect(state, now) }
    var type by rememberSaveable { mutableStateOf(knownType ?: PillType.COMBINED) }
    var lateness by rememberSaveable { mutableStateOf(PillMissed.guess(type, detected)) }
    val computedPhase = pill?.pill?.let { PillMissed.phase(it, now.toLocalDate()) } ?: PackPhase.START
    var phase by rememberSaveable { mutableStateOf(computedPhase) }
    var unprotected by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var answered by rememberSaveable { mutableStateOf(false) }
    var vomiting by rememberSaveable { mutableStateOf(false) }
    val giveable = remember(state, now) {
        pill?.let { p ->
            val logs = state.doseLogs.associateBy { it.key }
            (Schedule.carriedOver(listOf(p), logs, now) + Schedule.itemsOn(listOf(p), logs, now.toLocalDate(), now)).firstOrNull { it.canGive }
        }
    }
    val window = type.windowHours

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("J'ai oublié ma pilule") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Ça arrive à tout le monde 💛", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Réponds à quelques questions : je te dis quoi faire, étape par étape. Tes réponses ne sont pas gardées.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // ── Which pill ──
            Text("Ta pilule", style = MaterialTheme.typography.titleMedium)
            if (pill != null) Text(pill.displayName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillType.entries.forEach { t ->
                    FilterChip(selected = type == t, onClick = { type = t; answered = false }, label = { Text(t.label) })
                }
            }
            Text(
                "${type.example} · tu peux encore la prendre jusqu'à ${type.windowHours} h après l'heure prévue sans perdre en protection.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ── How late ──
            Text("Combien de retard ?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = lateness == Lateness.WITHIN, onClick = { lateness = Lateness.WITHIN }, label = { Text("Moins de $window h") })
                FilterChip(selected = lateness == Lateness.BEYOND, onClick = { lateness = Lateness.BEYOND }, label = { Text("Plus de $window h") })
                FilterChip(selected = lateness == Lateness.TWO_OR_MORE, onClick = { lateness = Lateness.TWO_OR_MORE }, label = { Text("2 comprimés ou plus oubliés") })
            }
            if (detected.lateMinutes != null && lateness != null) {
                Text(
                    "D'après tes prises, ton comprimé a ${detected.lateMinutes / 60} h ${"%02d".format(detected.lateMinutes % 60)} de retard.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ── Where in the pack ──
            if (type.combined) {
                Text("Où en es-tu dans la plaquette ?", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PackPhase.entries.forEach { p ->
                        FilterChip(selected = phase == p, onClick = { phase = p }, label = { Text(p.label.replaceFirstChar { it.uppercase() }) })
                    }
                }
                if (pill?.pill != null) {
                    val pos = (pill.pill.position(now.toLocalDate()) ?: 0) + 1
                    Text("Aujourd'hui, c'est le jour $pos de ta plaquette.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // ── Sex without a condom ──
            Text("Un rapport sans préservatif depuis l'oubli, ou dans la semaine d'avant ?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = answered && unprotected == true, onClick = { unprotected = true; answered = true }, label = { Text("Oui") })
                FilterChip(selected = answered && unprotected == false, onClick = { unprotected = false; answered = true }, label = { Text("Non") })
                FilterChip(selected = answered && unprotected == null, onClick = { unprotected = null; answered = true }, label = { Text("Je préfère ne pas répondre") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("J'ai vomi dans les 3 h après ma pilule, ou j'ai une forte diarrhée", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = vomiting, onCheckedChange = { vomiting = it })
            }

            // ── The advice ──
            val l = lateness
            if (l == null || !answered) {
                Text(
                    "Choisis le retard et réponds à la question sur le rapport : les conseils apparaissent juste en dessous.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val advice = PillMissed.advise(PillSituation(type, phase, l, unprotected, vomiting))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = when (advice.tone) {
                            PillTone.FINE -> MaterialTheme.colorScheme.surfaceContainerHigh
                            PillTone.CAUTION -> MaterialTheme.colorScheme.secondaryContainer
                            PillTone.QUICK -> MaterialTheme.colorScheme.tertiaryContainer
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(advice.headline, style = MaterialTheme.typography.titleMedium)
                        advice.steps.forEachIndexed { i, step -> Text("${i + 1}.  $step", style = MaterialTheme.typography.bodyMedium) }
                        if (advice.skipBreak) Text("Tes règles peuvent venir plus tard ou être légères : c'est attendu.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (giveable != null) {
                    Button(onClick = { onTake(giveable) }, modifier = Modifier.fillMaxWidth()) { Text("💊  Je la prends maintenant") }
                }
                if (advice.emergency || advice.emergencyIfSex) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (advice.emergency) "La contraception d'urgence" else "Si tu as eu un rapport sans préservatif : la contraception d'urgence",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            PillMissed.EMERGENCY.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Un doute ? Appelle", style = MaterialTheme.typography.titleSmall)
                            Text("Ton pharmacien, ou la ligne du Planning familial : gratuite et anonyme.", style = MaterialTheme.typography.bodySmall)
                        }
                        FilledTonalButton(onClick = { onCall(PillMissed.HELP_DIAL) }) { Text("📞  ${PillMissed.HELP_NUMBER}") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("D'où viennent ces conseils ?", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    InfoButton("D'où viennent ces conseils ?", PillMissed.SOURCES)
                }
            }
        }
    }
}
