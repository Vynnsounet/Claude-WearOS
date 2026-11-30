package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.ConsumptionKind
import com.medipote.app.data.TakeStatus
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/** What the comparison is about: alcohol, nicotine (cigarettes and vape together), cannabis, the others. */
enum class ConsumptionGroup(val emoji: String, val label: String, val kinds: List<ConsumptionKind>) {
    ALCOHOL("🍷", "Alcool", listOf(ConsumptionKind.ALCOHOL)),
    NICOTINE("🚬", "Nicotine", listOf(ConsumptionKind.TOBACCO, ConsumptionKind.VAPE)),
    CANNABIS("🌿", "Cannabis", listOf(ConsumptionKind.CANNABIS)),
    OTHER("💊", "Autres produits", listOf(ConsumptionKind.OTHER)),
}

/** One thing that goes with a consumption in the person's other habits, in plain figures. Never a cause. */
data class HabitEffect(
    val group: ConsumptionGroup,
    /** « avec » or « beaucoup » (the heavier days alone). */
    val level: String,
    val outcome: String,
    val timing: String,
    val withDays: Int,
    val withoutDays: Int,
    val diff: Double,
    val strength: Double,
    val text: String,
) {
    val sentence: String get() = "${group.emoji} ${if (level == "beaucoup") "Beaucoup de ${group.label.lowercase()}" else group.label}, $timing : $text ($withDays jours avec, $withoutDays sans)."
}

/** One week of the trend: how much, and how the rest of the week went. */
data class TrendLine(val group: ConsumptionGroup, val metric: String, val r: Double, val weeks: Int) {
    val up: Boolean get() = r > 0
    val sentence: String get() = "${group.emoji} Les semaines où ta consommation de ${group.label.lowercase()} monte, $metric ${if (up) "monte" else "baisse"} en général ($weeks semaines)."
}

/**
 * « Mes habitudes selon ma consommation »: for each product followed, what else changes on the days it was noted, the same day and the day
 * after: the water, the doses taken on time, the time of going to bed and of getting up, the naps. Only what the notes show, the usual
 * minimum of days on each side, and a difference worth saying; never as a cause (a hard day can also come before a drink). The weekly
 * view looks at the other direction of time: when the weeks go up or down together.
 */
object ConsumptionHabits {
    const val DAYS = 90
    const val MIN_WITH = 5
    const val MIN_WITHOUT = 5
    const val LOTS_ALCOHOL = Consumptions.ALCOHOL_DAY + 1
    const val MIN_WEEKS = 6
    const val MIN_R = 0.55

    private enum class Outcome(val label: String, val threshold: Double) {
        WATER("l'eau", 300.0), ON_TIME("les prises à l'heure", 15.0), BEDTIME("le coucher", 30.0), WAKE("le lever", 30.0), NAPS("les siestes", 0.4),
    }

    /** The amount of [group] on [date], in a comparable unit: drinks, cigarettes (the vape at its middle equivalent), or the plain count. */
    fun exposure(state: AppState, date: LocalDate, group: ConsumptionGroup): Double = when (group) {
        ConsumptionGroup.NICOTINE -> Consumptions.totalOn(state, date, ConsumptionKind.TOBACCO) + Consumptions.mgOn(state, date) / Consumptions.MG_PER_CIGARETTE_MID
        else -> group.kinds.sumOf { Consumptions.totalOn(state, date, it) }.toDouble()
    }

    private fun followed(state: AppState): List<ConsumptionGroup> {
        val kinds = Consumptions.kinds(state)
        return ConsumptionGroup.entries.filter { g -> g.kinds.any { it in kinds } }
    }

    private fun value(state: AppState, date: LocalDate, outcome: Outcome): Double? = when (outcome) {
        Outcome.WATER -> state.entryFor(date).let { e -> if (e.drinks.isNotEmpty() || e.waterGlasses > 0) Water.ml(e, state.settings.water).toDouble() else null }
        Outcome.ON_TIME -> {
            val logs = state.doseLogs.filter { it.scheduled.toLocalDate() == date }
            if (logs.size < 2) null else logs.count { it.status == TakeStatus.ON_TIME } * 100.0 / logs.size
        }
        // The evening of [date] is followed by the night dated the next day.
        Outcome.BEDTIME -> state.sleep.firstOrNull { it.date == date.plusDays(1) }?.takeIf { !it.noSleep }?.bedtime?.let { b ->
            val m = b.hour * 60 + b.minute
            (if (m < 12 * 60) m + 24 * 60 else m).toDouble()
        }
        Outcome.WAKE -> state.sleep.firstOrNull { it.date == date.plusDays(1) }?.takeIf { !it.noSleep }?.wakeTime?.let { (it.hour * 60 + it.minute).toDouble() }
        Outcome.NAPS -> if (state.naps.isEmpty()) null else state.naps.count { it.date == date }.toDouble()
    }

    private fun clock(minutes: Int): String = Sleep.format(minutes)

    private fun phrase(outcome: Outcome, diff: Double): String {
        val more = diff > 0
        return when (outcome) {
            Outcome.WATER -> "tu bois ${Water.format(abs(diff).toInt())} d'eau ${if (more) "de plus" else "de moins"}"
            Outcome.ON_TIME -> "${abs(diff).toInt()} points de prises à l'heure ${if (more) "en plus" else "en moins"}"
            Outcome.BEDTIME -> "tu te couches ${clock(abs(diff).toInt())} ${if (more) "plus tard" else "plus tôt"}"
            Outcome.WAKE -> "tu te lèves ${clock(abs(diff).toInt())} ${if (more) "plus tard" else "plus tôt"}"
            Outcome.NAPS -> "${"%.1f".format(Locale.FRANCE, abs(diff))} sieste ${if (more) "de plus" else "de moins"} par jour"
        }
    }

