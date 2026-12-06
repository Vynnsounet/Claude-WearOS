package com.medipote.app.ui.mdph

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.medipote.app.data.Appointment
import com.medipote.app.data.AppState
import com.medipote.app.data.MdphFile
import com.medipote.app.data.MdphPro
import com.medipote.app.data.MdphStage
import com.medipote.app.domain.Mdph
import com.medipote.app.ui.components.DateField
import com.medipote.app.ui.components.Disclaimer
import com.medipote.app.ui.components.Fold
import com.medipote.app.ui.components.InfoButton
import com.medipote.app.ui.components.TimePickerModal
import com.medipote.app.ui.components.dayMonth
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What the file's pages can do: change the file, make or remove the appointment of a professional, and open the pages it points to. */
data class MdphActions(
    val onStart: (List<String>) -> Unit = {},
    val onChange: ((MdphFile) -> MdphFile) -> Unit = {},
    val onSaveAppointment: (Appointment) -> Unit = {},
    val onDeleteAppointment: (String) -> Unit = {},
    val onOpenPainReport: () -> Unit = {},
    val onOpenDocuments: () -> Unit = {},
    val onOpenPainDiary: () -> Unit = {},
    val onCall: (String) -> Unit = {},
)

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
private fun CardBox(content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** Before the file exists: what it is for, and what to ask for. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartCard(a: MdphActions) {
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Suivre mon dossier MDPH", style = MaterialTheme.typography.titleMedium)
            Text(
                "Les étapes, les tâches à faire, les papiers, les professionnels à voir, les dates à ne pas oublier : tout au même endroit, à ton rythme. " +
                    "Que veux-tu demander ? (tu pourras changer plus tard)",
                style = MaterialTheme.typography.bodyMedium,
            )
            Mdph.REQUESTS.forEach { r ->
                Column {
                    FilterChip(selected = r.id in picked, onClick = { picked = if (r.id in picked) picked - r.id else picked + r.id }, label = { Text(r.label) })
                    Text(r.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(start = 8.dp, top = 2.dp))
                }
            }
            Button(onClick = { a.onStart(picked) }, modifier = Modifier.fillMaxWidth()) { Text("Commencer mon suivi") }
        }
    }
}

