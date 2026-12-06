package com.medipote.app.ui.treatments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medipote.app.data.Anchor
import com.medipote.app.data.DoseTime
import com.medipote.app.data.DoseUnit
import com.medipote.app.data.Drug
import com.medipote.app.data.DrugGuide
import com.medipote.app.data.Treatment
import com.medipote.app.ui.components.DateField
import com.medipote.app.ui.components.Disclaimer
import com.medipote.app.ui.components.SectionTitle
import com.medipote.app.ui.components.TimePickerModal
import com.medipote.app.ui.theme.AppTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

private val PRESETS = listOf(
    "1×/jour" to listOf(8 * 60),
    "2×/jour" to listOf(8 * 60, 20 * 60),
    "3×/jour" to listOf(8 * 60, 13 * 60, 20 * 60),
    "4×/jour" to listOf(8 * 60, 12 * 60, 16 * 60, 20 * 60),
)

private fun nextQuantity(q: Double, up: Boolean): Double {
    val steps = listOf(0.25, 0.5, 0.75, 1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0, 12.0, 15.0, 20.0, 25.0, 30.0, 40.0, 50.0)
    val i = steps.indexOfFirst { it >= q }.let { if (it < 0) steps.lastIndex else it }
    return if (up) steps[(i + 1).coerceAtMost(steps.lastIndex)] else steps[(i - 1).coerceAtLeast(0)]
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TreatmentEditorScreen(
    existing: Treatment?,
    drug: Drug?,
    customName: String,
    /** The dosage read on a scanned box. */
    presetStrength: String = "",
    asNeededDefault: Boolean = false,
    allergies: List<String>,
    today: LocalDate,
    /** The person's other treatments, to tell when two are taken too close to each other. */
    others: List<Treatment> = emptyList(),
    /** The person's usual times (wake-up, meals, bedtime), for doses tied to them; [onRoutine] changes them. */
    routine: com.medipote.app.data.Routine = com.medipote.app.data.Routine(),
    onRoutine: ((com.medipote.app.data.Routine) -> com.medipote.app.data.Routine) -> Unit = {},
    onSave: (Treatment) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: drug?.dci ?: customName) }
    var strength by remember { mutableStateOf(existing?.strength ?: presetStrength.ifBlank { drug?.strengths?.firstOrNull().orEmpty() }) }
    var unit by remember { mutableStateOf(existing?.unit ?: drug?.unit ?: DoseUnit.TABLET) }
    val doses = remember { mutableStateListOf<DoseTime>().apply { addAll(existing?.doses ?: listOf(DoseTime(8 * 60))) } }
    var days by remember { mutableStateOf(existing?.daysOfWeek ?: Treatment.ALL_DAYS) }
    var startDate by remember { mutableStateOf(existing?.startDate ?: today) }
    var endDate by remember { mutableStateOf(existing?.endDate) }
    var withFood by remember { mutableStateOf(existing?.withFood ?: false) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var editingTime by remember { mutableStateOf<Int?>(null) }
    /** Whether the time being edited is the end of a window rather than the start. */
    var editingEnd by remember { mutableStateOf(false) }
    /** The usual time (breakfast…) being changed. */
    var editingRoutine by remember { mutableStateOf<com.medipote.app.data.Anchor?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var trackStock by remember { mutableStateOf(existing?.stock != null) }
    var stockText by remember { mutableStateOf(existing?.stock?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString().replace('.', ',') }.orEmpty()) }
    var packText by remember { mutableStateOf(existing?.packSize?.toString().orEmpty()) }
    var lowDays by remember { mutableIntStateOf(existing?.lowStockDays ?: 7) }
    var asNeeded by remember { mutableStateOf(existing?.asNeeded ?: asNeededDefault) }
    var prnQuantity by remember { mutableStateOf(existing?.prnQuantity ?: 1.0) }
    var hasMax by remember { mutableStateOf(existing?.maxPerDay != null) }
    var maxPerDay by remember { mutableIntStateOf(existing?.maxPerDay ?: 3) }
    var hasInterval by remember { mutableStateOf(existing?.minIntervalHours != null) }
    var minInterval by remember { mutableIntStateOf(existing?.minIntervalHours ?: 6) }
    var lowUnits by remember { mutableIntStateOf(existing?.lowStockUnits ?: 4) }
    // 0 = every day, 1 = some days of the week, 2 = every N days
    var rhythm by remember {
        mutableIntStateOf(
            when {
                (existing?.everyDays ?: 1) > 1 -> 2
                (existing?.daysOfWeek?.size ?: 7) < 7 -> 1
                else -> 0
            },
        )
    }
    var everyDays by remember { mutableIntStateOf((existing?.everyDays ?: 2).coerceAtLeast(2)) }
    // 0 = long term, 1 = until a date, 2 = for N days
    var durationMode by remember { mutableIntStateOf(if (existing?.endDate == null) 0 else 1) }
    var durationDays by remember {
        mutableIntStateOf(existing?.endDate?.let { (java.time.temporal.ChronoUnit.DAYS.between(existing.startDate, it) + 1).toInt().coerceIn(1, 365) } ?: 7)
    }
    var useSteps by remember { mutableStateOf(existing?.steps?.isNotEmpty() == true) }
    val steps = remember { mutableStateListOf<com.medipote.app.data.DoseStep>().apply { addAll(existing?.steps.orEmpty()) } }
    val stockValue = stockText.replace(',', '.').toDoubleOrNull()

    val allergyHits = remember(drug, allergies) { drug?.let { DrugGuide.allergyMatches(it, allergies) }.orEmpty() }
    val effectiveEnd = when (durationMode) {
        0 -> null
        2 -> startDate.plusDays(durationDays - 1L)
        else -> endDate
    }
    // Shown folded under "Plus d'options", with a summary of what's set.
    val hasOptions = remember {
        existing != null && (existing.steps.isNotEmpty() || existing.everyDays > 1 || existing.daysOfWeek.size < 7 || existing.endDate != null ||
            existing.stock != null || existing.withFood || existing.notes.isNotBlank() || existing.maxPerDay != null || existing.minIntervalHours != null)
    }
    val optionsSummary = if (asNeeded) {
        listOf(
            if (hasMax || hasInterval) "limites notées" else "sans limite",
            if (trackStock) "stock suivi" else "stock non suivi",
        ).joinToString(" · ")
    } else {
        listOfNotNull(
            when (rhythm) { 1 -> "certains jours"; 2 -> "tous les $everyDays jours"; else -> "tous les jours" },
            when (durationMode) { 0 -> "au long cours"; else -> "durée limitée" },
            if (trackStock) "stock suivi" else "stock non suivi",
            "pendant le repas".takeIf { withFood },
        ).joinToString(" · ")
    } + " · notes"
    val valid = name.isNotBlank() && (!trackStock || stockValue != null) &&
        (asNeeded || (doses.isNotEmpty() && (rhythm != 1 || days.isNotEmpty()) && (durationMode == 0 || (effectiveEnd != null && !effectiveEnd.isBefore(startDate)))))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Nouveau traitement" else "Modifier le traitement") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
                actions = {
                    if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Supprimer") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        onSave(
                            Treatment(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                drugId = existing?.drugId ?: drug?.id,
                                name = name.trim(),
                                strength = strength.trim(),
                                unit = unit,
                                doses = if (asNeeded) emptyList() else doses.map { d -> Anchor.of(d.anchor)?.let { d.copy(minuteOfDay = com.medipote.app.domain.Routines.minuteFor(routine, it, d.offsetMinutes)) } ?: d }.sortedBy { it.minuteOfDay }.distinctBy { it.minuteOfDay },
                                daysOfWeek = if (rhythm == 1) days else Treatment.ALL_DAYS,
                                startDate = startDate,
                                endDate = if (asNeeded) null else effectiveEnd,
                                everyDays = if (rhythm == 2 && !asNeeded) everyDays else 1,
                                steps = if (useSteps && !asNeeded) steps.sortedBy { it.from }.distinctBy { it.from } else emptyList(),
                                withFood = withFood,
                                notes = notes.trim(),
                                createdAt = existing?.createdAt,
                                stock = if (trackStock) stockValue else null,
                                packSize = if (trackStock) packText.toIntOrNull() else null,
                                lowStockDays = lowDays,
                                pill = if (asNeeded) null else existing?.pill,
                                asNeeded = asNeeded,
                                prnQuantity = prnQuantity,
                                maxPerDay = if (asNeeded && hasMax) maxPerDay else null,
                                minIntervalHours = if (asNeeded && hasInterval) minInterval else null,
                                lowStockUnits = lowUnits,
                            ),
                        )
                    },
                    enabled = valid,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                ) { Text("Enregistrer") }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (drug != null) DrugInfoCard(drug, showInfo) { showInfo = !showInfo }
            val precautionDrug = existing?.drugId ?: drug?.id
            PrecautionsCard(
                com.medipote.app.domain.Precautions.notes(precautionDrug) +
                    com.medipote.app.domain.Precautions.spacingOf(precautionDrug, if (asNeeded) emptyList() else doses.toList(), others.filter { it.id != existing?.id }),
            )

            if (allergyHits.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = AppTheme.status.criticalContainer)) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = AppTheme.status.critical)
                        Text(
                            "Attention : tu as signalé une allergie (${allergyHits.joinToString()}) qui pourrait concerner ce médicament. " +
                                "Vérifie avec ton médecin ou ton pharmacien.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nom du médicament") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StrengthField(strength, drug?.strengths.orEmpty(), { strength = it }, Modifier.weight(1f))
                UnitField(unit, { unit = it }, Modifier.weight(1f))
            }

            if (existing?.pill == null) {
                SectionTitle("Type de prise")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !asNeeded,
                        onClick = { asNeeded = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("À heures fixes") }
                    SegmentedButton(
                        selected = asNeeded,
                        onClick = { asNeeded = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("Si besoin") }
                }
                Text(
                    if (asNeeded) "Pas de rappel ni d'horaire : tu notes chaque prise quand tu en as besoin, avec son motif et son contexte."
                    else "Des rappels aux heures prévues, et ton compagnon est nourri à chaque prise.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(asNeeded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle("Prise habituelle")
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Quantité par prise", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { prnQuantity = nextQuantity(prnQuantity, false) }, enabled = prnQuantity > 0.25) {
                                Icon(Icons.Rounded.Remove, "Moins")
                            }
                            Text(unit.format(prnQuantity), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            IconButton(onClick = { prnQuantity = nextQuantity(prnQuantity, true) }) { Icon(Icons.Rounded.Add, "Plus") }
                        }
                    }
                }
            }

            AnimatedVisibility(!asNeeded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Posologie")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PRESETS.forEach { (label, times) ->
                    FilterChip(
                        selected = doses.map { it.minuteOfDay } == times,
                        onClick = {
                            val q = doses.firstOrNull()?.quantity ?: 1.0
                            doses.clear()
                            doses.addAll(times.map { DoseTime(it, q) })
                        },
                        label = { Text(label) },
                    )
                }
            }
            doses.forEachIndexed { index, dose ->
                DoseRow(
                    dose = dose,
                    unit = unit,
                    onTime = { editingEnd = false; editingTime = index },
                    onEnd = { editingEnd = true; editingTime = index },
                    onWindow = { until, remind -> doses[index] = dose.copy(untilMinute = until, remindEnd = remind, anchor = null, offsetMinutes = 0) },
                    routine = routine,
                    onAnchor = { a, off ->
                        doses[index] = if (a == null) dose.copy(anchor = null, offsetMinutes = 0)
                        else dose.copy(anchor = a.id, offsetMinutes = off, untilMinute = null, remindEnd = false, minuteOfDay = com.medipote.app.domain.Routines.minuteFor(routine, a, off))
                    },
                    onRoutineTime = { editingRoutine = it },
                    windowNote = com.medipote.app.domain.Precautions.windowNote(existing?.drugId ?: drug?.id),
                    onQuantity = { doses[index] = dose.copy(quantity = it) },
                    onRemove = if (doses.size > 1) ({ doses.removeAt(index) }) else null,
                    onDays = { doses[index] = dose.copy(days = it) },
                )
            }
            TextButton(onClick = {
                val last = doses.maxOfOrNull { it.minuteOfDay } ?: (7 * 60)
                doses.add(DoseTime(((last + 4 * 60).coerceAtMost(23 * 60)), doses.lastOrNull()?.quantity ?: 1.0))
            }) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("Ajouter une prise")
            }
            }
            }

            // Everything else is folded: most treatments only need the above.
            com.medipote.app.ui.components.MoreOptions(optionsSummary, initiallyOpen = hasOptions) {
                AnimatedVisibility(asNeeded) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionTitle("Limites")
                        SwitchRow("Nombre maximum de prises", hasMax, supporting = "Sur 24 heures glissantes") { hasMax = it }
                        AnimatedVisibility(hasMax) {
                            com.medipote.app.ui.components.NumberStepper("Maximum par 24 h", maxPerDay, { maxPerDay = it }, 1..12)
                        }
                        SwitchRow("Délai minimum entre deux prises", hasInterval) { hasInterval = it }
                        AnimatedVisibility(hasInterval) {
                            com.medipote.app.ui.components.NumberStepper("Au moins", minInterval, { minInterval = it }, 1..48, suffix = " h")
                        }
                        Text(
                            "Reprends les limites de ton ordonnance ou de la notice. L'appli te prévient si une prise les dépasse, sans jamais t'empêcher de la noter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AnimatedVisibility(!asNeeded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Dose steps: the quantity changes on given dates (e.g. tapering).
                SwitchRow(
                    "La dose change avec le temps",
                    useSteps,
                    supporting = "Paliers : par exemple 1 comprimé la 1re semaine, puis ½ la 2e…",
                ) {
                    useSteps = it
                    if (it && steps.isEmpty()) {
                        val q = doses.firstOrNull()?.quantity ?: 1.0
                        steps.add(com.medipote.app.data.DoseStep(startDate.plusDays(7), nextQuantity(q, false)))
                    }
                }
                AnimatedVisibility(useSteps) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Jusqu'au premier palier : la quantité indiquée pour chaque prise ci-dessus.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        steps.forEachIndexed { i, step ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        DateField("À partir du", step.from, { steps[i] = step.copy(from = it) }, Modifier.weight(1f), minDate = startDate.plusDays(1))
                                        IconButton(onClick = { steps.removeAt(i) }) { Icon(Icons.Rounded.Close, "Retirer ce palier") }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Par prise", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { steps[i] = step.copy(quantity = nextQuantity(step.quantity, false)) }, enabled = step.quantity > 0.25) {
                                            Icon(Icons.Rounded.Remove, "Moins")
                                        }
                                        Text(unit.format(step.quantity), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        IconButton(onClick = { steps[i] = step.copy(quantity = nextQuantity(step.quantity, true)) }) { Icon(Icons.Rounded.Add, "Plus") }
                                    }
                                }
                            }
                        }
                        TextButton(onClick = {
                            val last = steps.maxByOrNull { it.from }
                            steps.add(
                                com.medipote.app.data.DoseStep(
                                    (last?.from ?: startDate).plusDays(7),
                                    nextQuantity(last?.quantity ?: doses.firstOrNull()?.quantity ?: 1.0, false),
                                ),
                            )
                        }) {
                            Icon(Icons.Rounded.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Ajouter un palier")
                        }
                    }
                }

                SectionTitle("Jours de prise")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Tous les jours", "Certains jours", "Tous les X jours").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = rhythm == i,
                            onClick = {
                                rhythm = i
                                if (i == 1 && days.size == 7) days = setOf(1, 2, 3, 4, 5)
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, 3),
                            icon = {},
                        ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                AnimatedVisibility(rhythm == 2) {
                    Column {
                        com.medipote.app.ui.components.NumberStepper("Tous les", everyDays, { everyDays = it }, 2..60, suffix = " jours")
                        Text(
                            "À partir du début du traitement (${startDate.format(com.medipote.app.ui.components.dayMonth)}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AnimatedVisibility(rhythm == 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..7).forEach { d ->
                            FilterChip(
                                selected = d in days,
                                onClick = { days = if (d in days) days - d else days + d },
                                label = { Text(DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, Locale.FRANCE).trimEnd('.')) },
                            )
                        }
                    }
                }

                SectionTitle("Durée")
                DateField("Début du traitement", startDate, { startDate = it })
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Au long cours", "Jusqu'au…", "Pendant…").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = durationMode == i,
                            onClick = { durationMode = i },
                            shape = SegmentedButtonDefaults.itemShape(i, 3),
                            icon = {},
                        ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                AnimatedVisibility(durationMode == 1) {
                    DateField(
                        "Fin du traitement",
                        endDate,
                        { endDate = it },
                        minDate = startDate,
                        supporting = "Dernier jour de prise inclus",
                    )
                }
                AnimatedVisibility(durationMode == 2) {
                    Column {
                        com.medipote.app.ui.components.NumberStepper("Pendant", durationDays, { durationDays = it }, 1..365, suffix = " jours")
                        Text(
                            "Dernier jour : ${startDate.plusDays(durationDays - 1L).format(com.medipote.app.ui.components.dayMonthYear)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                }
                }

                SectionTitle("Stock")
                SwitchRow("Suivre mon stock", trackStock, supporting = "Le stock diminue à chaque prise et l'appli te prévient avant d'en manquer") { trackStock = it }
                AnimatedVisibility(trackStock) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = stockText,
                                onValueChange = { v -> stockText = v.filter { it.isDigit() || it == ',' || it == '.' }.take(6) },
                                label = { Text("Quantité restante") },
                                suffix = { Text(unit.plural) },
                                isError = stockText.isNotEmpty() && stockValue == null,
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = packText,
                                onValueChange = { v -> packText = v.filter { it.isDigit() }.take(4) },
                                label = { Text("Par boîte") },
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (asNeeded) {
                            com.medipote.app.ui.components.NumberStepper("Me prévenir sous", lowUnits, { lowUnits = it }, 1..50, display = { unit.format(it.toDouble()) })
                        } else {
                            com.medipote.app.ui.components.NumberStepper("Me prévenir à", lowDays, { lowDays = it }, 1..30, suffix = " j")
                        }
                    }
                }

                SectionTitle("Conseils")
                if (!asNeeded) SwitchRow("À prendre pendant le repas", withFood) { withFood = it }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (facultatif)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            }
            Disclaimer("Respecte toujours l'ordonnance de ton médecin. En cas de doute, demande conseil à ton pharmacien.")
        }
    }

    editingTime?.let { index ->
        TimePickerModal(
            minuteOfDay = doses.getOrNull(index)?.let { if (editingEnd) it.untilMinute?.rem(24 * 60) else it.minuteOfDay } ?: (8 * 60),
            onDismiss = { editingTime = null },
            onConfirm = { minute ->
                val dose = doses[index]
                doses[index] = if (editingEnd) {
                    // A window ends after it starts: an end before (or at) the start is the next day (23:00 → 02:00), never more than a day.
                    val raw = if (minute > dose.minuteOfDay) minute else minute + 24 * 60
                    dose.copy(untilMinute = raw.coerceAtLeast(dose.minuteOfDay + 15).coerceAtMost(dose.minuteOfDay + 24 * 60 - 1))
                } else {
                    // Moving the start carries the window along, keeping its length.
                    val length = dose.untilMinute?.let { it - dose.minuteOfDay }
                    val until = length?.takeIf { it > 0 }?.let { minute + it }
                    // Choosing a clock time makes the dose a fixed one again.
                    dose.copy(minuteOfDay = minute, untilMinute = until, remindEnd = dose.remindEnd && until != null, anchor = null, offsetMinutes = 0)
                }
                editingTime = null
            },
        )
    }
    editingRoutine?.let { anchor ->
        TimePickerModal(
            minuteOfDay = routine.minute(anchor),
            title = "Heure de ton ${anchor.label.lowercase()}",
            onDismiss = { editingRoutine = null },
        ) { minute -> onRoutine { it.with(anchor, minute) }; editingRoutine = null }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ce traitement ?") },
            text = { Text("Les prises passées restent dans tes statistiques.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun DrugInfoCard(drug: Drug, expanded: Boolean, onToggle: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(drug.drugClass.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(drug.dci, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(drug.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            TextButton(onClick = onToggle, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Icon(Icons.Outlined.Description, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (expanded) "Masquer la fiche" else "Voir la fiche")
            }
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f))
                    InfoLine("Indication", drug.indication)
                    InfoLine("Posologie habituelle (adulte)", drug.usualDosage)
                    InfoLine("Précautions", drug.warnings.joinToString("\n") { "• $it" })
                    InfoLine("Délivrance", if (drug.prescriptionOnly) "Sur ordonnance" else "Disponible sans ordonnance")
                    Text(
                        DrugGuide.DISCLAIMER,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, text: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun DoseRow(
    dose: DoseTime,
    unit: DoseUnit,
    onTime: () -> Unit,
    onQuantity: (Double) -> Unit,
    onRemove: (() -> Unit)?,
    onDays: (Set<Int>?) -> Unit = {},
    onEnd: () -> Unit = {},
    /** Turns the dose into a window ending at the first value (null: a fixed time) and says whether to remind before it closes. */
    onWindow: (Int?, Boolean) -> Unit = { _, _ -> },
    /** Shown under a window for a medication whose time matters. */
    windowNote: String? = null,
    routine: com.medipote.app.data.Routine = com.medipote.app.data.Routine(),
    /** Ties the dose to a moment of the day (breakfast, bedtime…) with a gap; null gives it a clock time again. */
    onAnchor: (Anchor?, Int) -> Unit = { _, _ -> },
    onRoutineTime: (Anchor) -> Unit = {},
) {
    var windowOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(dose.isWindow || dose.isAnchored) }
    var daysOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(dose.days != null) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
      Column {
        Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onTime) {
                Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(dose.timeLabel, style = MaterialTheme.typography.titleMedium)
            }
            if (dose.isWindow) {
                Text("→", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onEnd) { Text(dose.untilLabel, style = MaterialTheme.typography.titleMedium) }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { onQuantity(nextQuantity(dose.quantity, false)) }, enabled = dose.quantity > 0.25) {
                Icon(Icons.Rounded.Remove, "Moins")
            }
            Text(unit.format(dose.quantity), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            IconButton(onClick = { onQuantity(nextQuantity(dose.quantity, true)) }) { Icon(Icons.Rounded.Add, "Plus") }
            if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Retirer cette prise") }
        }
        // Fixed time or time window: "fixed" until asked, so the form stays light.
        TextButton(onClick = { windowOpen = !windowOpen }, modifier = Modifier.padding(start = 4.dp)) {
            Text(
                when {
                    dose.isWindow -> "🕐  Entre ${dose.timeLabel} et ${dose.untilLabelFull}"
                    dose.isAnchored -> "🍽️  ${dose.anchorText.replaceFirstChar { it.titlecase(Locale.FRANCE) }} (${dose.timeLabel})"
                    else -> "🕐  À heure fixe"
                },
            )
        }
        if (windowOpen) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !dose.isWindow && !dose.isAnchored, onClick = { onWindow(null, false) }, label = { Text("À heure fixe") })
                    FilterChip(
                        selected = dose.isWindow,
                        onClick = { if (!dose.isWindow) onWindow(dose.minuteOfDay + 120, true) },
                        label = { Text("Dans une plage") },
                    )
                    FilterChip(
                        selected = dose.isAnchored,
                        onClick = { if (!dose.isAnchored) onAnchor(Anchor.BREAKFAST, -30) },
                        label = { Text("Selon mes repas") },
                    )
                }
                Anchor.of(dose.anchor)?.let { current ->
                    Text("Se cale sur :", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Anchor.entries.forEach { a ->
                            FilterChip(selected = a == current, onClick = { onAnchor(a, if (dose.offsetMinutes in a.offsets) dose.offsetMinutes else 0) }, label = { Text(a.label) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        current.offsets.forEach { off ->
                            FilterChip(
                                selected = off == dose.offsetMinutes,
                                onClick = { onAnchor(current, off) },
                                label = { Text(if (off == 0) (if (current == Anchor.WAKE) "Au réveil" else "Au moment") else current.text(off).substringBefore(" le ")) },
                            )
                        }
                    }
                    Text(
                        "Ton ${current.label.lowercase()} est à ${"%02d:%02d".format(routine.minute(current) / 60, routine.minute(current) % 60)} : la prise suivra si tu le changes.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { onRoutineTime(current) }) { Text("Changer l'heure du ${current.label.lowercase()}") }
                }
                if (dose.isWindow) {
                    Text(
                        "Tu peux la prendre n'importe quand entre ${dose.timeLabel} et ${dose.untilLabelFull} : c'est « à l'heure » sur toute la plage." +
                            if (dose.endsNextDay) " La prise reste celle du jour où elle commence, même si tu la prends après minuit." else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    windowNote?.let { Text("⚠️  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    SwitchRow("Me rappeler avant la fin", dose.remindEnd, supporting = "Un seul rappel, 30 minutes avant, si tu n'as pas encore pris.") { onWindow(dose.untilMinute, it) }
                }
            }
        }
        // The days of this dose time: "every day" until asked, so the form stays light.
        TextButton(onClick = { daysOpen = !daysOpen }, modifier = Modifier.padding(start = 4.dp)) {
            Text("📅  " + (dose.daysText.ifEmpty { "Tous les jours" }).replaceFirstChar { it.titlecase(Locale.FRANCE) })
        }
        if (daysOpen) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tous les jours" to null, "En semaine" to setOf(1, 2, 3, 4, 5), "Week-end" to setOf(6, 7)).forEach { (label, set) ->
                        FilterChip(selected = (dose.days ?: Treatment.ALL_DAYS) == (set ?: Treatment.ALL_DAYS), onClick = { onDays(set) }, label = { Text(label) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val current = dose.days ?: Treatment.ALL_DAYS
                    (1..7).forEach { d ->
                        FilterChip(
                            selected = d in current,
                            onClick = {
                                // At least one day stays; all seven means "every day".
                                val next = if (d in current) current - d else current + d
                                if (next.isNotEmpty()) onDays(if (next.size == 7) null else next)
                            },
                            label = { Text(DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, Locale.FRANCE).trimEnd('.')) },
                        )
                    }
                }
            }
        }
      }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, modifier: Modifier = Modifier, supporting: String? = null, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            // One line per setting: a long explanation sits behind an (i); a short one, or a warning, stays visible.
            supporting?.takeIf { !com.medipote.app.ui.components.isLongHint(it) }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        supporting?.takeIf { com.medipote.app.ui.components.isLongHint(it) }?.let { com.medipote.app.ui.components.InfoButton(label, it) }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StrengthField(value: String, options: List<String>, onChange: (String) -> Unit, modifier: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && options.isNotEmpty(), onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text("Dosage") },
            singleLine = true,
            trailingIcon = { if (options.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded && options.isNotEmpty(), onDismissRequest = { expanded = false }) {
            options.forEach {
                DropdownMenuItem(text = { Text(it) }, onClick = { onChange(it); expanded = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitField(value: DoseUnit, onChange: (DoseUnit) -> Unit, modifier: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = value.singular.replaceFirstChar { it.uppercase() },
            onValueChange = {},
            readOnly = true,
            label = { Text("Forme") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DoseUnit.entries.forEach {
                DropdownMenuItem(text = { Text(it.singular.replaceFirstChar { c -> c.uppercase() }) }, onClick = { onChange(it); expanded = false })
            }
        }
    }
}
