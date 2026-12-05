package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.PillPack
import com.medipote.app.data.PillType
import com.medipote.app.data.Treatment
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Where in the pack a forgotten pill falls: it decides what to do next (combined pills only). */
enum class PackPhase(val label: String) {
    START("début de plaquette"), MIDDLE("milieu de plaquette"), END("fin de plaquette"), BREAK("pause ou placebos"),
}

/** How late the pill is: inside the time left to take it, past it, or two pills or more. */
enum class Lateness { WITHIN, BEYOND, TWO_OR_MORE }

/** How serious it is, in words and not in colours of alarm: nothing to do, a precaution, or something to do quickly. */
enum class PillTone { FINE, CAUTION, QUICK }

data class PillSituation(
    val type: PillType,
    val phase: PackPhase,
    val lateness: Lateness,
    /** Sex without a condom since the pill was due or in the week before; null when the person does not say. */
    val unprotected: Boolean? = null,
    /** Vomiting within 3 hours of the pill, or heavy diarrhoea: it counts as a forgotten pill. */
    val vomiting: Boolean = false,
)

data class PillAdvice(
    val tone: PillTone,
    val headline: String,
    val steps: List<String>,
    /** Condoms (or no sex) for this many days; 0 when nothing more is needed. */
    val condomDays: Int,
    /** Emergency contraception is to be thought of now. */
    val emergency: Boolean,
    /** Emergency contraception only if there was unprotected sex: said as a condition. */
    val emergencyIfSex: Boolean,
    val skipBreak: Boolean,
    val pregnancyTest: Boolean,
)

/**
 * « J'ai oublié ma pilule »: the usual advice of the French leaflets, by type of pill, by how late, and by where in the pack. It is general, careful
 * and written for a pharmacist to review: the leaflet of the pill and the pharmacist always prevail. Nothing is sent anywhere, nothing of the
 * answers is kept.
 */
object PillMissed {
    /** The national line of the Planning familial: sexuality, contraception, abortion; free and anonymous. */
    const val HELP_NUMBER = "0 800 08 11 11"
    const val HELP_DIAL = "0800081111"

    /** The pill's type: the one chosen, or worked out for what was set up before (desogestrel is known, a rhythm without pause is a progestin-only pill, the rest is combined). */
    fun typeOf(t: Treatment): PillType {
        val pack = t.pill ?: return PillType.UNKNOWN
        pack.type?.let { return it }
        return when {
            t.drugId == "desogestrel" -> PillType.DESOGESTREL
            t.drugId == "levonorgestrel_ee" -> PillType.COMBINED
            pack.breakDays == 0 && !pack.placebo -> PillType.UNKNOWN
            else -> PillType.COMBINED
        }
    }

    /** The limit for taking [scheduled]'s pill without losing protection. */
    fun deadline(scheduled: LocalDateTime, type: PillType): LocalDateTime = scheduled.plusHours(type.windowHours.toLong())

    /** A reminder before the limit: an hour before, half an hour for a 3-hour limit. */
    fun soonAt(scheduled: LocalDateTime, type: PillType): LocalDateTime =
        deadline(scheduled, type).minusMinutes(if (type.windowHours >= 6) 60 else 30)

    fun phase(pack: PillPack, date: LocalDate): PackPhase {
        val pos = pack.position(date) ?: return PackPhase.START
        return when {
            pos >= pack.activeDays -> PackPhase.BREAK
            pos < 7 -> PackPhase.START
            pos >= pack.activeDays - 7 -> PackPhase.END
            else -> PackPhase.MIDDLE
        }
    }

    /** What the app already knows: how late today's pill is, and how many pills were forgotten lately. */
    data class Detected(val lateMinutes: Int?, val missedCount: Int, val pillName: String?)

    fun detect(state: AppState, now: LocalDateTime): Detected {
        val pill = state.treatments.firstOrNull { it.pill != null } ?: return Detected(null, 0, null)
        val logs = state.doseLogs.associateBy { it.key }
        val today = now.toLocalDate()
        var late: Int? = null
        var missed = 0
        for (back in 0..2) {
            val date = today.minusDays(back.toLong())
            for (item in Schedule.itemsOn(listOf(pill), logs, date, now)) {
                when {
                    item.state == DoseState.MISSED -> missed++
                    item.state == DoseState.OVERDUE || item.state == DoseState.DUE ->
                        if (now.isAfter(item.occurrence.scheduled)) late = ChronoUnit.MINUTES.between(item.occurrence.scheduled, now).toInt()
                    else -> Unit
                }
            }
        }
        return Detected(late, missed, pill.displayName)
    }

    /** The answer to « how late? » that fits what the app saw, to pre-select it. */
    fun guess(type: PillType, d: Detected): Lateness? = when {
        d.missedCount >= 2 -> Lateness.TWO_OR_MORE
        d.missedCount == 1 -> Lateness.BEYOND
        d.lateMinutes != null -> if (d.lateMinutes >= type.windowHours * 60) Lateness.BEYOND else Lateness.WITHIN
        else -> null
    }

