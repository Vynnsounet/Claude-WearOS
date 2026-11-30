package com.medipote.app.ui.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.domain.DayEnd
import com.medipote.app.domain.Water
import com.medipote.app.ui.motivation.FacePicker
import java.time.LocalDate

/** What the page can do: every note of a day, on one page. */
data class NoteDayActions(
    val onMood: (Int?) -> Unit = {},
    val onForm: (Int?) -> Unit = {},
    val onDrink: (Int) -> Unit = {},
    val onNight: () -> Unit = {},
    val onEvening: () -> Unit = {},
    val onSymptoms: (() -> Unit)? = null,
    val onJournal: () -> Unit = {},
    val onConsumptions: (() -> Unit)? = null,
)

/**
 * « Noter ma journée »: the night, the mood, the form, the water and the evening on one page, each shown as already
 * noted or not, with the quickest way to note it. Nothing is required: leave whenever you like.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDayScreen(state: AppState, date: LocalDate, actions: NoteDayActions, onBack: () -> Unit) {
    val items = DayEnd.items(state, date).associateBy { it.key }
    val entry = state.entryFor(date)
    val water = state.settings.water
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Noter ma journée") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Tout ce qu'on peut noter de ta journée, au même endroit. Rien n'est obligatoire.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DayCard(items.getValue("mood").emoji, "Mon humeur", items.getValue("mood").done) {
                FacePicker(entry.mental, "Humeur", actions.onMood)
            }
            DayCard(items.getValue("form").emoji, "Ma forme", items.getValue("form").done) {
                FacePicker(entry.physical, "Forme", actions.onForm)
            }
            val ml = Water.ml(entry, water)
            DayCard(items.getValue("water").emoji, "Mon eau", items.getValue("water").done, items.getValue("water").summary) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(water.glassMl, 500).distinct().forEach { q ->
                        FilledTonalButton(onClick = { actions.onDrink(q) }) { Text("+ ${Water.format(q)}") }
                    }
                }
                if (ml > 0) Text("Total : ${Water.format(ml)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DayLink(items.getValue("night").emoji, "Ma nuit", items.getValue("night").done, items.getValue("night").summary ?: "Pas encore notée", actions.onNight)
            DayLink(items.getValue("evening").emoji, "Ma soirée", items.getValue("evening").done, items.getValue("evening").summary ?: "Café, repas, écrans, sortie…", actions.onEvening)
            actions.onSymptoms?.let { DayLink("🌡️", "Un symptôme", false, "Douleur, fatigue, ce qui pèse", it) }
            actions.onConsumptions?.let { DayLink("🍃", "Mes consommations", false, "Ce que je suis, rien que pour moi", it) }
            DayLink("📖", "Un mot dans mon journal", entry.notes.isNotBlank() || entry.reflection.isNotBlank(), null, actions.onJournal)
            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Terminé") }
        }
    }
}

@Composable
private fun DayCard(emoji: String, title: String, done: Boolean, summary: String? = null, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$emoji  $title", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (summary != null) Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (done) Text("  ✓", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

@Composable
private fun DayLink(emoji: String, title: String, done: Boolean, subtitle: String?, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (done) Text("✓  ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
