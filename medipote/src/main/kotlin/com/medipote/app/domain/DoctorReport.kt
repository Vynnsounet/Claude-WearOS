package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.MeasureType
import com.medipote.app.data.Treatment
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** Parts of the report the user can include or leave out. */
enum class ReportPart(val label: String) {
    PROFILE("Profil et antécédents"),
    TREATMENTS("Traitements en cours"),
    ADHERENCE("Prises et observance"),
    PRN("Médicaments « si besoin »"),
    MEASURES("Mesures de santé"),
    LABS("Analyses (prises de sang)"),
    SLEEP("Sommeil"),
    /** Off unless ticked: substances and sexual activity noted with the evenings. */
    SLEEP_PRIVATE("Sommeil : facteurs plus personnels"),
    JOURNAL("Journal : forme et symptômes"),
    CYCLE("Cycle menstruel"),
    SYMPTOMS("Symptômes suivis"),
    PAIN("Journal de douleur"),
}

sealed interface ReportBlock {
    data class Paragraph(val text: String, val muted: Boolean = false) : ReportBlock
    data class Facts(val items: List<Pair<String, String>>) : ReportBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>, val weights: List<Float>) : ReportBlock
    data class Chart(
        val title: String,
        val points: List<Pair<LocalDateTime, List<Double>>>,
        val format: (Double) -> String,
        val band: ClosedFloatingPointRange<Double>?,
    ) : ReportBlock
    data class Subtitle(val text: String) : ReportBlock
}

data class ReportSection(val title: String, val blocks: List<ReportBlock>)

data class DoctorReport(val title: String, val period: String, val generated: String, val sections: List<ReportSection>)

/** Builds the content of the PDF report for a doctor (rendering is done by the UI layer). */
object DoctorReports {
    private val FR = Locale.FRANCE
    private val date = DateTimeFormatter.ofPattern("d MMMM yyyy", FR)
    private val shortDate = DateTimeFormatter.ofPattern("dd/MM", FR)
    private fun pct(f: Float?) = f?.let { "${(it * 100).roundToInt()} %" } ?: "—"
    private fun dec(f: Float) = "%.1f".format(FR, f)

    fun availableParts(state: AppState): List<ReportPart> = ReportPart.entries.filter {
        when (it) {
            ReportPart.PRN -> state.treatments.any { t -> t.asNeeded }
            ReportPart.MEASURES -> state.measurements.isNotEmpty()
            ReportPart.LABS -> state.labs.isNotEmpty()
            ReportPart.SLEEP -> state.sleep.isNotEmpty() || state.naps.isNotEmpty()
            ReportPart.SLEEP_PRIVATE -> state.settings.sleep.sensitiveFactors && (state.sleep.any { n -> SleepFactors.noted(state, n).any(SleepFactors::isSensitive) } || (Consumptions.enabled(state) && state.consumptions.isNotEmpty()))
            ReportPart.JOURNAL -> state.journal.any { e -> e.hasJournal }
            ReportPart.SYMPTOMS -> state.symptomLog.isNotEmpty()
            ReportPart.PAIN -> state.painLog.isNotEmpty()
            ReportPart.CYCLE -> state.profile?.menstruating == true && state.profile.cycle?.periodStarts?.isNotEmpty() == true
            else -> true
        }
    }

    fun build(state: AppState, now: LocalDateTime, days: Int, parts: Set<ReportPart>): DoctorReport {
        val today = now.toLocalDate()
        val start = today.minusDays(days - 1L)
        val name = state.profile?.name?.takeIf { it.isNotBlank() }
        val sections = buildList {
            if (ReportPart.PROFILE in parts) add(profile(state))
            if (ReportPart.TREATMENTS in parts) add(treatments(state, today))
            if (ReportPart.ADHERENCE in parts) adherence(state, now, days)?.let(::add)
            if (ReportPart.PRN in parts) prn(state, now, days)?.let(::add)
            if (ReportPart.MEASURES in parts) measures(state, today, days)?.let(::add)
            if (ReportPart.LABS in parts) labs(state)?.let(::add)
            if (ReportPart.SLEEP in parts) sleep(state, today, days)?.let(::add)
            if (ReportPart.SLEEP_PRIVATE in parts) sleepPrivate(state, today, days)?.let(::add)
            if (ReportPart.JOURNAL in parts) journal(state, start, today)?.let(::add)
            if (ReportPart.SYMPTOMS in parts) symptoms(state, today, days)?.let(::add)
            if (ReportPart.PAIN in parts) pain(state, today, days)?.let(::add)
            if (ReportPart.CYCLE in parts) cycle(state, today)?.let(::add)
        }
        return DoctorReport(
            title = "Suivi de santé" + (name?.let { " · $it" } ?: ""),
            period = "Du ${start.format(date)} au ${today.format(date)} ($days jours)",
            generated = "Généré le ${today.format(date)} avec MédiPote, à partir des données saisies par la personne.",
            sections = sections,
        )
    }