/** Where the file is: the steps, what to do next, the dates and the delays. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MdphProgress(state: AppState, today: LocalDate, a: MdphActions) {
    val f = state.mdph
    Page {
        if (f == null) { StartCard(a); Disclaimer(Mdph.DISCLAIMER, important = true); return@Page }
        val (done, total) = Mdph.progress(f)
        CardBox {
            Text("Où j'en suis", style = MaterialTheme.typography.titleMedium)
            MdphStage.entries.filter { it != MdphStage.APPEAL || f.stage == MdphStage.APPEAL }.forEach { st ->
                val passed = st.ordinal < f.stage.ordinal
                val current = st == f.stage
                Text(
                    "${if (passed) "✅" else if (current) "▶️" else "⚪"}  ${st.emoji} ${st.label}",
                    style = if (current) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                    color = if (passed || current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Les tâches : $done sur $total faites", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
            f.sentOn?.let { Text("Envoyé le ${Mdph.day(it)}", style = MaterialTheme.typography.bodyMedium) }
            f.acknowledgedOn?.let { Text("Réception confirmée le ${Mdph.day(it)}", style = MaterialTheme.typography.bodyMedium) }
            f.decidedOn?.let { Text("Décision reçue le ${Mdph.day(it)}", style = MaterialTheme.typography.bodyMedium) }
            Mdph.dateNotes(f, today).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        }

        // The next step, with its date.
        var on by rememberSaveable { mutableStateOf(today) }
        val next: Pair<String, MdphStage>? = when (f.stage) {
            MdphStage.PREPARING -> "📮  J'ai envoyé mon dossier" to MdphStage.SENT
            MdphStage.SENT -> "🔎  La MDPH a bien reçu mon dossier" to MdphStage.REVIEW
            MdphStage.REVIEW -> "📬  J'ai reçu la décision" to MdphStage.DECIDED
            MdphStage.DECIDED -> "⚖️  Je fais un recours" to MdphStage.APPEAL
            MdphStage.APPEAL -> null
        }
        if (next != null) {
            CardBox {
                Text("Prochaine étape", style = MaterialTheme.typography.titleMedium)
                DateField("À la date du", on, { on = it }, maxDate = today)
                Button(onClick = { a.onChange { Mdph.setStage(it, next.second, on, today) } }, modifier = Modifier.fillMaxWidth()) { Text(next.first) }
            }
        }
        if (f.stage != MdphStage.PREPARING) {
            TextButton(onClick = { a.onChange { it.copy(stage = MdphStage.entries[(it.stage.ordinal - 1).coerceAtLeast(0)]) } }) { Text("↩︎  Revenir à l'étape d'avant") }
        }

        val upcoming = Mdph.next(f)
        if (upcoming.isNotEmpty()) {
            CardBox {
                Text("À faire en premier", style = MaterialTheme.typography.titleMedium)
                upcoming.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = t.done, onCheckedChange = { a.onChange { file -> Mdph.setTask(file, t.id, it, today) } })
                        Column(Modifier.weight(1f)) {
                            Text(t.text, style = MaterialTheme.typography.bodyMedium)
                            t.due?.let { Text("Pour le ${it.format(dayMonth)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }

        Text("Ce que je demande", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Mdph.REQUESTS.forEach { r -> FilterChip(selected = r.id in f.requests, onClick = { a.onChange { file -> Mdph.toggleRequest(file, r.id) } }, label = { Text(r.label) }) }
        }
        Disclaimer(Mdph.DISCLAIMER, important = true)
    }
}

/** The tasks, by moment: tick them, give them a date, add one's own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MdphTasks(state: AppState, today: LocalDate, a: MdphActions) {
    val f = state.mdph
    Page {
        if (f == null) { StartCard(a); return@Page }
        Mdph.CATEGORIES.forEach { (cat, title) ->
            val tasks = f.tasks.filter { it.category == cat }
            if (tasks.isEmpty()) return@forEach
            Text(title, style = MaterialTheme.typography.titleMedium)
            tasks.forEach { t ->
                var dueOpen by remember { mutableStateOf(false) }
                CardBox {
                    Row(verticalAlignment = Alignment.Top) {
                        Checkbox(checked = t.done, onCheckedChange = { a.onChange { file -> Mdph.setTask(file, t.id, it, today) } })
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(t.text, style = MaterialTheme.typography.bodyMedium)
                            if (t.done) t.doneOn?.let { Text("Fait le ${it.format(dayMonth)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            else t.due?.let { Text("À faire pour le ${it.format(dayMonth)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!t.done) TextButton(onClick = { dueOpen = !dueOpen }) { Text(if (t.due == null) "📅  Une date limite" else "📅  Changer la date") }
                        when (t.key) {
                            "pain_journal" -> TextButton(onClick = a.onOpenPainReport) { Text("📄  Mon journal (PDF)") }
                            "reports" -> TextButton(onClick = a.onOpenDocuments) { Text("📂  Mon carnet de santé") }
                        }
                        if (t.key == null) TextButton(onClick = { a.onChange { file -> Mdph.removeTask(file, t.id) } }) { Text("Supprimer") }
                    }
                    if (dueOpen) {
                        DateField("Date limite", t.due, { d -> a.onChange { file -> Mdph.setDue(file, t.id, d) }; dueOpen = false }, minDate = today)
                        if (t.due != null) TextButton(onClick = { a.onChange { file -> Mdph.setDue(file, t.id, null) }; dueOpen = false }) { Text("Enlever la date") }
                    }
                }
            }
        }
        // A task of one's own.
        var text by rememberSaveable { mutableStateOf("") }
        var cat by rememberSaveable { mutableStateOf("prepare") }
        var due by rememberSaveable { mutableStateOf<LocalDate?>(null) }
        CardBox {
            Text("Ajouter ma propre tâche", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(value = text, onValueChange = { text = it.take(160) }, label = { Text("Ce que j'ai à faire") }, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mdph.CATEGORIES.forEach { (id, label) -> FilterChip(selected = cat == id, onClick = { cat = id }, label = { Text(label) }) }
            }
            DateField("Date limite (facultatif)", due, { due = it }, minDate = today)
            FilledTonalButton(onClick = { a.onChange { file -> Mdph.addTask(file, text, cat, due) }; text = ""; due = null }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Ajouter") }
        }
        Text(
            "Une tâche avec une date limite te fait un petit rappel le matin même.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The professionals to see: who, how to reach them, when, and whether it was done. A date makes an appointment of the agenda, which rings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MdphPros(state: AppState, a: MdphActions) {
    val f = state.mdph
    Page {
        if (f == null) { StartCard(a); return@Page }
        var editing by rememberSaveable { mutableStateOf<String?>(null) }
        Text("Les professionnels à voir", style = MaterialTheme.typography.titleMedium)
        if (f.pros.isEmpty()) Text("Personne pour l'instant : choisis plus bas qui peut t'aider.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        f.pros.forEach { pro ->
            val role = Mdph.roleOf(pro.role)
            if (editing == pro.id) {
                ProForm(pro, onSave = { saved ->
                    a.onChange { file -> Mdph.savePro(file, saved) }
                    Mdph.appointmentFor(saved)?.let { ap -> a.onSaveAppointment(ap) } ?: saved.appointmentId?.let { id -> a.onDeleteAppointment(id) }
                    editing = null
                }, onDelete = {
                    a.onChange { file -> Mdph.removePro(file, pro.id) }
                    pro.appointmentId?.let { id -> a.onDeleteAppointment(id) }
                    editing = null
                }, onCancel = { editing = null })
            } else {
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = pro.seen, onCheckedChange = { seen -> a.onChange { file -> Mdph.savePro(file, pro.copy(seen = seen)) } })
                        Column(Modifier.weight(1f)) {
                            Text("${role?.emoji ?: "•"}  ${role?.label ?: pro.role}", style = MaterialTheme.typography.titleSmall)
                            Text(pro.name.ifBlank { "À trouver" }, style = MaterialTheme.typography.bodyMedium)
                            pro.appointment?.let { at ->
                                Text("📅 ${at.format(dayMonth)} à ${"%02d:%02d".format(at.hour, at.minute)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (pro.note.isNotBlank()) Text(pro.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (pro.phone.isNotBlank()) TextButton(onClick = { a.onCall(pro.phone.filter { it.isDigit() || it == '+' }) }) { Text("📞  ${pro.phone}") }
                        TextButton(onClick = { editing = pro.id }) { Text("Modifier") }
                    }
                }
            }
        }
        val suggestions = Mdph.suggestedRoles(f)
        if (suggestions.isNotEmpty()) {
            Fold("mdph:who", "Qui peut m'aider ?", info = "Tu n'as pas besoin de voir tout le monde : le médecin qui remplit le certificat médical est le plus important. Les autres professionnels aident à décrire ta situation.") {
                suggestions.forEach { r ->
                    CardBox {
                        Text("${r.emoji}  ${r.label}", style = MaterialTheme.typography.titleSmall)
                        Text(r.why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = {
                            val pro = MdphPro(Mdph.newProId(), r.id)
                            a.onChange { file -> Mdph.savePro(file, pro) }
                            editing = pro.id
                        }) { Text("Ajouter") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProForm(pro: MdphPro, onSave: (MdphPro) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable(pro.id) { mutableStateOf(pro.name) }
    var phone by rememberSaveable(pro.id) { mutableStateOf(pro.phone) }
    var note by rememberSaveable(pro.id) { mutableStateOf(pro.note) }
    var date by rememberSaveable(pro.id) { mutableStateOf(pro.appointment?.toLocalDate()) }
    var minute by rememberSaveable(pro.id) { mutableIntStateOf(pro.appointment?.let { it.hour * 60 + it.minute } ?: (9 * 60)) }
    var seen by rememberSaveable(pro.id) { mutableStateOf(pro.seen) }
    var pickTime by remember { mutableStateOf(false) }
    val role = Mdph.roleOf(pro.role)
    CardBox {
        Text("${role?.emoji ?: "•"}  ${role?.label ?: pro.role}", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Nom (facultatif)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = phone, onValueChange = { phone = it.take(30) }, label = { Text("Téléphone (facultatif)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            DateField("Rendez-vous le", date, { date = it }, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { pickTime = true }, enabled = date != null) { Text("%02d:%02d".format(minute / 60, minute % 60)) }
        }
        if (date != null) {
            Text("Il apparaît dans ton agenda, avec ses rappels.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { date = null }) { Text("Enlever le rendez-vous") }
        }
        OutlinedTextField(value = note, onValueChange = { note = it.take(200) }, label = { Text("Une note (ce que je veux demander…)") }, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Déjà vu·e", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = seen, onCheckedChange = { seen = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val at = date?.let { LocalDateTime.of(it, LocalTime.of(minute / 60, minute % 60)) }
                onSave(pro.copy(name = name, phone = phone, note = note, appointment = at, appointmentId = if (at != null) (pro.appointmentId ?: "mdph_${pro.id}") else pro.appointmentId, seen = seen))
            }) { Text("Enregistrer") }
            TextButton(onClick = onCancel) { Text("Annuler") }
            TextButton(onClick = onDelete) { Text("Retirer") }
        }
    }
    if (pickTime) TimePickerModal(minute, onDismiss = { pickTime = false }) { minute = it; pickTime = false }
}

/** The file's own diary, and how to reach the MDPH. */
@Composable
fun MdphLog(state: AppState, today: LocalDate, a: MdphActions) {
    val f = state.mdph
    Page {
        if (f == null) { StartCard(a); return@Page }
        var reference by rememberSaveable { mutableStateOf(f.reference) }
        var name by rememberSaveable { mutableStateOf(f.mdphName) }
        var phone by rememberSaveable { mutableStateOf(f.mdphPhone) }
        CardBox {
            Text("Ma MDPH", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Laquelle ? (département)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = phone, onValueChange = { phone = it.take(30) }, label = { Text("Téléphone") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = reference, onValueChange = { reference = it.take(40) }, label = { Text("Numéro de dossier (quand je l'ai)") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { a.onChange { it.copy(reference = reference.trim(), mdphName = name.trim(), mdphPhone = phone.trim()) } }) { Text("Enregistrer") }
                if (f.mdphPhone.isNotBlank()) TextButton(onClick = { a.onCall(f.mdphPhone.filter { it.isDigit() || it == '+' }) }) { Text("📞  Appeler") }
            }
        }
        var text by rememberSaveable { mutableStateOf("") }
        var on by rememberSaveable { mutableStateOf(today) }
        CardBox {
            Text("Mon suivi", style = MaterialTheme.typography.titleMedium)
            Text("Un appel, un courrier reçu, une pièce envoyée : note-le avec la date, tu le retrouveras.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DateField("Le", on, { on = it }, maxDate = today)
            OutlinedTextField(value = text, onValueChange = { text = it.take(300) }, label = { Text("Ce qui s'est passé") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            FilledTonalButton(onClick = { a.onChange { file -> Mdph.addEvent(file, on, text) }; text = "" }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Ajouter à mon suivi") }
        }
        f.events.forEach { e ->
            CardBox {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(Mdph.day(e.date), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(e.text, style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(onClick = { a.onChange { file -> Mdph.removeEvent(file, e.id) } }) { Text("Supprimer") }
                }
            }
        }
        var notes by rememberSaveable { mutableStateOf(f.notes) }
        OutlinedTextField(value = notes, onValueChange = { notes = it.take(2000) }, label = { Text("Mes notes sur le dossier") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        FilledTonalButton(onClick = { a.onChange { it.copy(notes = notes) } }, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer mes notes") }
    }
}

/** How it goes, in short, and what can be asked for. General words: the MDPH's own site and staff prevail. */
@Composable
fun MdphInfo(state: AppState, a: MdphActions) {
    Page {
        CardBox {
            Text("Comment ça se passe", style = MaterialTheme.typography.titleMedium)
            listOf(
                "1.  Tu remplis le formulaire de demande et tu écris ton projet de vie : ce qui est difficile au quotidien, ce dont tu as besoin.",
                "2.  Ton médecin remplit le certificat médical. C'est la pièce la plus importante.",
                "3.  Tu joins les comptes rendus, examens et justificatifs, et tu gardes une copie de tout.",
                "4.  Tu envoies le dossier à la MDPH de ton département (en ligne ou par courrier avec accusé de réception).",
                "5.  La MDPH évalue ta situation, puis décide. Tu reçois un courrier de notification.",
                "6.  Si tu n'es pas d'accord, tu peux contester dans un délai court (en principe 2 mois) : le courrier t'explique comment.",
            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        Fold("mdph:tips", "Pour un dossier qui parle de toi") {
            listOf(
                "Décris ta vie de tous les jours, surtout tes pires jours : ce que tu ne peux plus faire, ce qui est long ou douloureux, ce qui demande de l'aide.",
                "Dis tout ce qui compte, même si ça te semble gênant ou répétitif. Un détail peut changer l'évaluation.",
                "Appuie-toi sur des preuves : comptes rendus, examens, ordonnances, et ton journal de douleur.",
                "Demande à ton médecin de décrire les limites concrètes, pas seulement le diagnostic.",
                "Garde les dates : envoi, accusé de réception, appels, courriers.",
            ).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
        }
        Fold("mdph:asks", "Ce que je peux demander", defaultOpen = false) {
            Mdph.REQUESTS.forEach { r ->
                Text(r.label, style = MaterialTheme.typography.titleSmall)
                Text(r.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Fold("mdph:pain", "Mon journal de douleur", defaultOpen = false) {
            Text("Il montre à quelle fréquence, à quel point et comment la douleur gêne ta vie. Tu peux le joindre au dossier ou le montrer à ton médecin.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = a.onOpenPainDiary) { Text("🩹  Ouvrir") }
                OutlinedButton(onClick = a.onOpenPainReport) { Text("📄  PDF") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sources officielles", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            InfoButton("Sources officielles", "Le site de ta MDPH (celle de ton département) et service-public.fr donnent les formulaires à jour, la liste des pièces et les délais. L'appli ne les remplace pas.")
        }
        Disclaimer(Mdph.DISCLAIMER, important = true)
    }
}
