package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.Consumption
import com.medipote.app.data.ConsumptionKind
import java.time.LocalDate

/** The numbers of one kind over a few days: what was noted, the days with and without, and the week before. Never a score. */
data class ConsumptionSummary(
    val kind: ConsumptionKind,
    val total: Int,
    val daysWith: Int,
    val daysWithout: Int,
    /** Days looked at (a day without a note counts as a day without). */
    val days: Int,
    val previousTotal: Int,
    /** Vape only: the nicotine of the period, in mg, and the liquid noted directly, in ml. */
    val mg: Double = 0.0,
    val ml: Double = 0.0,
)

/** A number to call when the person wants to talk, shown only when they ask. */
data class ConsumptionHelp(val name: String, val number: String, val dial: String, val about: String)

/** A thing to know about a treatment and a consumption: general, from the usual leaflets, for a pharmacist to review. */
data class ConsumptionNote(val kind: ConsumptionKind, val treatment: String, val emoji: String, val text: String)

/**
 * Following what one drinks, smokes or takes, if one chooses to. Everything stays on the phone, nothing is scored or rewarded:
 * only what was noted, the totals, the days without, and what it goes with in the nights and the days (the comparison of
 * « Ma soirée », which a consumption feeds). Off until turned on; never in the doctor's report unless the person ticks it.
 */
object Consumptions {
    const val MAX_PER_DAY = 99

    /** Santé publique France, for alcohol: at most 10 standard drinks a week, at most 2 a day, and days without. A reference, not a verdict. */
    const val ALCOHOL_WEEK = 10
    const val ALCOHOL_DAY = 2

    /** Nicotine absorbed from one cigarette: about 1 to 2 mg. The vape's equivalent is always given as this range, never as a measure. */
    const val MG_PER_CIGARETTE_LOW = 1.0
    const val MG_PER_CIGARETTE_HIGH = 2.0
    const val MG_PER_CIGARETTE_MID = 1.5
    const val MAX_PUFFS = 999

    val HELP: List<ConsumptionHelp> = listOf(
        ConsumptionHelp("Tabac Info Service", "39 89", "3989", "Pour arrêter ou réduire le tabac, sans jugement."),
        ConsumptionHelp("Alcool Info Service", "0 980 980 930", "0980980930", "Pour parler de sa consommation d'alcool, ou de celle d'un proche."),
        ConsumptionHelp("Drogues Info Service", "0 800 23 13 13", "0800231313", "Pour parler de cannabis ou d'autres produits, anonymement."),
    )

    /** The kinds the person follows (none while it is off). */
    fun kinds(state: AppState): List<ConsumptionKind> {
        val c = state.settings.consumption
        if (!c.enabled) return emptyList()
        // Before 1.44 the tobacco line covered the vape: whoever followed it is offered the vape beside it, until they say no.
        if (ConsumptionKind.TOBACCO in c.kinds && ConsumptionKind.VAPE !in c.kinds && !c.vape.optedOut) {
            return c.kinds.flatMap { if (it == ConsumptionKind.TOBACCO) listOf(it, ConsumptionKind.VAPE) else listOf(it) }
        }
        return c.kinds
    }

    fun enabled(state: AppState): Boolean = kinds(state).isNotEmpty()

    fun totalOn(state: AppState, date: LocalDate, kind: ConsumptionKind): Int =
        state.consumptions.filter { it.date == date && it.kind == kind }.sumOf { it.count }

    /** Something was noted for [kind] that day (puffs, liquid or nicotine for the vape). */
    fun presence(state: AppState, date: LocalDate, kind: ConsumptionKind): Boolean =
        state.consumptions.any { it.date == date && it.kind == kind && (it.count > 0 || it.ml > 0.0 || it.mg > 0.0) }

    fun mgOn(state: AppState, date: LocalDate): Double = state.consumptions.filter { it.date == date && it.kind == ConsumptionKind.VAPE }.sumOf { it.mg }

    fun mlOn(state: AppState, date: LocalDate): Double = state.consumptions.filter { it.date == date && it.kind == ConsumptionKind.VAPE }.sumOf { it.ml }

    fun countOn(state: AppState, date: LocalDate, kind: ConsumptionKind, name: String = ""): Int =
        state.consumptions.firstOrNull { it.date == date && it.kind == kind && it.name == name }?.count ?: 0

    /** The names written for « autre » over the last weeks, most recent first, to offer them again. */
    fun otherNames(state: AppState, today: LocalDate): List<String> =
        state.consumptions.filter { it.kind == ConsumptionKind.OTHER && it.name.isNotBlank() && !it.date.isBefore(today.minusDays(90)) }
            .sortedByDescending { it.date }.map { it.name }.distinct()

    /** The factor tag a day's quantity leaves in « Ma soirée »: a drink or two is « un verre », more is « plusieurs ». */
    internal fun tagFor(kind: ConsumptionKind, total: Int, name: String): String = when (kind) {
        ConsumptionKind.ALCOHOL -> "alcohol=${if (total <= ALCOHOL_DAY) "little" else "lots"}"
        ConsumptionKind.OTHER -> if (name.isBlank()) "drug" else "drug=${name.replace('|', ' ').take(40)}"
        else -> kind.factor
    }

