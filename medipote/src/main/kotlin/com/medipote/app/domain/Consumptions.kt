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

    val HELP: List<ConsumptionHelp> = listOf(
        ConsumptionHelp("Tabac Info Service", "39 89", "3989", "Pour arrêter ou réduire le tabac, sans jugement."),
        ConsumptionHelp("Alcool Info Service", "0 980 980 930", "0980980930", "Pour parler de sa consommation d'alcool, ou de celle d'un proche."),
        ConsumptionHelp("Drogues Info Service", "0 800 23 13 13", "0800231313", "Pour parler de cannabis ou d'autres produits, anonymement."),
    )

    /** The kinds the person follows (none while it is off). */
    fun kinds(state: AppState): List<ConsumptionKind> = if (state.settings.consumption.enabled) state.settings.consumption.kinds else emptyList()

    fun enabled(state: AppState): Boolean = kinds(state).isNotEmpty()

    fun totalOn(state: AppState, date: LocalDate, kind: ConsumptionKind): Int =
        state.consumptions.filter { it.date == date && it.kind == kind }.sumOf { it.count }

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

    /**
     * Notes [count] of [kind] on [date] (0 removes the line), and keeps « Ma soirée » in step so the same comparisons of the nights and
     * days work without typing twice. Only what was noted here is touched: a factor ticked by hand stays unless this very line is removed.
     */
    fun set(state: AppState, date: LocalDate, kind: ConsumptionKind, name: String, count: Int): AppState {
        val clean = name.trim().take(40)
        val n = count.coerceIn(0, MAX_PER_DAY)
        val had = state.consumptions.any { it.date == date && it.kind == kind && it.name == clean }
        val others = state.consumptions.filterNot { it.date == date && it.kind == kind && it.name == clean }
        val lines = if (n == 0) others else others + Consumption(date, kind, clean, n)
        val keep = lines.filter { !it.date.isBefore(date.minusDays(400)) }
        var next = state.copy(consumptions = keep)
        val total = totalOn(next, date, kind)
        val tags = next.evenings[date.toString()].orEmpty()
        if (total > 0) {
            val name1 = next.consumptions.firstOrNull { it.date == date && it.kind == kind }?.name.orEmpty()
            next = SleepFactors.setEvening(next, date, tags.filter { SleepFactors.baseOf(it) != kind.factor } + tagFor(kind, total, name1))
        } else if (had) {
            next = SleepFactors.setEvening(next, date, tags.filter { SleepFactors.baseOf(it) != kind.factor })
        }
        return next
    }

    fun add(state: AppState, date: LocalDate, kind: ConsumptionKind, name: String, delta: Int): AppState =
        set(state, date, kind, name, countOn(state, date, kind, name.trim().take(40)) + delta)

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
        val perDay = (0 until span).map { totalOn(state, from.plusDays(it.toLong()), kind) }
        val before = (1..days).sumOf { totalOn(state, today.minusDays((days - 1 + it).toLong()), kind) }
        return ConsumptionSummary(kind, perDay.sum(), perDay.count { it > 0 }, perDay.count { it == 0 }, span, before)
    }

    /** Alcohol over [days] against the reference, in plain words and without a mood: null for other kinds or when nothing to say. */
    fun alcoholReference(summary: ConsumptionSummary): String =
        "Repère de santé publique : au plus $ALCOHOL_WEEK verres par semaine, au plus $ALCOHOL_DAY par jour, et des jours sans."

    /** The sentence of a week: « 6 verres, 3 jours sans ». */
    fun weekLine(s: ConsumptionSummary): String {
        val unit = when (s.kind) {
            ConsumptionKind.ALCOHOL -> if (s.total > 1) "verres" else "verre"
            ConsumptionKind.TOBACCO -> if (s.total > 1) "cigarettes ou bouffées" else "cigarette ou bouffée"
            else -> if (s.total > 1) "prises" else "prise"
        }
        val without = "${s.daysWithout} jour${if (s.daysWithout > 1) "s" else ""} sans"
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
