package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.MdphEvent
import com.medipote.app.data.MdphFile
import com.medipote.app.data.MdphPro
import com.medipote.app.data.MdphStage
import com.medipote.app.data.MdphTask
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** One thing the person may ask the MDPH for. */
data class MdphRequest(val id: String, val label: String, val about: String)

/** A kind of professional who can help with the file, and why. */
data class MdphRole(val id: String, val label: String, val emoji: String, val why: String)

/** A suggested task: [only] limits it to those who ask for one of these things. */
private data class TaskDef(val key: String, val category: String, val text: String, val only: Set<String>? = null)

/**
 * « Mon dossier MDPH »: the steps of a disability file (preparing it, sending it, following it), the papers, the professionals to see, the dates to keep, with
 * a list of suggested tasks the person adapts. General guidance only: the rules and the delays differ by département and change, the MDPH decides, and its own
 * site and its staff prevail. Nothing is sent anywhere.
 */
object Mdph {
    val REQUESTS: List<MdphRequest> = listOf(
        MdphRequest("rqth", "RQTH", "Reconnaissance de la qualité de travailleur handicapé : pour le travail (aménagements, aides à l'emploi)."),
        MdphRequest("aah", "AAH", "Allocation aux adultes handicapés : une aide financière."),
        MdphRequest("cmi", "Carte mobilité inclusion", "Carte d'invalidité, de priorité ou de stationnement."),
        MdphRequest("pch", "PCH", "Prestation de compensation du handicap : des aides pour la vie de tous les jours (aide humaine, matériel, aménagements)."),
        MdphRequest("orientation", "Orientation et accompagnement professionnels", "Un accompagnement vers ou dans l'emploi, ou une formation."),
        MdphRequest("other", "Autre demande", "Autre chose que ta MDPH propose."),
    )

    val ROLES: List<MdphRole> = listOf(
        MdphRole("gp", "Médecin traitant", "🩺", "Remplit en général le certificat médical et connaît ton histoire."),
        MdphRole("specialist", "Médecin spécialiste", "👩‍⚕️", "Rhumatologue, neurologue… : un avis et des comptes rendus sur ta pathologie."),
        MdphRole("pain", "Médecin ou centre de la douleur", "🩹", "Évalue la douleur chronique et ce qu'elle change."),
        MdphRole("physio", "Kinésithérapeute", "💪", "Un bilan de tes capacités et de ce qui est limité."),
        MdphRole("ot", "Ergothérapeute", "🛠️", "Évalue ce qui est difficile au quotidien et les aménagements utiles."),
        MdphRole("psy", "Psychologue ou psychiatre", "💛", "Si la douleur ou la maladie pèse sur le moral : un bilan et un soutien."),
        MdphRole("social", "Assistant·e social·e", "🤝", "Aide à remplir le dossier et à connaître tes droits, sans frais."),
        MdphRole("occupational", "Médecin du travail", "🏢", "Aménagements du poste, RQTH, reprise du travail."),
        MdphRole("employment", "Conseiller emploi (Cap emploi, France Travail)", "🧭", "Accompagnement vers ou dans l'emploi."),
        MdphRole("mdph", "Accueil de la MDPH", "📞", "Pour les questions sur ton dossier et sur les pièces demandées."),
        MdphRole("assoc", "Association", "🫂", "Des associations de personnes concernées aident à comprendre les démarches."),
    )

    val CATEGORIES: List<Pair<String, String>> = listOf(
        "prepare" to "📝  Je prépare", "documents" to "📎  Les papiers", "send" to "📮  J'envoie", "follow" to "🔎  Je suis le dossier",
    )