    /** What goes with each product followed in the person's other habits, strongest first (at most three per product, six in all). */
    fun effects(state: AppState, today: LocalDate): List<HabitEffect> {
        if (!Consumptions.enabled(state)) return emptyList()
        val since = state.settings.consumption.since
        val from = today.minusDays(DAYS - 1L).let { if (since != null && since.isAfter(it)) since else it }
        val dates = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
        val out = mutableListOf<HabitEffect>()
        for (group in followed(state)) {
            val amounts = dates.associateWith { exposure(state, it, group) }
            val positive = amounts.values.filter { it > 0 }.sorted()
            val lots = when {
                group == ConsumptionGroup.ALCOHOL -> LOTS_ALCOHOL.toDouble()
                positive.size >= 8 -> positive[positive.size * 3 / 4]
                else -> null
            }
            val levels = buildList {
                add("avec" to { a: Double -> a > 0 })
                if (lots != null) add("beaucoup" to { a: Double -> a >= lots })
            }
            val perGroup = mutableListOf<HabitEffect>()
            for ((level, test) in levels) {
                val with = dates.filter { test(amounts.getValue(it)) }
                val without = dates.filter { amounts.getValue(it) == 0.0 }
                if (with.size < MIN_WITH || without.size < MIN_WITHOUT) continue
                for (outcome in Outcome.entries) {
                    for (lag in 0..1) {
                        // The bedtime is the evening itself: only on the day. The wake-up is the next morning: only the day after.
                        if (outcome == Outcome.BEDTIME && lag == 1) continue
                        if (outcome == Outcome.WAKE && lag == 0) continue
                        // Naps and the day-after doses: the same day only for naps.
                        if (outcome == Outcome.NAPS && lag == 1) continue
                        fun v(d: LocalDate) = value(state, d.plusDays(lag.toLong()).let { if (outcome == Outcome.BEDTIME || outcome == Outcome.WAKE) d else it }, outcome)
                        val a = with.mapNotNull(::v); val b = without.mapNotNull(::v)
                        if (a.size < MIN_WITH || b.size < MIN_WITHOUT) continue
                        val diff = a.average() - b.average()
                        if (abs(diff) < outcome.threshold) continue
                        val timing = if (outcome == Outcome.WAKE || lag == 1) "le lendemain" else "le jour même"
                        perGroup += HabitEffect(group, level, outcome.label, timing, a.size, b.size, diff, abs(diff) / outcome.threshold, phrase(outcome, diff))
                    }
                }
            }
            // The same finding at « avec » and « beaucoup »: keep the clearest one.
            out += perGroup.groupBy { it.outcome to it.timing }.map { (_, v) -> v.maxBy { it.strength } }.sortedByDescending { it.strength }.take(3)
        }
        return out.sortedByDescending { it.strength }.take(6)
    }

    /** The total of [group] for each of the last [weeks] weeks (oldest first), in the unit of [exposure]. */
    fun weekly(state: AppState, today: LocalDate, group: ConsumptionGroup, weeks: Int = 8): List<Double> =
        (weeks - 1 downTo 0).map { w ->
            val end = today.minusDays(w * 7L)
            (0 until 7).sumOf { exposure(state, end.minusDays(it.toLong()), group) }
        }

    private fun pearson(x: List<Double>, y: List<Double>): Double? {
        if (x.size < 3) return null
        val mx = x.average(); val my = y.average()
        val sx = sqrt(x.sumOf { (it - mx) * (it - mx) }); val sy = sqrt(y.sumOf { (it - my) * (it - my) })
        if (sx == 0.0 || sy == 0.0) return null
        return x.indices.sumOf { (x[it] - mx) * (y[it] - my) } / (sx * sy)
    }

    /**
     * The weeks side by side: when a product goes up from a week to the next, does the mood, the sleep, the water or the doses on time go
     * up or down with it? Said only with at least [MIN_WEEKS] weeks of both and a clear link; the direction of time is not known.
     */
    fun trend(state: AppState, today: LocalDate, weeks: Int = 8): List<TrendLine> {
        if (!Consumptions.enabled(state)) return emptyList()
        val out = mutableListOf<TrendLine>()
        for (group in followed(state)) {
            val x = weekly(state, today, group, weeks)
            val ranges = (weeks - 1 downTo 0).map { w -> (0 until 7).map { today.minusDays(w * 7L + it) } }
            fun metric(label: String, f: (LocalDate) -> Double?) {
                val pairs = ranges.mapIndexedNotNull { i, days -> days.mapNotNull(f).takeIf { it.size >= 3 }?.average()?.let { x[i] to it } }
                if (pairs.size < MIN_WEEKS) return
                val r = pearson(pairs.map { it.first }, pairs.map { it.second }) ?: return
                if (abs(r) >= MIN_R) out += TrendLine(group, label, r, pairs.size)
            }
            metric("ton moral") { d -> state.entryFor(d).mental?.toDouble() }
            metric("ton sommeil") { d -> state.sleep.firstOrNull { it.date == d }?.takeIf { !it.noSleep }?.asleepMinutes?.toDouble() }
            metric("ton eau") { d -> value(state, d, Outcome.WATER) }
            metric("tes prises à l'heure") { d -> value(state, d, Outcome.ON_TIME) }
        }
        return out.sortedByDescending { abs(it.r) }.take(4)
    }
}