    private fun profile(state: AppState): ReportSection {
        val p = state.profile
        val facts = buildList {
            p?.age?.let { add("Âge" to "$it ans") }
            p?.sex?.let { add("Sexe" to it.label) }
            p?.weightKg?.let { add("Poids" to "${"%.1f".format(FR, it)} kg") }
            p?.heightCm?.let { add("Taille" to "$it cm") }
            add("Antécédents" to (p?.medicalHistory?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "aucun renseigné"))
            // What the person said they live with, in the app's "Ce qui m'accompagne".
            state.settings.wellbeing.takeIf { it.enabled && it.conditions.isNotEmpty() }?.let { w ->
                add("Conditions suivies dans l'appli" to w.conditions.joinToString(", ") { it.name })
            }
            add("Allergies" to (p?.allergies?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "aucune renseignée"))
        }
        return ReportSection(ReportPart.PROFILE.label, listOf(ReportBlock.Facts(facts)))
    }

    private fun posology(t: Treatment, today: LocalDate): String = when {
        t.asNeeded -> buildString {
            append("Si besoin, ${t.unit.format(t.prnQuantity)} par prise")
            t.maxPerDay?.let { append(", max $it / 24 h") }
            t.minIntervalHours?.let { append(", au moins $it h entre deux prises") }
        }
        else -> buildString {
            append(t.doses.sortedBy { it.minuteOfDay }.joinToString(", ") { "${it.label} (${t.unit.format(t.quantityOn(today, it))})" + it.daysText.let { d -> if (d.isEmpty()) "" else " $d" } })
            t.pill?.let { append(" · ${com.medipote.app.data.PillRegimen.of(it).label}") }
            when {
                t.everyDays > 1 -> append(" · tous les ${t.everyDays} jours")
                t.daysOfWeek.size < 7 -> append(" · ${t.daysOfWeek.sorted().joinToString(", ") { java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT, FR) }}")
            }
            if (t.withFood) append(" · au repas")
        }
    }

    private fun treatments(state: AppState, today: LocalDate): ReportSection {
        val current = state.treatments.filter { it.endDate == null || !it.endDate.isBefore(today) }
        if (current.isEmpty()) return ReportSection(ReportPart.TREATMENTS.label, listOf(ReportBlock.Paragraph("Aucun traitement en cours.", muted = true)))
        val rows = current.sortedBy { it.asNeeded }.map { t ->
            listOf(
                t.displayName,
                posology(t, today),
                buildString {
                    append("depuis le ${t.startDate.format(shortDate)}")
                    t.endDate?.let { append(", jusqu'au ${it.format(shortDate)}") }
                },
            )
        }
        return ReportSection(
            ReportPart.TREATMENTS.label,
            listOf(ReportBlock.Table(listOf("Médicament", "Posologie", "Période"), rows, listOf(0.28f, 0.5f, 0.22f))),
        )
    }