    private val DEFAULTS: List<TaskDef> = listOf(
        TaskDef("form_get", "prepare", "Récupérer le formulaire de demande (site de ma MDPH ou service-public.fr)"),
        TaskDef("life_project", "prepare", "Écrire mon projet de vie : ce qui est difficile au quotidien, ce dont j'ai besoin, ce que je souhaite"),
        TaskDef("form_fill", "prepare", "Remplir le formulaire de demande"),
        TaskDef("social_help", "prepare", "Demander de l'aide à un·e assistant·e social·e pour remplir le dossier"),
        TaskDef("work_doctor", "prepare", "En parler au médecin du travail (aménagements possibles)", setOf("rqth", "orientation")),
        TaskDef("needs_review", "prepare", "Faire le point de mes besoins au quotidien avec un·e ergothérapeute ou un·e assistant·e social·e", setOf("pch")),
        TaskDef("cert_book", "documents", "Prendre rendez-vous avec mon médecin pour le certificat médical"),
        TaskDef("cert_done", "documents", "Faire remplir le certificat médical (il doit être récent : vérifier la durée auprès de ma MDPH)"),
        TaskDef("reports", "documents", "Rassembler les comptes rendus, examens, imageries et ordonnances"),
        TaskDef("pain_journal", "documents", "Imprimer mon journal de douleur et le montrer à mon médecin"),
        TaskDef("identity", "documents", "Copie de ma pièce d'identité"),
        TaskDef("address", "documents", "Copie d'un justificatif de domicile"),
        TaskDef("photo", "documents", "Photo d'identité", setOf("cmi")),
        TaskDef("list_check", "documents", "Vérifier auprès de ma MDPH la liste des pièces demandées pour mes demandes"),
        TaskDef("copies", "documents", "Faire une copie complète de tout ce que j'envoie"),
        TaskDef("send", "send", "Envoyer ou déposer le dossier à la MDPH (en ligne, ou par courrier avec accusé de réception)"),
        TaskDef("note_sent", "send", "Noter la date d'envoi (le bouton « J'ai envoyé mon dossier »)"),
        TaskDef("ack", "follow", "Vérifier que la MDPH a bien reçu le dossier et qu'il est complet"),
        TaskDef("reply", "follow", "Répondre vite si la MDPH demande une pièce en plus"),
        TaskDef("eval", "follow", "Me préparer à un éventuel rendez-vous ou échange d'évaluation"),
        TaskDef("decision", "follow", "Lire la notification de décision (le courrier de la MDPH)"),
        TaskDef("after", "follow", "Faire les démarches liées à la décision (CAF, employeur, carte…)"),
        TaskDef("appeal", "follow", "Si je ne suis pas d'accord : faire un recours dans le délai indiqué sur la notification"),
    )

    fun roleOf(id: String): MdphRole? = ROLES.firstOrNull { it.id == id }
    fun requestLabel(id: String) = REQUESTS.firstOrNull { it.id == id }?.label ?: id

    private fun newId() = UUID.randomUUID().toString().take(8)

    /** The suggested tasks for what is asked for, in the order of the file. */
    fun defaultTasks(requests: List<String>): List<MdphTask> =
        DEFAULTS.filter { it.only == null || requests.any { r -> r in it.only } }.map { MdphTask("t_${it.key}", it.text, it.category, key = it.key) }

    fun start(state: AppState, today: LocalDate, requests: List<String>): AppState {
        if (state.mdph != null) return state
        return state.copy(mdph = MdphFile(started = today, requests = requests.distinct(), tasks = defaultTasks(requests)))
    }

    /** Turns something asked for on or off: the tasks that only fit it come or go (ticked ones and the person's own stay). */
    fun toggleRequest(file: MdphFile, id: String): MdphFile {
        val requests = if (id in file.requests) file.requests - id else file.requests + id
        val wanted = defaultTasks(requests).map { it.id }.toSet()
        val have = file.tasks.map { it.id }.toSet()
        val added = defaultTasks(requests).filter { it.id !in have }
        val kept = file.tasks.filter { t -> t.key == null || t.id in wanted || t.done }
        return file.copy(requests = requests, tasks = orderTasks(kept + added))
    }

    private fun orderTasks(tasks: List<MdphTask>): List<MdphTask> {
        val order = DEFAULTS.mapIndexed { i, d -> "t_${d.key}" to i }.toMap()
        return tasks.sortedBy { it.key?.let { _ -> order["t_${it.key}"] } ?: (DEFAULTS.size + 1) }
    }

    fun setTask(file: MdphFile, id: String, done: Boolean, today: LocalDate): MdphFile =
        file.copy(tasks = file.tasks.map { if (it.id == id) it.copy(done = done, doneOn = if (done) today else null) else it })

    fun addTask(file: MdphFile, text: String, category: String, due: LocalDate?): MdphFile {
        val t = text.trim().take(160)
        if (t.isEmpty()) return file
        return file.copy(tasks = file.tasks + MdphTask("c_${newId()}", t, category, due = due))
    }

    fun removeTask(file: MdphFile, id: String): MdphFile = file.copy(tasks = file.tasks.filter { it.id != id })

    fun setDue(file: MdphFile, id: String, due: LocalDate?): MdphFile = file.copy(tasks = file.tasks.map { if (it.id == id) it.copy(due = due) else it })

    /** Done out of all: the tasks of the file. */
    fun progress(file: MdphFile): Pair<Int, Int> = file.tasks.count { it.done } to file.tasks.size

    /** The next things to do: those with a date first (soonest first), then the others in the order of the file. */
    fun next(file: MdphFile, n: Int = 3): List<MdphTask> {
        val open = file.tasks.filter { !it.done }
        return (open.filter { it.due != null }.sortedBy { it.due } + open.filter { it.due == null }).take(n)
    }

    private fun tick(file: MdphFile, keys: Set<String>, today: LocalDate) =
        file.copy(tasks = file.tasks.map { if (it.key in keys && !it.done) it.copy(done = true, doneOn = today) else it })