    fun advise(s: PillSituation): PillAdvice {
        val type = s.type
        val within = s.lateness == Lateness.WITHIN && !s.vomiting
        val steps = mutableListOf<String>()
        if (type.combined && s.phase == PackPhase.BREAK) {
            return PillAdvice(
                PillTone.FINE, "Rien à rattraper",
                listOf(
                    "Un comprimé de la pause ou un placebo ne protège de rien : l'oublier ne change rien.",
                    "Reprends simplement la plaquette suivante le jour prévu, sans retarder.",
                ),
                0, false, false, false, false,
            )
        }
        if (within) {
            steps += "Prends le comprimé oublié maintenant, même si ça fait deux dans la journée."
            steps += "Continue ensuite à l'heure habituelle."
            steps += "Ta protection est maintenue : pas besoin de précaution en plus."
            return PillAdvice(PillTone.FINE, "Tu es dans le délai : ta protection est maintenue", steps, 0, false, false, false, false)
        }
        // Past the time left, two pills or more, or a vomiting: the protection may be lower.
        steps += if (s.lateness == Lateness.TWO_OR_MORE) {
            "Prends maintenant le dernier comprimé oublié, et laisse de côté les autres (jette-les ou garde-les à part)."
        } else {
            "Prends le comprimé oublié maintenant, même si ça fait deux dans la journée."
        }
        steps += "Continue ensuite à l'heure habituelle."
        if (s.vomiting) steps += "Si tu as vomi dans les 3 heures qui ont suivi, ou si la diarrhée est forte : c'est comme un oubli. Reprends-en un tout de suite si tu en as un en plus, et appelle ton pharmacien si ça dure."
        steps += "Utilise un préservatif (ou évite les rapports) pendant 7 jours : ta protection peut être diminuée. Il protège aussi des infections."
        var skip = false
        var emergency = false
        var ifSex = false
        var note: String? = null
        if (type.combined) {
            when (s.phase) {
                PackPhase.START -> { emergency = s.unprotected == true; ifSex = s.unprotected == null }
                PackPhase.MIDDLE ->
                    if (s.lateness == Lateness.TWO_OR_MORE) { emergency = s.unprotected == true; ifSex = s.unprotected == null }
                    else note = "Si tu as pris correctement les 7 comprimés d'avant, pas besoin de contraception d'urgence. Sinon, c'est comme un début de plaquette : en cas de rapport non protégé, demande-la."
                PackPhase.END -> {
                    skip = true
                    steps += "Enchaîne directement avec la plaquette suivante, sans pause ni placebos : finis les comprimés actifs de celle-ci, puis commence l'autre le lendemain."
                    if (s.lateness == Lateness.TWO_OR_MORE) { emergency = s.unprotected == true; ifSex = s.unprotected == null }
                    else note = "Si tu as pris correctement les 7 comprimés d'avant, pas besoin de contraception d'urgence."
                }
                PackPhase.BREAK -> Unit
            }
        } else {
            // A pill without a pause: the protection is lost as soon as the time is past.
            emergency = s.unprotected == true
            ifSex = s.unprotected == null
        }
        note?.let { steps += it }
        val tone = if (emergency) PillTone.QUICK else PillTone.CAUTION
        val head = when {
            emergency -> "Il y a une solution à faire vite : la contraception d'urgence"
            ifSex -> "Une précaution pendant 7 jours, et un point sur le dernier rapport"
            else -> "Une précaution pendant 7 jours"
        }
        return PillAdvice(tone, head, steps, 7, emergency, ifSex, skip, emergency || ifSex)
    }

    // ── Emergency contraception, in plain words ──

    val EMERGENCY: List<String> = listOf(
        "En pharmacie, sans ordonnance. Elle est gratuite pour les mineures.",
        "Le plus tôt est le mieux : le comprimé au lévonorgestrel (Norlevo…) jusqu'à 3 jours après le rapport, celui à l'ulipristal (EllaOne) jusqu'à 5 jours.",
        "Un stérilet au cuivre posé par un professionnel marche aussi, jusqu'à 5 jours.",
        "Si on te donne EllaOne, demande à ton pharmacien quand reprendre ta pilule : il faut parfois attendre quelques jours, avec des préservatifs entre-temps.",
        "Ensuite, fais un test de grossesse 3 semaines après le rapport, ou dès que tes règles ont du retard.",
    )

    const val SOURCES = "Ces repères suivent les consignes générales des notices françaises des pilules (délais de 12 h, 3 h ou 24 h selon le type) et de la contraception d'urgence. " +
        "Ils sont à faire relire par un professionnel de santé. La notice de ta pilule et ton pharmacien passent toujours avant."
}