    private fun adherence(state: AppState, now: LocalDateTime, days: Int): ReportSection? {
        if (state.treatments.none { !it.asNeeded }) return null
        val r = Reports.adherence(state, now, days)
        val blocks = mutableListOf<ReportBlock>()
        blocks += ReportBlock.Facts(
            listOf(
                "Prises faites" to "${pct(r.rate.value)} (${r.rate.taken} sur ${r.rate.decided})",
                "À l'heure (± 30 min)" to pct(r.punctuality),
                "Écart moyen avec l'heure prévue" to (r.averageDelayMinutes?.let { "${if (it > 0) "+" else ""}$it min" } ?: "—"),
                "Prises oubliées" to "${r.missed}",
                "Journées complètes" to "${r.completeDays} sur ${r.daysWithDoses}",
            ),
        )
        if (r.perTreatment.isNotEmpty()) {
            blocks += ReportBlock.Table(
                listOf("Traitement", "Prises faites", "Écart moyen"),
                r.perTreatment.map { listOf(it.name, if (it.rate.decided == 0) "—" else "${it.rate.taken}/${it.rate.decided} (${pct(it.rate.value)})", it.averageDelayMinutes?.let { d -> "$d min" } ?: "—") },
                listOf(0.5f, 0.3f, 0.2f),
            )
        }
        val slots = r.bySlot.filter { it.value.decided > 0 }
        if (slots.size > 1) blocks += ReportBlock.Paragraph("Selon le moment : " + slots.entries.joinToString(" · ") { "${it.key.label.lowercase()} ${pct(it.value.value)}" })
        r.insights.filter { it.tone == Tone.WARN }.forEach { blocks += ReportBlock.Paragraph("• ${it.text}") }
        return ReportSection(ReportPart.ADHERENCE.label, blocks)
    }

    private fun prn(state: AppState, now: LocalDateTime, days: Int): ReportSection? {
        val prn = state.treatments.filter { it.asNeeded }
        if (prn.isEmpty()) return null
        val blocks = mutableListOf<ReportBlock>()
        for (t in prn) {
            val r = Reports.prn(state, t.id, now, days)
            blocks += ReportBlock.Subtitle(t.displayName)
            if (r.count == 0) {
                blocks += ReportBlock.Paragraph("Aucune prise sur la période.", muted = true)
                continue
            }
            blocks += ReportBlock.Facts(
                listOfNotNull(
                    "Prises" to "${r.count} en ${r.days} jours (${r.daysWithIntake} jours concernés), ${dec(r.perWeek)} par semaine",
                    r.typicalMinuteOfDay?.let { "Heure habituelle" to "vers ${Reports.formatTime(it)}" },
                    r.reasons.takeIf { it.isNotEmpty() }?.let { "Motifs" to it.take(4).joinToString(", ") { (k, n) -> "$k ($n)" } },
                    r.contexts.takeIf { it.isNotEmpty() }?.let { "Contextes" to it.take(4).joinToString(", ") { (k, n) -> "$k ($n)" } },
                    r.averageIntensity?.let { "Intensité moyenne de la gêne" to "${dec(it)}/10" },
                    r.effectiveShare?.let { "Efficacité ressentie" to "${pct(it)} « bien » ou mieux (${r.reliefRated} notées)" },
                    r.cycleShare?.let { (d, p) -> "Pendant les règles" to "${pct(d)} des prises (${pct(p)} des jours)" },
                    ("Jours au-dessus du maximum" to "${r.daysOverMax}").takeIf { r.daysOverMax > 0 },
                ),
            )
        }
        return ReportSection(ReportPart.PRN.label, blocks)
    }

    private fun measures(state: AppState, today: LocalDate, days: Int): ReportSection? {
        val types = MeasureType.entries.filter { t -> state.measurements.any { it.type == t } }
        if (types.isEmpty()) return null
        val blocks = mutableListOf<ReportBlock>()
        for (type in types) {
            val r = Measures.report(state, type, today, days)
            if (r.count == 0) continue
            blocks += ReportBlock.Subtitle("${type.label} (${type.unit})")
            val avg = if (type == MeasureType.BLOOD_PRESSURE) "${r.average!!.roundToInt()}/${r.average2?.roundToInt() ?: "?"}" else type.format(r.average!!)
            blocks += ReportBlock.Facts(
                listOfNotNull(
                    "Mesures" to "${r.count}",
                    "Moyenne" to avg + (r.averagePulse?.let { " · pouls moyen $it" } ?: ""),
                    "Minimum / maximum" to "${r.min!!.display} / ${r.max!!.display}",
                    r.inRange?.takeIf { type != MeasureType.WEIGHT }?.let { "Dans les repères" to pct(it) },
                    r.change?.takeIf { type == MeasureType.WEIGHT }?.let { "Évolution" to "${if (it >= 0) "+" else "−"}${type.format(kotlin.math.abs(it))} kg" },
                ),
            )
            if (r.count >= 2) {
                val band = when (type) {
                    MeasureType.BLOOD_PRESSURE -> 60.0..135.0
                    MeasureType.GLUCOSE -> 0.70..1.10
                    MeasureType.HEART_RATE -> 50.0..100.0
                    MeasureType.TEMPERATURE -> 35.5..37.9
                    MeasureType.OXYGEN -> 95.0..100.0
                    MeasureType.RESPIRATION -> 12.0..20.0
                    MeasureType.WEIGHT -> null
                }
                blocks += ReportBlock.Chart(type.label, Measures.forChart(r.values).map { it.at to listOfNotNull(it.value, it.value2) }, { v -> type.format(v) }, band)
            }
            val last = r.values.takeLast(12).reversed()
            blocks += ReportBlock.Table(
                listOf("Date", "Valeur", "Remarque"),
                last.map { m ->
                    listOf(
                        "${m.at.format(shortDate)} ${"%02d:%02d".format(m.at.hour, m.at.minute)}",
                        m.display + (m.pulse?.let { " · pouls $it" } ?: ""),
                        listOf(m.context, m.notes).filter { it.isNotBlank() }.joinToString(" · "),
                    )
                },
                listOf(0.25f, 0.3f, 0.45f),
            )
        }
        return ReportSection(ReportPart.MEASURES.label, blocks)
    }

