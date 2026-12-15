package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.SleepNight
import com.medipote.app.data.SleepStageType
import java.time.LocalDate
import kotlin.math.roundToInt

/** What a phase usually represents in an adult's night, as a share of the time spent in these phases (indicative, not a diagnosis). */
data class PhaseReference(val low: Int, val high: Int)

/** Averages of the light, deep and REM sleep over a period, from the nights where the phases are known. */
data class PhaseReport(
    val days: Int,
    /** Nights of the period with phases, oldest first. */
    val nights: List<SleepNight>,
    /** Average minutes per phase and per night. */
    val minutes: Map<SleepStageType, Int>,
    /** Share of each phase in the three phases together, in percent. */
    val share: Map<SleepStageType, Int>,
    /** The same shares for the period before (same length), when it has nights with phases. */
    val previousShare: Map<SleepStageType, Int>?,
    val bestDeep: SleepNight?,
    val worstDeep: SleepNight?,
) {
    val count: Int get() = nights.size
}

object SleepPhases {
    val REFERENCE = mapOf(
        SleepStageType.DEEP to PhaseReference(13, 23),
        SleepStageType.REM to PhaseReference(20, 25),
        SleepStageType.LIGHT to PhaseReference(45, 55),
    )

    /** Fewest nights before a lasting trend is spoken about: one bad night is not a pattern. */
    const val MIN_NIGHTS = 5

