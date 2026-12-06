package com.medipote.app.ui.pain

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.data.PainEntry
import com.medipote.app.domain.Pain
import com.medipote.app.ui.components.DateField
import com.medipote.app.ui.components.Disclaimer
import com.medipote.app.ui.components.Fold
import com.medipote.app.ui.components.InfoButton
import com.medipote.app.ui.components.SectionTitle
import com.medipote.app.ui.components.TimePickerModal
import com.medipote.app.ui.components.dayMonth
import com.medipote.app.ui.components.hourMinute
import com.medipote.app.ui.stats.BarChart
import com.medipote.app.ui.stats.PeriodSelector
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * « Douleurs » : the diary of where it hurts, when and how much out of 10, with as many notes a day as one wants. Followed over time, shown to a doctor,
 * and, if it helps, a support for a disability file. Nothing here is a diagnosis, and nothing leaves the phone until it is sent.
 */
@Composable
fun PainPanel(state: AppState, now: LocalDateTime, onNew: () -> Unit, onOpen: (String) -> Unit, onReport: () -> Unit) {
    var days by rememberSaveable { mutableIntStateOf(30) }
    val today = now.toLocalDate()
    val summary = remember(state.painLog, today, days) { Pain.summary(state, today, days) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Où ça fait mal, quand, à combien ?", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Une note à chaque fois que tu le veux : dans la journée, plusieurs fois. C'est comme ça qu'on voit comment la douleur évolue.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text("🩹  Noter une douleur") }
            }
        }
        PeriodSelector(listOf(7 to "7 j", 30 to "30 j", 90 to "90 j"), days, { days = it })
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sur ${days} jours", style = MaterialTheme.typography.titleMedium)
                if (summary.entries == 0) {
                    Text("Rien de noté sur cette période.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Pain.lines(summary).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        if (summary.entries > 0) {
            // The strongest note of each day (of each week beyond a month).
            val daily = remember(state.painLog, today, days) {
                val d = Pain.dailyMax(state, today, days)
                if (days <= 30) d else d.chunked(7).map { week -> week.filterNotNull().maxOrNull() }
            }
            val weekly = days > 30
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("La douleur la plus forte de chaque ${if (weekly) "semaine" else "jour"}", style = MaterialTheme.typography.titleMedium)
                    BarChart(
                        values = daily.map { (it ?: 0).toFloat() },
                        axisLabels = mapOf(0 to if (weekly) "il y a ${daily.size} sem." else today.minusDays(days - 1L).format(dayMonth), daily.lastIndex to if (weekly) "cette sem." else "auj."),
                        describe = { i -> (daily[i]?.let { "$it/10" } ?: "pas de note") },
                        maxValue = 10f,
                        gridLabel = { "${it.toInt()}" },
                    )
                }
            }
        }
        val recent = remember(state.painLog) { state.painLog.sortedByDescending { it.at }.take(30) }
        if (recent.isNotEmpty()) {
            Text("Mes dernières notes", style = MaterialTheme.typography.titleMedium)
            recent.forEach { e ->
                Surface(onClick = { onOpen(e.id) }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${e.at.format(dayMonth)} · ${e.at.format(hourMinute)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Pain.placesWithLevels(e), style = MaterialTheme.typography.bodyLarge)
                            val more = (e.kinds.map(Pain::kindLabel) + e.impacts.map { "gêne : ${Pain.impactLabel(it).lowercase()}" }).joinToString(" · ")
                            if (more.isNotEmpty()) Text(more, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${e.intensity}/10", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        Fold(
            "pain:mdph", "Pour un dossier MDPH",
            info = "La MDPH décide d'après le dossier : le certificat médical rempli par ton médecin compte avant tout. Ce journal ne le remplace pas et ne garantit aucune décision.",
        ) {
            Text(
                "Ton médecin remplit le certificat médical ; ce qui l'aide, et aide la MDPH, c'est de voir à quelle fréquence, à quel point et comment la douleur gêne ta vie de tous les jours. " +
                    "Plus tu notes à plusieurs moments de la journée et pendant plusieurs semaines, plus le journal est utile. " +
                    "Garde aussi tes comptes rendus, examens et ordonnances (dans le Carnet de santé).",
                style = MaterialTheme.typography.bodyMedium,
            )
            FilledTonalButton(onClick = onReport, modifier = Modifier.fillMaxWidth()) { Text("📄  Préparer mon journal de douleur (PDF)") }
        }
        Disclaimer("Ce journal est tenu par toi : ce sont des observations, pas un diagnostic. Parles-en à ton médecin, surtout si la douleur est nouvelle, forte ou qu'elle dure.")
    }
}

/** A note of the diary: when, where (the body to touch), how much out of 10, and if wanted what kind and what it made hard. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PainEntryScreen(existing: PainEntry?, now: LocalDateTime, onSave: (PainEntry) -> Unit, onDelete: () -> Unit, onBack: () -> Unit) {
    val start = existing?.at ?: now.withSecond(0).withNano(0)
    var date by rememberSaveable { mutableStateOf(start.toLocalDate()) }
    var minute by rememberSaveable { mutableIntStateOf(start.hour * 60 + start.minute) }
    var zones by rememberSaveable { mutableStateOf(existing?.zones ?: emptyList()) }
    // How much each place hurt, as « id=level » (a list saves cleanly): the places chosen without a level yet have none.
    var levelsRaw by rememberSaveable { mutableStateOf(existing?.let { e -> e.zones.map { "$it=${Pain.level(e, it)}" } } ?: emptyList()) }
    val levels = remember(levelsRaw) { levelsRaw.mapNotNull { it.split('=').let { p -> p.getOrNull(1)?.toIntOrNull()?.let { n -> p[0] to n } } }.toMap() }
    fun setLevel(id: String, n: Int) { levelsRaw = levelsRaw.filter { !it.startsWith("$id=") } + "$id=$n" }
    var kinds by rememberSaveable { mutableStateOf(existing?.kinds ?: emptyList()) }
    var impacts by rememberSaveable { mutableStateOf(existing?.impacts ?: emptyList()) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val at = LocalDateTime.of(date, LocalTime.of(minute / 60, minute % 60))
    val future = at.isAfter(now.plusMinutes(5))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Noter une douleur" else "Modifier la note") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
                actions = { if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Supprimer") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        val lv = zones.associateWith { levels[it] ?: 0 }
                        onSave(PainEntry(existing?.id ?: UUID.randomUUID().toString(), at, zones, lv.values.maxOrNull() ?: 0, lv, kinds, impacts, note))
                    },
                    enabled = zones.isNotEmpty() && zones.all { it in levels } && !future,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                ) { Text("Enregistrer") }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("Quand ?")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DateField("Jour", date, { date = it }, modifier = Modifier.weight(1f), maxDate = now.toLocalDate())
                OutlinedButton(onClick = { pickTime = true }) { Text("%02d:%02d".format(minute / 60, minute % 60)) }
            }
            if (future) Text("L'heure est dans le futur : choisis un moment déjà passé.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Text("Ça compte pour le moment où ça a fait mal, pas pour celui où tu notes : tu peux noter plus tard.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle("Où ça fait mal ?")
            PainMap(zones, { zones = it })

            SectionTitle("À combien sur 10 ?")
            if (zones.isEmpty()) {
                Text("Choisis d'abord où ça fait mal : tu noteras ensuite l'intensité de chaque endroit.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                if (zones.size >= 2) {
                    Text("Même intensité partout", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        (0..10).forEach { n -> FilterChip(selected = zones.all { levels[it] == n }, onClick = { zones.forEach { z -> setLevel(z, n) } }, label = { Text("$n") }) }
                    }
                }
                zones.forEach { id ->
                    val label = Pain.zoneOf(id)?.label ?: id
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                (0..10).forEach { n -> FilterChip(selected = levels[id] == n, onClick = { setLevel(id, n) }, label = { Text("$n") }) }
                            }
                            levels[id]?.let { Text("$it/10 : ${Pain.word(it)}", style = MaterialTheme.typography.bodySmall) }
                                ?: Text("0 = pas de douleur · 10 = la pire douleur imaginable", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Fold("pain:kinds", "Comment c'est ? (facultatif)", defaultOpen = kinds.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pain.KINDS.forEach { (id, label) ->
                        FilterChip(selected = id in kinds, onClick = { kinds = if (id in kinds) kinds - id else kinds + id }, label = { Text(label) })
                    }
                }
            }
            Fold("pain:impacts", "Qu'est-ce que ça rend difficile ? (facultatif)", defaultOpen = impacts.isNotEmpty(), info = "C'est ce que ton médecin et la MDPH regardent : le retentissement sur ta vie de tous les jours.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pain.IMPACTS.forEach { (id, label) ->
                        FilterChip(selected = id in impacts, onClick = { impacts = if (id in impacts) impacts - id else impacts + id }, label = { Text(label) })
                    }
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it.take(300) }, label = { Text("Un mot (facultatif) : ce que tu faisais, ce que tu as pris…") },
                minLines = 2, modifier = Modifier.fillMaxWidth(),
            )
            Disclaimer("Si la douleur est nouvelle, très forte, ou s'accompagne de fièvre, d'une perte de force ou de sensibilité, ou d'une douleur dans la poitrine : appelle ton médecin, ou le 15 en cas d'urgence.", important = true)
            Spacer(Modifier.width(1.dp))
        }
    }
    if (pickTime) TimePickerModal(minute, onDismiss = { pickTime = false }) { minute = it; pickTime = false }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer cette note ?") },
            text = { Text("Elle disparaît du journal de douleur.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}