    /** The blood tests the person noted: the last value of each, where it stands, and how it moved. Whatever the period. */
    private fun labs(state: AppState): ReportSection? {
        val tracked = Labs.tracked(state)
        if (tracked.isEmpty()) return null
        val sex = state.profile?.sex
        val rows = tracked.map { marker ->
            val series = Labs.series(state, marker)
            val last = series.last()
            val (low, high) = Labs.range(last, sex)
            listOf(
                Labs.name(marker), "${Labs.format(last.value, marker)} ${last.unit}", "%02d/%02d/%d".format(last.date.dayOfMonth, last.date.monthValue, last.date.year),
                if (low != null || high != null) "${low?.let { Labs.format(it, marker) } ?: "—"} à ${high?.let { Labs.format(it, marker) } ?: "—"}" else "—",
                Labs.levelText(Labs.level(last, sex)) + (Labs.trend(series)?.let { " ; $it" } ?: ""),
            )
        }
        val changes = Labs.doseChanges(state, state.labs.minOf { it.date }, state.labs.maxOf { it.date })
        return ReportSection(
            "Analyses",
            buildList {
                add(ReportBlock.Table(listOf("Analyse", "Dernière valeur", "Date", "Repères", "Situation"), rows, listOf(1.3f, 1.1f, 1f, 1f, 2f)))
                add(ReportBlock.Paragraph("Repères : ceux du laboratoire quand la personne les a notés, sinon les repères habituels (indicatifs).", muted = true))
                if (changes.isNotEmpty()) {
                    add(ReportBlock.Subtitle("Changements de traitement sur la période des analyses"))
                    changes.forEach { add(ReportBlock.Paragraph("${"%02d/%02d/%d".format(it.date.dayOfMonth, it.date.monthValue, it.date.year)} : ${it.text}")) }
                }
            },
        )
    }

