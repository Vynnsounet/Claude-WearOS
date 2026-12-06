package com.medipote.app.domain

import com.medipote.app.data.AppState
import com.medipote.app.data.PainEntry
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

enum class PainGroup(val emoji: String, val label: String) {
    HEAD("🧠", "Tête et cou"),
    ARMS("💪", "Épaules et bras"),
    TORSO("🫁", "Torse et ventre"),
    BACK("🦴", "Dos"),
    LEGS("🦵", "Hanches et jambes"),
    WHOLE("🌀", "Partout"),
}

/**
 * A place of the body, fine enough to say « the neck », « the lower back » or « the left knee ». Right and left are the
 * person's own. Each has the views it can be touched on (the figure from the front, from the back).
 */
enum class PainZone(val id: String, val label: String, val group: PainGroup, val views: Set<BodyView>) {
    HEAD("p_head", "Crâne, tête", PainGroup.HEAD, setOf(BodyView.FRONT, BodyView.BACK)),
    FACE("p_face", "Visage, mâchoire", PainGroup.HEAD, setOf(BodyView.FRONT)),
    NECK_FRONT("p_neck_front", "Gorge, devant du cou", PainGroup.HEAD, setOf(BodyView.FRONT)),
    CERVICAL("p_cervical", "Cervicales, nuque", PainGroup.HEAD, setOf(BodyView.BACK)),
    SHOULDER_R("p_shoulder_r", "Épaule droite", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    SHOULDER_L("p_shoulder_l", "Épaule gauche", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    UPPER_ARM_R("p_upper_arm_r", "Bras droit (haut)", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    UPPER_ARM_L("p_upper_arm_l", "Bras gauche (haut)", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    ELBOW_R("p_elbow_r", "Coude droit", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    ELBOW_L("p_elbow_l", "Coude gauche", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    FOREARM_R("p_forearm_r", "Avant-bras droit", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    FOREARM_L("p_forearm_l", "Avant-bras gauche", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    WRIST_R("p_wrist_r", "Poignet droit", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    WRIST_L("p_wrist_l", "Poignet gauche", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    HAND_R("p_hand_r", "Main droite", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    HAND_L("p_hand_l", "Main gauche", PainGroup.ARMS, setOf(BodyView.FRONT, BodyView.BACK)),
    CHEST("p_chest", "Poitrine, thorax", PainGroup.TORSO, setOf(BodyView.FRONT)),
    UPPER_ABDOMEN("p_upper_abdomen", "Ventre (haut)", PainGroup.TORSO, setOf(BodyView.FRONT)),
    LOWER_ABDOMEN("p_lower_abdomen", "Bas-ventre", PainGroup.TORSO, setOf(BodyView.FRONT)),
    PELVIS_FRONT("p_pelvis_front", "Bassin, aine", PainGroup.TORSO, setOf(BodyView.FRONT)),
    UPPER_BACK("p_upper_back", "Dos, haut (dorsales hautes)", PainGroup.BACK, setOf(BodyView.BACK)),
    MID_BACK("p_mid_back", "Dos, milieu (dorsales basses)", PainGroup.BACK, setOf(BodyView.BACK)),
    LUMBAR("p_lumbar", "Bas du dos (lombaires)", PainGroup.BACK, setOf(BodyView.BACK)),
    SACRUM("p_sacrum", "Sacrum, coccyx", PainGroup.BACK, setOf(BodyView.BACK)),
    GLUTE_R("p_glute_r", "Fessier droit", PainGroup.BACK, setOf(BodyView.BACK)),
    GLUTE_L("p_glute_l", "Fessier gauche", PainGroup.BACK, setOf(BodyView.BACK)),
    HIP_R("p_hip_r", "Hanche droite", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    HIP_L("p_hip_l", "Hanche gauche", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    THIGH_R("p_thigh_r", "Cuisse droite", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    THIGH_L("p_thigh_l", "Cuisse gauche", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    KNEE_R("p_knee_r", "Genou droit", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    KNEE_L("p_knee_l", "Genou gauche", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    CALF_R("p_calf_r", "Jambe droite (tibia, mollet)", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    CALF_L("p_calf_l", "Jambe gauche (tibia, mollet)", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    ANKLE_R("p_ankle_r", "Cheville droite", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    ANKLE_L("p_ankle_l", "Cheville gauche", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    FOOT_R("p_foot_r", "Pied droit", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    FOOT_L("p_foot_l", "Pied gauche", PainGroup.LEGS, setOf(BodyView.FRONT, BodyView.BACK)),
    WHOLE("p_whole", "Tout le corps, douleur diffuse", PainGroup.WHOLE, emptySet()),
}

/** When in the day it hurt. */
enum class PainMoment(val label: String, val range: IntRange) {
    NIGHT("La nuit (0 h – 6 h)", 0..5), MORNING("Le matin (6 h – 12 h)", 6..11), AFTERNOON("L'après-midi (12 h – 18 h)", 12..17), EVENING("Le soir (18 h – 24 h)", 18..23);

    companion object {
        fun of(at: LocalDateTime): PainMoment = entries.first { at.hour in it.range }
    }
}

data class PainZoneStat(val zone: PainPlace, val count: Int, val average: Double, val max: Int)

/** The diary over a period, in plain figures: how often, how much, where, when, and what it made hard. */
data class PainSummary(
    val days: Int,
    val entries: Int,
    val daysWithPain: Int,
    val average: Double?,
    val max: Int?,
    /** Notes at 7 out of 10 or more. */
    val strong: Int,
    val zones: List<PainZoneStat>,
    val moments: List<Pair<PainMoment, Int>>,
    val impacts: List<Pair<String, Int>>,
    val kinds: List<Pair<String, Int>>,
)

/**
 * « Mes douleurs »: a diary of where it hurts, when and how much (0 to 10), with as many notes a day as needed, to follow the pain, show it to a doctor and,
 * if it helps, back up a disability file (MDPH). Everything stays on the phone; it goes in a report only when the person sends it.
 */
object Pain {
    const val MAX_INTENSITY = 10
    const val STRONG = 7

    /** What the pain felt like: ids with words. */
    val KINDS: List<Pair<String, String>> = listOf(
        "stabbing" to "Élancement", "burning" to "Brûlure", "pressure" to "Étau, pression", "shock" to "Décharge électrique", "tingling" to "Fourmillements",
        "numb" to "Engourdissement", "cramp" to "Crampe, contracture", "dull" to "Douleur sourde", "throbbing" to "Pulsation", "stiff" to "Raideur",
    )

    /** What it made hard: the daily life the person describes to a doctor or to the MDPH. */
    val IMPACTS: List<Pair<String, String>> = listOf(
        "sleep" to "Dormir", "walk" to "Marcher", "stand" to "Rester debout", "sit" to "Rester assis·e", "carry" to "Porter, soulever", "wash" to "Me laver, m'habiller",
        "cook" to "Cuisiner, faire le ménage", "work" to "Travailler", "drive" to "Conduire", "focus" to "Me concentrer", "stairs" to "Monter des escaliers", "grip" to "Saisir, écrire",
    )

    fun kindLabel(id: String) = KINDS.firstOrNull { it.first == id }?.second ?: id
    fun impactLabel(id: String) = IMPACTS.firstOrNull { it.first == id }?.second ?: id
    fun zoneOf(id: String): PainPlace? = PainPlaces.byId(id)
    fun zoneLabels(ids: List<String>): String = ids.mapNotNull(::zoneOf).joinToString(", ") { it.label }

    /** How much [id] hurt in [e]: its own level, or the note's when they all hurt the same. */
    fun level(e: PainEntry, id: String): Int = e.levels[id] ?: e.intensity

    /** « Cervicales, nuque (6/10), Bas du dos (lombaires) (8/10) » when the places hurt differently; the plain places otherwise. */
    fun placesWithLevels(e: PainEntry): String =
        if (e.levels.isEmpty() || e.zones.map { level(e, it) }.distinct().size <= 1) zoneLabels(e.zones)
        else e.zones.mapNotNull { id -> zoneOf(id)?.let { "${it.label} (${level(e, id)}/10)" } }.joinToString(", ")

    /** « légère », « modérée »… for a note out of 10. */
    fun word(intensity: Int): String = when {
        intensity <= 0 -> "pas de douleur"
        intensity <= 3 -> "légère"
        intensity <= 6 -> "modérée"
        intensity <= 8 -> "forte"
        else -> "très forte"
    }

    fun clean(e: PainEntry): PainEntry {
        val zones = e.zones.filter { zoneOf(it) != null }.distinct()
        val levels = e.levels.filterKeys { it in zones }.mapValues { it.value.coerceIn(0, MAX_INTENSITY) }
        // The note is worth its strongest place.
        val peak = (if (levels.isEmpty()) e.intensity else zones.maxOf { levels[it] ?: e.intensity }).coerceIn(0, MAX_INTENSITY)
        return e.copy(intensity = peak, zones = zones, levels = levels,
        kinds = e.kinds.filter { id -> KINDS.any { it.first == id } }.distinct(),
        impacts = e.impacts.filter { id -> IMPACTS.any { it.first == id } }.distinct(),
        note = e.note.trim().take(300))
    }

    /** Adds or replaces a note; a note without a place is not kept. The diary keeps what the person noted for the last three years. */
    fun save(state: AppState, entry: PainEntry): AppState {
        val e = clean(entry)
        if (e.zones.isEmpty()) return state
        val limit = e.at.minusYears(3)
        val log = (state.painLog.filter { it.id != e.id } + e).filter { !it.at.isBefore(limit) }.sortedByDescending { it.at }
        return state.copy(painLog = log)
    }

    fun delete(state: AppState, id: String): AppState = state.copy(painLog = state.painLog.filter { it.id != id })

    fun on(state: AppState, date: LocalDate): List<PainEntry> = state.painLog.filter { it.at.toLocalDate() == date }.sortedBy { it.at }

    fun between(state: AppState, from: LocalDate, to: LocalDate): List<PainEntry> =
        state.painLog.filter { !it.at.toLocalDate().isBefore(from) && !it.at.toLocalDate().isAfter(to) }.sortedBy { it.at }

    /** The strongest note of each day of the last [days] days (oldest first), null for a day without a note. */
    fun dailyMax(state: AppState, today: LocalDate, days: Int): List<Int?> =
        (days - 1 downTo 0).map { back -> on(state, today.minusDays(back.toLong())).maxOfOrNull { it.intensity } }

    fun summary(state: AppState, today: LocalDate, days: Int): PainSummary {
        val list = between(state, today.minusDays(days - 1L), today)
        // Each place counts with its own level in each note.
        val zones = list.flatMap { e -> e.zones.mapNotNull { id -> zoneOf(id)?.let { it to level(e, id) } } }.groupBy({ it.first }, { it.second })
            .map { (z, v) -> PainZoneStat(z, v.size, v.average(), v.max()) }.sortedWith(compareByDescending<PainZoneStat> { it.count }.thenByDescending { it.average })
        return PainSummary(
            days = days,
            entries = list.size,
            daysWithPain = list.filter { it.intensity > 0 }.map { it.at.toLocalDate() }.distinct().size,
            average = list.takeIf { it.isNotEmpty() }?.map { it.intensity }?.average(),
            max = list.maxOfOrNull { it.intensity },
            strong = list.count { it.intensity >= STRONG },
            zones = zones,
            moments = list.filter { it.intensity > 0 }.groupingBy { PainMoment.of(it.at) }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
            impacts = list.flatMap { it.impacts }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
            kinds = list.flatMap { it.kinds }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
        )
    }

    private fun dec(x: Double) = "%.1f".format(Locale.FRANCE, x)

    /** « 7,5/10 » or « — ». */
    fun avgText(x: Double?): String = x?.let { "${dec(it)}/10" } ?: "—"

    /** The summary in sentences, for the screen and for a doctor. */
    fun lines(s: PainSummary): List<String> = buildList {
        if (s.entries == 0) return@buildList
        add("${s.entries} note${if (s.entries > 1) "s" else ""} sur ${s.daysWithPain} jour${if (s.daysWithPain > 1) "s" else ""} avec douleur (sur ${s.days} jours).")
        add("Intensité moyenne ${avgText(s.average)}, la plus forte ${s.max}/10 ; ${s.strong} note${if (s.strong > 1) "s" else ""} à ${STRONG}/10 ou plus.")
        s.zones.take(5).takeIf { it.isNotEmpty() }?.let { z -> add("Les endroits les plus notés : " + z.joinToString(", ") { "${it.zone.label.lowercase()} (${it.count}, en moyenne ${dec(it.average)}/10)" } + ".") }
        s.moments.firstOrNull()?.let { (m, n) -> add("Le plus souvent : ${m.label.replaceFirstChar { it.lowercase() }} ($n note${if (n > 1) "s" else ""}).") }
        s.impacts.take(4).takeIf { it.isNotEmpty() }?.let { i -> add("Ce que ça a rendu difficile : " + i.joinToString(", ") { "${impactLabel(it.first).lowercase()} (${it.second})" } + ".") }
    }
}