    /** Keeps « Ma soirée » in step with the lines: the factor of [kind] is there while something is noted, gone once it is all removed from here. */
    private fun syncTag(state: AppState, date: LocalDate, kind: ConsumptionKind, had: Boolean): AppState {
        val present = ConsumptionKind.entries.filter { it.factor == kind.factor }.any { presence(state, date, it) }
        val tags = state.evenings[date.toString()].orEmpty()
        val others = tags.filter { SleepFactors.baseOf(it) != kind.factor }
        return when {
            present -> {
                val name = state.consumptions.firstOrNull { it.date == date && it.kind == kind }?.name.orEmpty()
                SleepFactors.setEvening(state, date, others + tagFor(kind, totalOn(state, date, kind), name))
            }
            had -> SleepFactors.setEvening(state, date, others)
            else -> state
        }
    }

    private fun keep(lines: List<Consumption>, date: LocalDate) = lines.filter { !it.date.isBefore(date.minusDays(400)) }

    /**
     * Notes [count] of [kind] on [date] (0 removes the line), and keeps « Ma soirée » in step so the same comparisons of the nights and
     * days work without typing twice. Only what was noted here is touched: a factor ticked by hand stays unless this very line is removed.
     * The vape goes through [addVape], which knows the liquid.
     */
    fun set(state: AppState, date: LocalDate, kind: ConsumptionKind, name: String, count: Int): AppState {
        if (kind == ConsumptionKind.VAPE) return addVape(state, date, count.coerceIn(0, MAX_PUFFS) - totalOn(state, date, kind), 0.0)
        val clean = name.trim().take(40)
        val n = count.coerceIn(0, MAX_PER_DAY)
        val had = state.consumptions.any { it.date == date && it.kind == kind && it.name == clean }
        val others = state.consumptions.filterNot { it.date == date && it.kind == kind && it.name == clean }
        val lines = if (n == 0) others else others + Consumption(date, kind, clean, n)
        return syncTag(state.copy(consumptions = keep(lines, date)), date, kind, had)
    }

    fun add(state: AppState, date: LocalDate, kind: ConsumptionKind, name: String, delta: Int): AppState =
        if (kind == ConsumptionKind.VAPE) addVape(state, date, delta, 0.0)
        else set(state, date, kind, name, countOn(state, date, kind, name.trim().take(40)) + delta)

    /**
     * Notes [puffs] more (or fewer) and [ml] more (or fewer) of vape liquid on [date]: the nicotine is worked out now, with the liquid the
     * person has now (puffs × ml per puff × mg per ml, plus the liquid noted directly × mg per ml).
     */
    fun addVape(state: AppState, date: LocalDate, puffs: Int, ml: Double): AppState {
        val v = state.settings.consumption.vape
        val line = state.consumptions.firstOrNull { it.date == date && it.kind == ConsumptionKind.VAPE && it.name.isEmpty() }
        val count0 = line?.count ?: 0
        val ml0 = line?.ml ?: 0.0
        val count = (count0 + puffs).coerceIn(0, MAX_PUFFS)
        val liquid = (Math.round((ml0 + ml) * 10.0) / 10.0).coerceIn(0.0, 50.0)
        val mg = ((line?.mg ?: 0.0) + (count - count0) * v.mlPerPuff * v.mgMl + (liquid - ml0) * v.mgMl).coerceAtLeast(0.0)
        val others = state.consumptions.filterNot { it.date == date && it.kind == ConsumptionKind.VAPE && it.name.isEmpty() }
        val lines = if (count == 0 && liquid == 0.0) others else others + Consumption(date, ConsumptionKind.VAPE, "", count, ml = liquid, mg = if (count == 0 && liquid == 0.0) 0.0 else mg)
        return syncTag(state.copy(consumptions = keep(lines, date)), date, ConsumptionKind.VAPE, line != null)
    }

    /** « ≈ 3 à 6 cigarettes »: what [mg] of nicotine would be in cigarettes, as a range because the absorption varies. Null for nothing. */
    fun equivalent(mg: Double): Pair<Double, Double>? =
        if (mg <= 0.0) null else mg / MG_PER_CIGARETTE_HIGH to mg / MG_PER_CIGARETTE_LOW

    private fun fmt(x: Double): String = if (x >= 2.0) "${Math.round(x)}" else "%.1f".format(java.util.Locale.FRANCE, x)

    fun equivalentText(mg: Double): String? {
        val (low, high) = equivalent(mg) ?: return null
        val a = fmt(low); val b = fmt(high)
        val plural = if (high >= 2.0) "cigarettes" else "cigarette"
        return if (a == b) "≈ $a $plural" else "≈ $a à $b $plural"
    }

    /** « ≈ 18 mg de nicotine, soit ≈ 9 à 18 cigarettes »: the vape of a period in plain words, always with the reserve of an estimate. */
    fun nicotineLine(mg: Double): String? =
        equivalentText(mg)?.let { "≈ ${if (mg >= 10) Math.round(mg).toString() else "%.1f".format(java.util.Locale.FRANCE, mg)} mg de nicotine, soit $it" }

