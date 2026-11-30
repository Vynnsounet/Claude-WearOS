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
import com.medipote.app.data.VapeSettings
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
    onVape: (puffs: Int, ml: Double) -> Unit = { _, _ -> },
    onVapeSettings: ((VapeSettings) -> VapeSettings) -> Unit = {},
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
                ConsumptionKind.VAPE -> VapeCard(state, today, onVape, onVapeSettings)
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

/** Strengths of liquid people buy, and what a puff takes: one tap each, the exact value always possible with − and +. */
private val STRENGTHS = listOf(0.0, 3.0, 6.0, 12.0, 18.0, 20.0)
private val PUFFS = listOf(0.01, 0.02, 0.03, 0.04, 0.05)

private fun mgText(x: Double) = if (x == x.toInt().toDouble()) "${x.toInt()}" else "%.1f".format(java.util.Locale.FRANCE, x)
private fun mlText(x: Double) = "%.3f".format(java.util.Locale.FRANCE, x).trimEnd('0').trimEnd(',')

/**
 * The vape, apart from the cigarettes: puffs and/or liquid, turned into milligrams of nicotine with the liquid the person chose, and
 * into cigarettes as a range (≈), never as a measure.
 */
@Composable
private fun VapeCard(state: AppState, today: LocalDate, onVape: (Int, Double) -> Unit, onSettings: ((VapeSettings) -> VapeSettings) -> Unit) {
    val v = state.settings.consumption.vape
    val puffs = Consumptions.totalOn(state, today, ConsumptionKind.VAPE)
    val ml = Consumptions.mlOn(state, today)
    val mg = Consumptions.mgOn(state, today)
    val week = Consumptions.summary(state, ConsumptionKind.VAPE, today)
    var mine by rememberSaveable { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${ConsumptionKind.VAPE.emoji}  Vape", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                InfoButton(
                    "Nicotine de la vape",
                    "La quantité de nicotine = bouffées × liquide par bouffée × dosage du liquide. Le liquide par bouffée dépend de ton appareil et de sa puissance (environ 0,01 à 0,05 ml), " +
                        "et le corps n'absorbe pas pareil la nicotine d'une cigarette et celle d'une vape (une cigarette en fait absorber environ 1 à 2 mg). " +
                        "L'équivalent en cigarettes est donc une fourchette, pas une mesure : l'écart peut aller du simple au double.",
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bouffées aujourd'hui", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = { onVape(-10, 0.0) }, enabled = puffs > 0) { Text("−10") }
                FilledTonalIconButton(onClick = { onVape(-1, 0.0) }, enabled = puffs > 0) { Icon(Icons.Rounded.Remove, "Une bouffée de moins") }
                Text("$puffs", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp))
                FilledTonalIconButton(onClick = { onVape(1, 0.0) }) { Icon(Icons.Rounded.Add, "Une bouffée de plus") }
                FilledTonalIconButton(onClick = { onVape(10, 0.0) }) { Text("+10") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ou le liquide utilisé", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = { onVape(0, -0.5) }, enabled = ml > 0.0) { Icon(Icons.Rounded.Remove, "Un demi-millilitre de moins") }
                Text("${mlText(ml).ifEmpty { "0" }} ml", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(72.dp))
                FilledTonalIconButton(onClick = { onVape(0, 0.5) }) { Icon(Icons.Rounded.Add, "Un demi-millilitre de plus") }
            }
            Consumptions.nicotineLine(mg)?.let { Text("Aujourd'hui : $it", style = MaterialTheme.typography.bodyMedium) }
            Text("7 jours : ${Consumptions.weekLine(week)}", style = MaterialTheme.typography.bodyMedium)
            Consumptions.nicotineLine(week.mg)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onClick = { mine = !mine }) { Text(if (mine) "Masquer mon matériel" else "⚙️  Mon liquide : ${mgText(v.mgMl)} mg/ml · ${mlText(v.mlPerPuff)} ml par bouffée") }
            if (mine) {
                Text("Dosage de nicotine du liquide (mg/ml)", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    STRENGTHS.forEach { x ->
                        androidx.compose.material3.FilterChip(selected = v.mgMl == x, onClick = { onSettings { it.copy(mgMl = x) } }, label = { Text(mgText(x)) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Une valeur précise", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    FilledTonalIconButton(onClick = { onSettings { it.copy(mgMl = (it.mgMl - 1).coerceAtLeast(0.0)) } }, enabled = v.mgMl > 0.0) { Icon(Icons.Rounded.Remove, "Un mg/ml de moins") }
                    Text(mgText(v.mgMl), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
                    FilledTonalIconButton(onClick = { onSettings { it.copy(mgMl = (it.mgMl + 1).coerceAtMost(50.0)) } }) { Icon(Icons.Rounded.Add, "Un mg/ml de plus") }
                }
                Text("Liquide par bouffée (ml)", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PUFFS.forEach { x ->
                        androidx.compose.material3.FilterChip(selected = v.mlPerPuff == x, onClick = { onSettings { it.copy(mlPerPuff = x) } }, label = { Text(mlText(x)) })
                    }
                }
                Text(
                    "Ce que tu as déjà noté garde le liquide de l'époque : changer de flacon ne réécrit pas le passé.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
