package com.medipote.app.ui.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.medipote.app.data.AppState
import com.medipote.app.data.CustomDrink
import com.medipote.app.domain.Beverage
import com.medipote.app.domain.BeverageGroup
import com.medipote.app.domain.Beverages
import com.medipote.app.domain.DrinkTotals
import com.medipote.app.domain.Water
import com.medipote.app.ui.components.Fold
import com.medipote.app.ui.components.InfoButton
import java.time.LocalDate

/**
 * « Mes boissons »: what is in the day's drinks (water contained, energy, sugars, fat, protein, salt, caffeine), a bank of the usual
 * drinks with typical values, and the person's own drinks described with the numbers of a label for 100 ml. Only the drinks: it says
 * nothing of the food. No score: the WHO reference is given as a reference.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeveragesPanel(
    state: AppState,
    today: LocalDate,
    onAdd: (kind: String, ml: Int) -> Unit,
    onRemove: (index: Int) -> Unit,
    onSaveCustom: (CustomDrink) -> Unit,
    onArchiveCustom: (String) -> Unit,
    onPureOnly: (Boolean) -> Unit,
) {
    val w = state.settings.water
    val totals = Beverages.totals(state, today)
    val entry = Water.normalized(state.entryFor(today), w)
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val all = remember(w) { Beverages.all(w) }
    val chosen = picked?.let { id -> all.firstOrNull { it.id == id } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TodayCard(totals, entry.drinks.size)

        Text("Qu'est-ce que j'ai bu ?", style = MaterialTheme.typography.titleMedium)
        BeverageGroup.entries.forEach { group ->
            val list = all.filter { it.group == group }
            if (list.isEmpty()) return@forEach
            Text("${group.emoji}  ${group.label}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                list.forEach { b ->
                    FilterChip(selected = picked == b.id, onClick = { picked = if (picked == b.id) null else b.id; creating = false }, label = { Text("${b.emoji} ${b.label}") })
                }
            }
        }
        chosen?.let { b -> ServingCard(b, onAdd = { ml -> onAdd(b.id, ml); picked = null }, onEdit = if (b.custom) ({ editing = b.id; creating = true; picked = null }) else null, onArchive = if (b.custom) ({ onArchiveCustom(b.id); picked = null }) else null) }

        if (!creating) {
            OutlinedButton(onClick = { creating = true; editing = null; picked = null }, modifier = Modifier.fillMaxWidth()) { Text("➕  Ma boisson (avec son étiquette)") }
        } else {
            val existing = w.customDrinks.firstOrNull { it.id == editing }
            CustomDrinkForm(existing, onSave = { onSaveCustom(it); creating = false; editing = null }, onCancel = { creating = false; editing = null })
        }

        if (entry.drinks.isNotEmpty()) {
            Fold("drinks:today", "Ce que j'ai bu aujourd'hui") {
                entry.drinks.forEachIndexed { i, d ->
                    val b = Beverages.find(w, d.kind)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${d.at.toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }} · ${b?.emoji ?: "💧"} ${b?.label ?: "Eau"} · ${d.ml} ml" +
                                if (Beverages.counted(w, d) == 0.0) " (non compté)" else "",
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onRemove(i) }) { Icon(Icons.Rounded.Close, "Retirer cette boisson") }
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ne compter que l'eau et les tisanes", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            InfoButton(
                "Ce qui compte pour l'objectif",
                "Par défaut, chaque boisson compte pour l'eau qu'elle contient (un soda de 33 cl compte pour environ 29 cl d'eau), sans l'alcool. " +
                    "Si tu préfères ne compter que l'eau et les tisanes, coche ceci : les autres boissons restent notées, mais ne comptent pas pour l'objectif.",
            )
            androidx.compose.material3.Switch(checked = w.pureOnly, onCheckedChange = onPureOnly)
        }
    }
}

@Composable
private fun TodayCard(t: DrinkTotals, count: Int) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Aujourd'hui, dans mes boissons", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                InfoButton(
                    "Mes boissons",
                    "Seulement ce que tu as bu : ça ne dit rien du sucre ni de l'énergie de tes repas. Les valeurs de la banque sont typiques et ne remplacent pas l'étiquette de ta boisson. " +
                        Beverages.WHO_TEXT + " Ce sont des repères, pas un jugement.",
                )
            }
            if (count == 0) {
                Text("Rien de noté pour l'instant : choisis une boisson plus bas.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("💧  ${Water.format(t.waterMl)} d'eau contenue (sur ${Water.format(t.ml)} bus)", style = MaterialTheme.typography.bodyLarge)
                Text("🍬  ${Beverages.grams(t.freeSugars)} de sucres libres · ${Beverages.cubesText(t.freeSugars)}", style = MaterialTheme.typography.bodyLarge)
                Text("⚡  ${t.kcal.toInt()} kcal${if (t.caffeineMg >= 1) " · ☕ ${t.caffeineMg.toInt()} mg de caféine" else ""}", style = MaterialTheme.typography.bodyMedium)
                Fold("drinks:nutrients", "Le détail", defaultOpen = false) {
                    NutrientLine("Matières grasses", Beverages.grams(t.fat), "dont saturées ${Beverages.grams(t.saturated)}")
                    NutrientLine("Glucides", Beverages.grams(t.carbs), "dont sucres ${Beverages.grams(t.sugars)}")
                    NutrientLine("Protéines", Beverages.grams(t.protein), null)
                    NutrientLine("Sel", Beverages.grams(t.salt), null)
                }
            }
        }
    }
}

@Composable
private fun NutrientLine(label: String, value: String, extra: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value + (extra?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServingCard(b: Beverage, onAdd: (Int) -> Unit, onEdit: (() -> Unit)?, onArchive: (() -> Unit)?) {
    var sizeMl by rememberSaveable(b.id) { mutableStateOf(b.sizes.first()) }
    var other by rememberSaveable(b.id) { mutableStateOf("") }
    val ml = other.toIntOrNull() ?: sizeMl
    val s = Beverages.serving(b, ml)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${b.emoji}  ${b.label}", style = MaterialTheme.typography.titleMedium)
            Text("Pour 100 ml : ${b.kcal.toInt()} kcal · sucres ${Beverages.grams(b.sugars)} · ${b.waterPct.toInt()} % d'eau", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                b.sizes.forEach { x -> FilterChip(selected = other.isEmpty() && sizeMl == x, onClick = { sizeMl = x; other = "" }, label = { Text("$x ml") }) }
            }
            OutlinedTextField(
                value = other, onValueChange = { v -> other = v.filter { it.isDigit() }.take(4) }, singleLine = true,
                label = { Text("Autre quantité (ml)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "$ml ml : ${s.kcal.toInt()} kcal · ${Beverages.grams(s.freeSugars)} de sucres libres (${Beverages.cubesText(s.freeSugars)}) · ${Water.format(s.waterMl)} d'eau" +
                    if (b.alcohol) " · l'alcool n'est pas compté dans l'objectif d'eau" else "",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAdd(ml) }, enabled = Water.valid(ml)) { Text("Ajouter $ml ml") }
                onEdit?.let { TextButton(onClick = it) { Text("Modifier") } }
                onArchive?.let { TextButton(onClick = it) { Text("Ranger") } }
            }
        }
    }
}

private fun num(s: String): Double? = s.replace(',', '.').trim().toDoubleOrNull()

/** Describes one's own drink the way a label does: per 100 ml. Everything but the name can stay empty (it counts as 0). */
@Composable
private fun CustomDrinkForm(existing: CustomDrink?, onSave: (CustomDrink) -> Unit, onCancel: () -> Unit) {
    fun show(x: Double?) = x?.takeIf { it != 0.0 }?.let { if (it == it.toInt().toDouble()) "${it.toInt()}" else "$it".replace('.', ',') } ?: ""
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var kcal by rememberSaveable { mutableStateOf(show(existing?.kcal)) }
    var fat by rememberSaveable { mutableStateOf(show(existing?.fat)) }
    var sat by rememberSaveable { mutableStateOf(show(existing?.saturated)) }
    var carbs by rememberSaveable { mutableStateOf(show(existing?.carbs)) }
    var sugars by rememberSaveable { mutableStateOf(show(existing?.sugars)) }
    var protein by rememberSaveable { mutableStateOf(show(existing?.protein)) }
    var salt by rememberSaveable { mutableStateOf(show(existing?.salt)) }
    var water by rememberSaveable { mutableStateOf(show(existing?.waterPct)) }
    var caffeine by rememberSaveable { mutableStateOf(show(existing?.caffeineMg)) }
    var alcohol by rememberSaveable { mutableStateOf(existing?.alcohol ?: false) }
    var hot by rememberSaveable { mutableStateOf(existing?.hot ?: false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (existing == null) "Ma boisson" else "Modifier ma boisson", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                InfoButton(
                    "Les valeurs pour 100 ml",
                    "Recopie l'étiquette, colonne « pour 100 ml » (si elle est donnée pour une portion, divise par sa taille). Ce que tu laisses vide compte pour 0. " +
                        "Les sucres de ta boisson comptent comme des sucres libres. Sans « % d'eau », je le déduis : ce qui n'est ni gras, ni glucide, ni protéine, ni sel.",
                )
            }
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true, label = { Text("Nom") }, modifier = Modifier.fillMaxWidth())
            Field("Énergie (kcal)", kcal) { kcal = it }
            Field("Matières grasses (g)", fat) { fat = it }
            Field("dont acides gras saturés (g)", sat) { sat = it }
            Field("Glucides (g)", carbs) { carbs = it }
            Field("dont sucres (g)", sugars) { sugars = it }
            Field("Protéines (g)", protein) { protein = it }
            Field("Sel (g)", salt) { salt = it }
            Field("Part d'eau (%), si tu la connais", water) { water = it }
            Field("Caféine (mg pour 100 ml), si tu la connais", caffeine) { caffeine = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Contient de l'alcool", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = alcohol, onCheckedChange = { alcohol = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Se boit chaud", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = hot, onCheckedChange = { hot = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onSave(
                            CustomDrink(
                                id = existing?.id ?: "c:${java.util.UUID.randomUUID().toString().take(8)}", name = name, emoji = existing?.emoji ?: "🥤",
                                kcal = num(kcal) ?: 0.0, fat = num(fat) ?: 0.0, saturated = num(sat) ?: 0.0, carbs = num(carbs) ?: 0.0, sugars = num(sugars) ?: 0.0,
                                protein = num(protein) ?: 0.0, salt = num(salt) ?: 0.0, waterPct = num(water), caffeineMg = num(caffeine) ?: 0.0,
                                alcohol = alcohol, hot = hot,
                            ),
                        )
                    },
                ) { Text("Enregistrer") }
                TextButton(onClick = onCancel) { Text("Annuler") }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { v -> onChange(v.filter { it.isDigit() || it == ',' || it == '.' }.take(7)) }, singleLine = true,
        label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
    )
}