    private fun sleep(state: AppState, today: LocalDate, days: Int): ReportSection? {
        val r = Sleep.report(state, today, days)
        if (r.count == 0 && r.naps.naps.isEmpty()) return null
        val facts = listOfNotNull(
            r.count.takeIf { it > 0 }?.let { "Nuits notées" to "$it" },
            r.sleeplessNights.takeIf { it > 0 }?.let { "Nuits blanches" to "$it (comptées pour 0 h de sommeil dans la moyenne)" },
            r.averageAsleep?.let { "Sommeil moyen" to "${Sleep.format(it)} (au lit ${Sleep.format(r.averageInBed ?: 0)})" },
            r.typicalBedtime?.let { "Coucher / réveil habituels" to "${Reports.formatTime(it)} / ${r.typicalWake?.let(Reports::formatTime) ?: "—"}" },
            r.averageLatency?.let { "Endormissement" to Sleep.format(it) },
            r.averageAwakenings?.let { "Réveils nocturnes" to "${dec(it)} par nuit (${Sleep.format(r.averageAwakeMinutes ?: 0)} d'éveil), ${r.calmNights} nuits sans réveil" },
            r.reasons.takeIf { it.isNotEmpty() }?.let { "Causes des réveils" to it.take(4).joinToString(", ") { (k, n) -> "${k.lowercase()} ($n)" } },
            r.averageEfficiency?.let { "Efficacité du sommeil" to pct(it) },
            r.averageQuality?.let { "Qualité ressentie" to "${dec(it)}/5" },
            r.averageRested?.let { "Nuits reposantes" to "${dec(it)}/5" },
            r.averagePleasant?.let { "Nuits agréables" to "${dec(it)}/5" },
            // Naps are counted apart: the night's figures above are about nights only.
            r.naps.takeIf { it.naps.isNotEmpty() }?.let {
                "Siestes" to "${it.naps.size} (${Sleep.format(it.averageMinutes ?: 0)} en moyenne, ${Sleep.format(it.totalMinutes)} au total)"
            },
            r.averageDailyTotal?.let { "Sommeil par jour, siestes comprises" to Sleep.format(it) },
        )
        val blocks = mutableListOf<ReportBlock>(ReportBlock.Facts(facts))
        // What went with better or worse nights, from the evenings the person noted (never the private ones, never as a cause).
        val effects = SleepFactors.effects(state, state.sleep.filter { !it.date.isBefore(today.minusDays(89)) && !it.date.isAfter(today) }).filter { !it.sensitive }.take(3)
        effects.forEach { blocks += ReportBlock.Paragraph("• ${it.label} : ${it.sentence}") }
        if (effects.isNotEmpty()) blocks += ReportBlock.Paragraph("Observations de ses notes sur 3 mois : ce qui va ensemble, pas des causes.", muted = true)
        return ReportSection(ReportPart.SLEEP.label, blocks)
    }

    /** Only on request: how often the person noted substances or sexual activity before nights, and nothing of what it "does". */
    private fun sleepPrivate(state: AppState, today: LocalDate, days: Int): ReportSection? {
        val nights = state.sleep.filter { !it.date.isBefore(today.minusDays(days - 1L)) && !it.date.isAfter(today) }
        val counts = nights.flatMap { n -> SleepFactors.noted(state, n).filter(SleepFactors::isSensitive).map(SleepFactors::label) }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        // What the person followed with the quantities, over the same days (only when they turned it on and chose to include this).
        val quantities = Consumptions.kinds(state).mapNotNull { kind ->
            val s = Consumptions.summary(state, kind, today, days)
            if (s.total == 0 && s.ml == 0.0) null
            else if (kind == com.medipote.app.data.ConsumptionKind.VAPE) "Vape (quantités notées)" to
                "${s.total} bouffées${Consumptions.nicotineLine(s.mg)?.let { ", $it (estimation)" } ?: ""} sur ${s.days} jours, ${s.daysWithout} jour${if (s.daysWithout > 1) "s" else ""} sans"
            else "${kind.label} (quantités notées)" to "${s.total} sur ${s.days} jours, ${s.daysWithout} jour${if (s.daysWithout > 1) "s" else ""} sans"
        }
        if (counts.isEmpty() && quantities.isEmpty()) return null
        return ReportSection(ReportPart.SLEEP_PRIVATE.label, listOf(
            ReportBlock.Facts(counts.map { it.key to "${it.value} soir${if (it.value > 1) "s" else ""} sur ${nights.size} nuits notées" } + quantities),
            ReportBlock.Paragraph("Notés par la personne avant ses nuits, à sa demande.", muted = true),
        ))
    }

    private fun journal(state: AppState, start: LocalDate, today: LocalDate): ReportSection? {
        val entries = state.journal.filter { !it.date.isBefore(start) && !it.date.isAfter(today) && it.hasJournal }
        if (entries.isEmpty()) return null
        fun avg(v: List<Int>) = v.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        fun ranked(v: List<String>) = v.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).joinToString(", ") { "${it.key} (${it.value})" }
        val facts = listOfNotNull(
            "Jours renseignés" to "${entries.size}",
            avg(entries.mapNotNull { it.physical })?.let { "Forme physique moyenne" to "${dec(it)}/5" },
            avg(entries.mapNotNull { it.mental })?.let { "Moral moyen" to "${dec(it)}/5" },
            entries.flatMap { it.physicalSymptoms }.takeIf { it.isNotEmpty() }?.let { "Symptômes physiques" to ranked(it) },
            entries.flatMap { it.mentalSymptoms }.takeIf { it.isNotEmpty() }?.let { "Symptômes psychologiques" to ranked(it) },
            entries.filter { it.illness.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { list ->
                "Maladies notées" to list.sortedBy { it.date }.joinToString(", ") { "${it.illness} (${it.date.format(shortDate)})" }
            },
        )
        return ReportSection(ReportPart.JOURNAL.label, listOf(ReportBlock.Facts(facts)))
    }