    /** The file moves to a stage, with the date it happened; the tasks that say the same thing are ticked. */
    fun setStage(file: MdphFile, stage: MdphStage, on: LocalDate, today: LocalDate): MdphFile {
        var f = file.copy(stage = stage)
        when (stage) {
            MdphStage.SENT -> f = tick(f.copy(sentOn = on), setOf("send", "note_sent", "form_get", "form_fill", "cert_done"), today)
            MdphStage.REVIEW -> f = tick(f.copy(sentOn = f.sentOn ?: on, acknowledgedOn = f.acknowledgedOn ?: on), setOf("send", "note_sent", "ack"), today)
            MdphStage.DECIDED -> f = tick(f.copy(decidedOn = on, sentOn = f.sentOn ?: on), setOf("send", "note_sent", "decision"), today)
            MdphStage.APPEAL -> Unit
            MdphStage.PREPARING -> Unit
        }
        return f
    }

    fun setAcknowledged(file: MdphFile, on: LocalDate?): MdphFile = file.copy(acknowledgedOn = on)

    fun addEvent(file: MdphFile, date: LocalDate, text: String): MdphFile {
        val t = text.trim().take(300)
        if (t.isEmpty()) return file
        return file.copy(events = (file.events + MdphEvent("e_${newId()}", date, t)).sortedByDescending { it.date })
    }

    fun removeEvent(file: MdphFile, id: String): MdphFile = file.copy(events = file.events.filter { it.id != id })

    fun savePro(file: MdphFile, pro: MdphPro): MdphFile =
        file.copy(pros = (file.pros.filter { it.id != pro.id } + pro.copy(name = pro.name.trim().take(60), phone = pro.phone.trim().take(30), note = pro.note.trim().take(200))))

    fun removePro(file: MdphFile, id: String): MdphFile = file.copy(pros = file.pros.filter { it.id != id })

    fun newProId() = "p_${newId()}"

    /** The roles not yet in the file: the suggestions of « qui voir ? », the useful ones first. */
    fun suggestedRoles(file: MdphFile): List<MdphRole> = ROLES.filter { r -> file.pros.none { it.role == r.id } }

    /** The appointment of the agenda for a professional with a date: it rings like the others (the day before and an hour before). Null without a date. */
    fun appointmentFor(pro: MdphPro): com.medipote.app.data.Appointment? {
        val at = pro.appointment ?: return null
        val role = roleOf(pro.role)?.label ?: "Rendez-vous"
        return com.medipote.app.data.Appointment(
            id = pro.appointmentId ?: "mdph_${pro.id}", title = "Dossier MDPH : $role", doctor = pro.name, dateTime = at,
            notes = pro.note, questions = emptyList(),
        )
    }

    // ── The dates, in plain words ──

    private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRANCE)
    fun day(d: LocalDate): String = d.format(DAY)

    /** In principle the MDPH answers within four months; it depends on the département, and often takes longer. */
    fun expectedAnswer(file: MdphFile): LocalDate? = file.sentOn?.plusMonths(4)

    /** In principle two months from the notification to contest it. */
    fun appealUntil(file: MdphFile): LocalDate? = file.decidedOn?.plusMonths(2)

    /** What to say about the wait or the deadline, if there is something to say today. */
    fun dateNotes(file: MdphFile, today: LocalDate): List<String> = buildList {
        val answer = expectedAnswer(file)
        if (file.stage in setOf(MdphStage.SENT, MdphStage.REVIEW) && answer != null) {
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, answer)
            add(
                if (days >= 0) "Réponse attendue en principe d'ici le ${day(answer)} (dans $days jour${if (days > 1) "s" else ""}). Les délais changent selon les départements."
                else "Les 4 mois habituels sont passés (depuis le ${day(answer)}). Tu peux appeler ou écrire à ta MDPH pour savoir où en est ton dossier.",
            )
        }
        val appeal = appealUntil(file)
        if (file.stage == MdphStage.DECIDED && appeal != null) {
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, appeal)
            add(
                if (days >= 0) "Pour contester, tu as en principe jusqu'au ${day(appeal)} (2 mois après la notification), soit $days jour${if (days > 1) "s" else ""}. Vérifie la date sur ton courrier."
                else "Les 2 mois habituels pour contester sont passés (depuis le ${day(appeal)}). Vérifie sur ton courrier ce qui reste possible.",
            )
        }
    }

    /** A line for the card: where it is. */
    fun preview(state: AppState): String {
        val f = state.mdph ?: return "Suivre mon dossier : étapes, tâches, professionnels"
        val (done, total) = progress(f)
        return "${f.stage.label} · $done/$total tâches"
    }

    const val DISCLAIMER = "L'appli t'aide à t'organiser : elle ne décide de rien, ne donne pas de taux d'incapacité et ne garantit aucune décision. " +
        "C'est la MDPH qui décide. Les règles et les délais changent selon les départements : fie-toi au site de ta MDPH et à ses équipes."
}
