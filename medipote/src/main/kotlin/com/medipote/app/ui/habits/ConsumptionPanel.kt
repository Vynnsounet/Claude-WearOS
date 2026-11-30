package com.medipote.app.ui.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.data.ConsumptionKind
import com.medipote.app.domain.Consumptions
import com.medipote.app.ui.components.Fold
import com.medipote.app.ui.components.InfoButton
import java.time.LocalDate

/**
 * « Mes consommations »: what the person chose to follow, one card per kind, with today's count and the week in plain words.
 * No points, no streak, no colour for « too much ». The numbers to call only appear when asked for.
 */
@Composable
fun ConsumptionPanel(
    state: AppState,
    today: LocalDate,
    onSet: (ConsumptionKind, String, Int) -> Unit,
    onCall: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val kinds = Consumptions.kinds(state)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Rien que pour toi", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            InfoButton(
                "Mes consommations",
                "Ni points, ni série, ni score : seulement ce que tu notes, les totaux de la semaine et les jours sans. Un jour où tu n'as rien noté compte comme un jour sans. " +
                    "Tout reste sur ton téléphone. Ça n'apparaît dans le rapport du médecin que si tu le coches.",
            )
        }
        kinds.forEach { kind ->
            when (kind) {
                ConsumptionKind.OTHER -> OtherCard(state, today, onSet)
                else -> KindCard(state, today, kind, "", onSet)
            }
        }
        val notes = Consumptions.notes(state, today)
        if (notes.isNotEmpty()) {
            Fold(
                "habits:notes", "À savoir avec tes traitements",
                info = "Des repères généraux, tirés des notices courantes, à faire relire par un pharmacien. La notice et ton pharmacien passent toujours avant.",
            ) {
                notes.forEach { n ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${n.emoji}  ${n.treatment}", style = MaterialTheme.typography.titleSmall)
                            Text(n.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        var helpOpen by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { helpOpen = !helpOpen }, modifier = Modifier.fillMaxWidth()) {
            Text(if (helpOpen) "Masquer les numéros" else "💬  Besoin d'en parler ?")
        }
        if (helpOpen) {
            Consumptions.HELP.forEach { h ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.name, style = MaterialTheme.typography.titleSmall)
                            Text(h.about, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onCall(h.dial) }) { Text("📞  ${h.number}") }
                    }
                }
            }
            Text(
                "Des écoutants, sans jugement. Tu n'es pas obligé·e d'arrêter quoi que ce soit pour appeler.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
        TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("⚙️  Choisir ce que je suis") }
    }
}

@Composable
private fun KindCard(state: AppState, today: LocalDate, kind: ConsumptionKind, name: String, onSet: (ConsumptionKind, String, Int) -> Unit, enabled: Boolean = true) {
    val count = Consumptions.countOn(state, today, kind, name)
    val week = Consumptions.summary(state, kind, today)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${kind.emoji}  ${if (name.isNotBlank()) name else kind.label}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (kind == ConsumptionKind.ALCOHOL) {
                    InfoButton(
                        "Un verre standard",
                        "Un verre standard contient 10 g d'alcool : 25 cl de bière à 5°, 10 cl de vin à 12°, 6 cl d'apéritif à 18° ou 3 cl d'alcool fort à 40°. " +
                            Consumptions.alcoholReference(week),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Aujourd'hui", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = { onSet(kind, name, count - 1) }, enabled = enabled && count > 0) {
                    Icon(Icons.Rounded.Remove, "Un de moins : ${kind.label}${if (name.isNotBlank()) " $name" else ""}")
                }
                Text("$count", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
                FilledTonalIconButton(onClick = { onSet(kind, name, count + 1) }, enabled = enabled) {
                    Icon(Icons.Rounded.Add, "Un de plus : ${kind.label}${if (name.isNotBlank()) " $name" else ""}")
                }
            }
            Text(
                kind.unit.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("7 jours : ${Consumptions.weekLine(week)}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun OtherCard(state: AppState, today: LocalDate, onSet: (ConsumptionKind, String, Int) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val recent = Consumptions.otherNames(state, today)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(40) }, singleLine = true,
            label = { Text("💊  Autre : le nom") }, modifier = Modifier.fillMaxWidth(),
        )
        if (recent.isNotEmpty()) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.take(6).forEach { n -> AssistChip(onClick = { name = n }, label = { Text(n) }) }
            }
        }
        KindCard(state, today, ConsumptionKind.OTHER, name.trim(), onSet, enabled = name.isNotBlank())
    }
}