    /** What the person noted, symptom by symptom (strength from 1 to 5): figures only, no diagnosis. */
    private fun symptoms(state: AppState, today: LocalDate, days: Int): ReportSection? {
        val ids = state.symptomLog.map { it.symptom }.distinct()
            .filter { id -> Wellbeing.period(state, id, today, days).noted > 0 }
        if (ids.isEmpty()) return null
        val blocks = mutableListOf<ReportBlock>()
        val rows = ids.map { id ->
            val p = Wellbeing.period(state, id, today, days)
            val trend = if (p.average != null && p.previousAverage != null) {
                val diff = p.average - p.previousAverage
                when {
                    diff >= 0.5 -> "plus fort qu'avant (${dec(p.previousAverage.toFloat())})"
                    diff <= -0.5 -> "moins fort qu'avant (${dec(p.previousAverage.toFloat())})"
                    else -> "stable"
                }
            } else "—"
            listOf(Wellbeing.name(id), "${p.noted}/${p.days}", p.average?.let { "${dec(it.toFloat())}/5" } ?: "—", "${p.strongDays}", trend)
        }
        blocks += ReportBlock.Table(
            listOf("Symptôme", "Jours notés", "Force moyenne", "Jours forts (4-5)", "Évolution"), rows,
            listOf(0.24f, 0.14f, 0.16f, 0.18f, 0.28f),
        )
        ids.forEach { id ->
            val where = BodyZones.counts(state, id, today, days)
            if (where.isNotEmpty()) blocks += ReportBlock.Paragraph("• ${Wellbeing.name(id)} — où : " + where.joinToString(", ") { (z, n) -> "${z.label.lowercase()} ($n j)" })
        }
        Wellbeing.insights(state, today).forEach { blocks += ReportBlock.Paragraph("• $it") }
        blocks += ReportBlock.Paragraph(
            "Force notée par la personne de 1 (un peu) à 5 (très fort). Ce sont des observations, pas un diagnostic.",
            muted = true,
        )
        return ReportSection(ReportPart.SYMPTOMS.label, blocks)
    }