    /** The first day counted: the day it was turned on, or a month back at the most. */
    private fun start(state: AppState, today: LocalDate, days: Int): LocalDate {
        val from = today.minusDays(days - 1L)
        val since = state.settings.consumption.since ?: return from
        return if (since.isAfter(from)) since else from
    }

    /** What was noted over the last [days] days ending [today], and the [days] before for comparison. */
    fun summary(state: AppState, kind: ConsumptionKind, today: LocalDate, days: Int = 7): ConsumptionSummary {
        val from = start(state, today, days)
        val span = java.time.temporal.ChronoUnit.DAYS.between(from, today).toInt() + 1
        val dates = (0 until span).map { from.plusDays(it.toLong()) }
        val perDay = dates.map { totalOn(state, it, kind) }
        val without = dates.count { !presence(state, it, kind) }
        val before = (1..days).sumOf { totalOn(state, today.minusDays((days - 1 + it).toLong()), kind) }
        val mg = if (kind == ConsumptionKind.VAPE) dates.sumOf { mgOn(state, it) } else 0.0
        val ml = if (kind == ConsumptionKind.VAPE) dates.sumOf { mlOn(state, it) } else 0.0
        return ConsumptionSummary(kind, perDay.sum(), span - without, without, span, before, mg, ml)
    }

    /** Alcohol over [days] against the reference, in plain words and without a mood: null for other kinds or when nothing to say. */
    fun alcoholReference(summary: ConsumptionSummary): String =
        "Repère de santé publique : au plus $ALCOHOL_WEEK verres par semaine, au plus $ALCOHOL_DAY par jour, et des jours sans."

    /** The sentence of a week: « 6 verres, 3 jours sans ». */
    fun weekLine(s: ConsumptionSummary): String {
        val unit = when (s.kind) {
            ConsumptionKind.ALCOHOL -> if (s.total > 1) "verres" else "verre"
            ConsumptionKind.TOBACCO -> if (s.total > 1) "cigarettes" else "cigarette"
            ConsumptionKind.VAPE -> if (s.total > 1) "bouffées" else "bouffée"
            else -> if (s.total > 1) "prises" else "prise"
        }
        val without = "${s.daysWithout} jour${if (s.daysWithout > 1) "s" else ""} sans"
        if (s.kind == ConsumptionKind.VAPE && s.total == 0 && s.ml > 0.0) return "${"%.1f".format(java.util.Locale.FRANCE, s.ml)} ml de liquide · $without"
        return if (s.total == 0) "Rien noté · $without" else "${s.total} $unit · $without"
    }

    /**
     * What goes with the nights and the days when this kind is noted: the figures of « Ma soirée » and « Ce qui change tes jours »,
     * limited to the substances. Never a cause, and nothing below the usual minimum of days on each side.
     */
    fun effects(state: AppState, today: LocalDate): List<String> {
        if (!enabled(state)) return emptyList()
        val ids = kinds(state).map { it.factor }.toSet()
        val nights = state.sleep.filter { !it.date.isBefore(today.minusDays(89)) && !it.date.isAfter(today) }
        val sleep = SleepFactors.effects(state, nights).filter { SleepFactors.baseOf(it.key) in ids }.map { "${it.emoji} ${it.label} : ${it.sentence}" }
        val days = DayFactors.effects(state, today).filter { SleepFactors.baseOf(it.key) in ids }.map { "${it.emoji} ${it.sentence}" }
        return (sleep + days).distinct().take(6)
    }

    /** General notes between a kind followed and the treatments in progress: for a pharmacist to review, the leaflet prevails. */
    fun notes(state: AppState, today: LocalDate): List<ConsumptionNote> {
        val followed = kinds(state)
        if (followed.isEmpty()) return emptyList()
        val active = state.treatments.filter { it.isActiveOn(today) }
        return buildList {
            active.forEach { t ->
                if (ConsumptionKind.ALCOHOL in followed) {
                    Precautions.notes(t.drugId).filter { it.emoji == "🍷" }.forEach { add(ConsumptionNote(ConsumptionKind.ALCOHOL, t.displayName, "🍷", it.text)) }
                    if (t.drugId == "paracetamol") add(ConsumptionNote(ConsumptionKind.ALCOHOL, t.displayName, "🍷", "L'alcool et le paracétamol abîment tous les deux le foie : évite de les cumuler à fortes doses."))
                }
                if (ConsumptionKind.TOBACCO in followed && t.pill != null) {
                    add(ConsumptionNote(ConsumptionKind.TOBACCO, t.displayName, "🚬", "Fumer avec une pilule contenant des œstrogènes augmente le risque cardiovasculaire, surtout après 35 ans : parles-en à ton médecin ou à ton pharmacien."))
                }
                if (ConsumptionKind.CANNABIS in followed && Precautions.isSedating(t.drugId)) {
                    add(ConsumptionNote(ConsumptionKind.CANNABIS, t.displayName, "🌿", "Le cannabis peut renforcer la somnolence de ce médicament."))
                }
            }
        }.distinctBy { it.kind to it.treatment to it.text }
    }
}