    private fun phased(state: AppState, from: LocalDate, to: LocalDate): List<SleepNight> =
        state.sleep.filter { it.phased && !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedBy { it.date }

    private fun shares(nights: List<SleepNight>): Map<SleepStageType, Int>? {
        val totals = SleepStageType.entries.associateWith { t -> nights.sumOf { it.phaseMinutes(t) } }
        val sum = totals.values.sum()
        if (sum <= 0) return null
        return totals.mapValues { (it.value * 100f / sum).roundToInt() }
    }

    fun report(state: AppState, today: LocalDate, days: Int): PhaseReport? {
        val nights = phased(state, today.minusDays(days - 1L), today)
        val share = shares(nights) ?: return null
        val previous = shares(phased(state, today.minusDays(2L * days - 1), today.minusDays(days.toLong())))
        return PhaseReport(
            days = days,
            nights = nights,
            minutes = SleepStageType.entries.associateWith { t -> nights.sumOf { it.phaseMinutes(t) } / nights.size },
            share = share,
            previousShare = previous,
            bestDeep = nights.maxByOrNull { it.phaseMinutes(SleepStageType.DEEP) },
            worstDeep = nights.minByOrNull { it.phaseMinutes(SleepStageType.DEEP) },
        )
    }

    /** How a share sits against the usual range: below, within, above. */
    fun position(type: SleepStageType, percent: Int): Int {
        val r = REFERENCE.getValue(type)
        return when {
            percent < r.low -> -1
            percent > r.high -> 1
            else -> 0
        }
    }

    fun referenceText(type: SleepStageType): String = REFERENCE.getValue(type).let { "repère ${it.low} à ${it.high} %" }

    /**
     * What the phases say, in plain words. Calm when it is only a note; direct when it lasts (at least [MIN_NIGHTS] nights)
     * and could harm health. Never a diagnosis: a watch only estimates the phases.
     */
    fun insights(state: AppState, today: LocalDate): List<Insight> {
        val week = report(state, today, 7)
        val month = report(state, today, 30)
        // The longest period with enough nights is the one that tells something lasting.
        val main = listOfNotNull(month, week).firstOrNull { it.count >= MIN_NIGHTS }
        val out = mutableListOf<Insight>()
        val caveat = "Une montre estime les phases avec une précision limitée : ce n'est pas un diagnostic."
        val last = main?.let { "sur ${it.count} nuits" }
        if (main == null) {
            val any = month ?: week ?: return out
            out += Insight("Avec ${any.count} nuit${if (any.count > 1) "s" else ""} de phases connue${if (any.count > 1) "s" else ""}, c'est un peu tôt pour en tirer une tendance (il en faut au moins $MIN_NIGHTS).", Tone.INFO)
            return out
        }
        val deep = main.share.getValue(SleepStageType.DEEP)
        val rem = main.share.getValue(SleepStageType.REM)
        val light = main.share.getValue(SleepStageType.LIGHT)
        val deepMin = main.minutes.getValue(SleepStageType.DEEP)
        val remMin = main.minutes.getValue(SleepStageType.REM)

        when {
            deep < 10 || deepMin < 45 -> out += Insight(
                "Très peu de sommeil profond $last : ${Sleep.format(deepMin)} par nuit, $deep % (repère 13 à 23 %). Le sommeil profond sert à récupérer physiquement : s'il reste aussi bas, " +
                    "la fatigue, la douleur et les baisses de moral peuvent s'installer. Si ça dure ou si tu te sens épuisé·e malgré tes nuits, parles-en à un médecin. $caveat",
                Tone.WARN,
            )
            deep < 13 -> out += Insight("Sommeil profond un peu bas $last ($deep %, repère 13 à 23 %). Des horaires réguliers, une chambre fraîche et un peu d'activité dans la journée y aident.", Tone.INFO)
            deep > 30 -> out += Insight("Beaucoup de sommeil profond $last ($deep %). Ça arrive après une dette de sommeil ou une grosse fatigue, et les montres le surestiment parfois. Si ça dure, signale-le à un médecin.", Tone.INFO)
        }
        when {
            rem < 15 || remMin < 50 -> out += Insight(
                "Très peu de sommeil paradoxal $last : ${Sleep.format(remMin)} par nuit, $rem % (repère 20 à 25 %). Ce sommeil aide la mémoire et la gestion des émotions : en manquer longtemps " +
                    "pèse sur l'humeur et la concentration. Alcool, certains médicaments et réveils trop tôt le réduisent. Si ça dure, parles-en à un médecin ou à ton pharmacien. $caveat",
                Tone.WARN,
            )
            rem < 20 -> out += Insight("Sommeil paradoxal un peu bas $last ($rem %, repère 20 à 25 %). Il se concentre en fin de nuit : écourter les nuits ou boire de l'alcool le soir le réduit.", Tone.INFO)
            rem > 30 -> out += Insight("Beaucoup de sommeil paradoxal $last ($rem %). C'est parfois lié à un rattrapage de sommeil, à certains médicaments ou à leur arrêt. Si ça dure avec des nuits agitées, signale-le à un médecin.", Tone.INFO)
        }
        if (light > 65) out += Insight("Le sommeil léger domine $last ($light %) : des nuits plutôt superficielles. Bruit, lumière, chaleur ou écrans le soir peuvent y contribuer.", Tone.INFO)

        // Short nights make everything above worse, and last longer than they seem.
        val asleep = main.nights.map { it.asleepMinutes }.average().roundToInt()
        if (asleep < 360) out += Insight(
            "Moins de 6 h de sommeil par nuit en moyenne $last (${Sleep.format(asleep)}). C'est trop court pour la plupart des adultes : attention, mémoire, humeur et tension en souffrent, " +
                "et la somnolence au volant devient un vrai danger. Si tu ne peux pas dormir davantage, ou si tu dors mal malgré le temps passé au lit, consulte.",
            Tone.WARN,
        )

        // A sliding week against the period before.
        main.previousShare?.let { prev ->
            val dDeep = deep - prev.getValue(SleepStageType.DEEP)
            val dRem = rem - prev.getValue(SleepStageType.REM)
            if (dDeep <= -5) out += Insight("Ton sommeil profond a baissé de $dDeep points par rapport à la période d'avant (${prev.getValue(SleepStageType.DEEP)} % → $deep %).", Tone.WARN)
            else if (dDeep >= 5) out += Insight("Ton sommeil profond a gagné $dDeep points par rapport à la période d'avant (${prev.getValue(SleepStageType.DEEP)} % → $deep %).", Tone.GOOD)
            if (dRem <= -5) out += Insight("Ton sommeil paradoxal a baissé de ${-dRem} points par rapport à la période d'avant (${prev.getValue(SleepStageType.REM)} % → $rem %).", Tone.WARN)
        }

        // What the nights noted next to the phases hint at.
        val evenings = main.nights.filter { "Alcool" in it.tags }
        if (evenings.size >= 2 && rem < 22) out += Insight("Tu as noté de l'alcool sur ${evenings.size} de ces nuits : il coupe le sommeil paradoxal et rend les nuits plus légères en fin de nuit.", Tone.INFO)
        val screens = main.nights.filter { "Écrans avant de dormir" in it.tags }
        if (screens.size >= 3 && deep < 15) out += Insight("Des écrans avant de dormir sur ${screens.size} nuits : la lumière retarde l'endormissement et peut raboter le début de nuit, là où le sommeil profond se joue.", Tone.INFO)

        if (out.none { it.tone != Tone.INFO } && listOf(SleepStageType.DEEP, SleepStageType.REM).all { position(it, main.share.getValue(it)) == 0 } && light <= 65) {
            out += Insight("Tes phases de sommeil sont dans les repères habituels $last : léger $light %, profond $deep %, paradoxal $rem %.", Tone.GOOD)
        }
        return out
    }
}