    /** The pain diary: how often, how much, where, when, what it made hard, and the notes themselves (the latest 200). */
    private fun pain(state: AppState, today: LocalDate, days: Int): ReportSection? {
        val s = Pain.summary(state, today, days)
        if (s.entries == 0) return null
        val from = today.minusDays(days - 1L)
        val list = Pain.between(state, from, today)
        val blocks = mutableListOf<ReportBlock>()
        blocks += ReportBlock.Facts(
            listOfNotNull(
                "Période" to "${from.format(date)} au ${today.format(date)} ($days jours)",
                "Notes" to "${s.entries}",
                "Jours avec douleur" to "${s.daysWithPain} sur $days",
                "Intensité moyenne" to Pain.avgText(s.average),
                "Intensité la plus forte" to "${s.max}/10",
                "Notes à 7/10 ou plus" to "${s.strong}",
                s.moments.firstOrNull()?.let { (m, n) -> "Moment le plus fréquent" to "${m.label} ($n notes)" },
            ),
        )
        if (s.zones.isNotEmpty()) {
            blocks += ReportBlock.Subtitle("Où, et avec quelle intensité")
            blocks += ReportBlock.Table(
                listOf("Zone", "Notes", "Intensité moyenne", "Plus forte"),
                s.zones.take(15).map { z -> listOf(z.zone.label, "${z.count}", "%.1f/10".format(FR, z.average), "${z.max}/10") },
                listOf(0.46f, 0.12f, 0.24f, 0.18f),
            )
        }
        if (s.impacts.isNotEmpty()) {
            blocks += ReportBlock.Subtitle("Ce que la douleur a rendu difficile")
            blocks += ReportBlock.Paragraph(s.impacts.joinToString(", ") { "${Pain.impactLabel(it.first)} (${it.second} notes)" })
        }
        if (s.kinds.isNotEmpty()) blocks += ReportBlock.Paragraph("Comment elle est décrite : " + s.kinds.joinToString(", ") { "${Pain.kindLabel(it.first).lowercase()} (${it.second})" })
        val points = (0 until days).mapNotNull { back ->
            val d = today.minusDays((days - 1 - back).toLong())
            Pain.on(state, d).maxOfOrNull { it.intensity }?.let { d.atTime(12, 0) to listOf(it.toDouble()) }
        }
        if (points.size >= 2) blocks += ReportBlock.Chart("Douleur la plus forte de chaque jour (sur 10)", points, { v -> "${v.toInt()}/10" }, null)
        blocks += ReportBlock.Subtitle("Les notes" + if (list.size > 200) " (les 200 plus récentes sur ${list.size})" else "")
        blocks += ReportBlock.Table(
            listOf("Date", "Où", "/10", "Comment", "Gêne", "Remarque"),
            list.sortedByDescending { it.at }.take(200).map { e ->
                listOf(
                    e.at.format(DateTimeFormatter.ofPattern("dd/MM HH:mm", FR)), Pain.placesWithLevels(e), "${e.intensity}",
                    e.kinds.joinToString(", ") { Pain.kindLabel(it).lowercase() }.ifEmpty { "—" },
                    e.impacts.joinToString(", ") { Pain.impactLabel(it).lowercase() }.ifEmpty { "—" }, e.note.ifBlank { "—" },
                )
            },
            listOf(0.13f, 0.27f, 0.06f, 0.16f, 0.19f, 0.19f),
        )
        blocks += ReportBlock.Paragraph(
            "Journal tenu par la personne : l'intensité va de 0 (pas de douleur) à 10 (la pire douleur imaginable). Ce sont des observations, pas un diagnostic ; elles complètent l'examen et le certificat médical sans les remplacer.",
            muted = true,
        )
        return ReportSection(ReportPart.PAIN.label, blocks)
    }

    private fun cycle(state: AppState, today: LocalDate): ReportSection? {
        val info = state.profile?.cycle?.takeIf { state.profile.menstruating && it.periodStarts.isNotEmpty() } ?: return null
        val starts = info.periodStarts.sorted().takeLast(6)
        val status = Cycle.status(info, today)
        val facts = listOfNotNull(
            "Derniers débuts de règles" to starts.reversed().joinToString(", ") { it.format(shortDate) },
            "Durée moyenne du cycle" to "${Cycle.averageLength(info)} jours",
            "Durée des règles" to "${info.periodLength} jours",
            status?.let { "Prochaines règles estimées" to it.nextPeriod.format(date) },
            status?.takeIf { it.lateDays > 0 }?.let { "Retard" to "${it.lateDays} jours" },
            starts.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }.takeIf { it.size >= 2 }?.let { "Cycles récents" to it.joinToString(", ") { d -> "$d j" } },
        )
        val stats = CycleStats.report(state, today)
        val blocks = mutableListOf<ReportBlock>(ReportBlock.Facts(facts))
        if (stats != null) {
            val extra = listOfNotNull(
                stats.spread?.takeIf { stats.lengths.size >= 3 }?.let { "Écart entre le cycle le plus court et le plus long" to "$it jours (${stats.shortest} à ${stats.longest} jours)" },
                stats.averagePeriodDays?.let { "Durée des règles notée au journal" to "${dec(it.toFloat())} jours en moyenne" },
                stats.flowDays.takeIf { it.isNotEmpty() }?.let { "Flux noté" to it.joinToString(", ") { (f, n) -> "${f.label.lowercase()} ($n j)" } },
                stats.symptoms.takeIf { it.isNotEmpty() }?.let { "Symptômes du cycle" to it.joinToString(", ") { (k, n) -> "${k.lowercase()} ($n)" } },
                stats.periodMedIntakes.takeIf { it > 0 }?.let { "Médicaments contre la douleur pendant les règles" to "$it prises" },
            )
            if (extra.isNotEmpty()) blocks += ReportBlock.Facts(extra)
            stats.insights.filter { it.tone == Tone.WARN }.forEach { blocks += ReportBlock.Paragraph("• ${it.text}") }
        }
        return ReportSection(ReportPart.CYCLE.label, blocks)
    }
}
