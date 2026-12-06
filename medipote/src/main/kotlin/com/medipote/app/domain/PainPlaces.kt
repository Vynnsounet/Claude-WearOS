package com.medipote.app.domain

/**
 * A place of the body that can be noted: a zone of the figure (the neck, the lower back, the left knee…) or a finer place inside one (the thumb, the lower lumbar,
 * the Achilles tendon…). [parent] is the zone of the figure a detail belongs to. The id is what is kept in the diary.
 */
data class PainPlace(val id: String, val label: String, val group: PainGroup, val parent: String? = null)

/** Every place the diary knows: the 37 zones of the figure, and about 120 finer places under them. */
object PainPlaces {
    private const val R = "droit"
    private const val L = "gauche"

    /** The zones of the figure, as places. */
    val ZONES: List<PainPlace> = PainZone.entries.map { PainPlace(it.id, it.label, it.group) }

    /** « Pouce droit », « Paume droite »: [label] has {s} where the side goes, and [masculine] says how the word agrees. */
    private fun sided(zoneBase: String, key: String, label: String, masculine: Boolean): List<PainPlace> {
        val right = PainZone.entries.first { it.id == "${zoneBase}_r" }
        val left = PainZone.entries.first { it.id == "${zoneBase}_l" }
        fun word(side: String) = if (masculine || side == L) side else "droite"
        return listOf(
            PainPlace("${right.id}:$key", label.replace("{s}", word(R)), right.group, right.id),
            PainPlace("${left.id}:$key", label.replace("{s}", word(L)), left.group, left.id),
        )
    }

    private fun one(zone: PainZone, key: String, label: String) = PainPlace("${zone.id}:$key", label, zone.group, zone.id)

    val DETAILS: List<PainPlace> = buildList {
        add(one(PainZone.HEAD, "front", "Front")); add(one(PainZone.HEAD, "temple_r", "Tempe droite")); add(one(PainZone.HEAD, "temple_l", "Tempe gauche"))
        add(one(PainZone.HEAD, "top", "Sommet du crâne")); add(one(PainZone.HEAD, "occiput", "Arrière du crâne (occiput)"))
        add(one(PainZone.FACE, "jaw_r", "Mâchoire droite (ATM)")); add(one(PainZone.FACE, "jaw_l", "Mâchoire gauche (ATM)"))
        add(one(PainZone.FACE, "eye_r", "Œil, orbite droite")); add(one(PainZone.FACE, "eye_l", "Œil, orbite gauche"))
        add(one(PainZone.FACE, "ear_r", "Oreille droite")); add(one(PainZone.FACE, "ear_l", "Oreille gauche")); add(one(PainZone.FACE, "sinus", "Sinus (joues, nez)"))
        add(one(PainZone.CERVICAL, "upper", "Base du crâne (cervicales hautes)")); add(one(PainZone.CERVICAL, "lower", "Bas de la nuque (cervicales basses)"))
        add(one(PainZone.CERVICAL, "trap_r", "Trapèze droit")); add(one(PainZone.CERVICAL, "trap_l", "Trapèze gauche"))
        add(one(PainZone.NECK_FRONT, "throat", "Gorge")); add(one(PainZone.NECK_FRONT, "side_r", "Côté droit du cou")); add(one(PainZone.NECK_FRONT, "side_l", "Côté gauche du cou"))
        addAll(sided("p_shoulder", "scapula", "Omoplate {s}", masculine = false)); addAll(sided("p_shoulder", "collar", "Clavicule {s}", masculine = false))
        addAll(sided("p_upper_arm", "biceps", "Biceps {s}", masculine = true)); addAll(sided("p_upper_arm", "triceps", "Triceps {s}", masculine = true))
        addAll(sided("p_elbow", "outer", "Extérieur du coude {s}", masculine = true)); addAll(sided("p_elbow", "inner", "Intérieur du coude {s}", masculine = true))
        addAll(sided("p_wrist", "top", "Dessus du poignet {s}", masculine = true)); addAll(sided("p_wrist", "inner", "Face intérieure du poignet {s}", masculine = true))
        addAll(sided("p_hand", "palm", "Paume {s}", masculine = false)); addAll(sided("p_hand", "back", "Dos de la main {s}", masculine = false))
        addAll(sided("p_hand", "thumb", "Pouce {s}", masculine = true)); addAll(sided("p_hand", "index", "Index {s}", masculine = true))
        addAll(sided("p_hand", "middle", "Majeur {s}", masculine = true)); addAll(sided("p_hand", "ring", "Annulaire {s}", masculine = true))
        addAll(sided("p_hand", "pinky", "Auriculaire {s}", masculine = true))
        add(one(PainZone.CHEST, "sternum", "Sternum")); add(one(PainZone.CHEST, "breast_r", "Sein droit")); add(one(PainZone.CHEST, "breast_l", "Sein gauche"))
        add(one(PainZone.CHEST, "ribs_r", "Côtes droites")); add(one(PainZone.CHEST, "ribs_l", "Côtes gauches"))
        add(one(PainZone.UPPER_ABDOMEN, "center", "Haut du ventre, centre")); add(one(PainZone.UPPER_ABDOMEN, "flank_r", "Flanc droit")); add(one(PainZone.UPPER_ABDOMEN, "flank_l", "Flanc gauche"))
        add(one(PainZone.LOWER_ABDOMEN, "navel", "Autour du nombril")); add(one(PainZone.LOWER_ABDOMEN, "iliac_r", "Bas-ventre droit")); add(one(PainZone.LOWER_ABDOMEN, "iliac_l", "Bas-ventre gauche"))
        add(one(PainZone.PELVIS_FRONT, "groin_r", "Aine droite")); add(one(PainZone.PELVIS_FRONT, "groin_l", "Aine gauche")); add(one(PainZone.PELVIS_FRONT, "pubic", "Pubis"))
        add(one(PainZone.UPPER_BACK, "between", "Entre les omoplates")); add(one(PainZone.UPPER_BACK, "scapula_r", "Omoplate droite (dos)")); add(one(PainZone.UPPER_BACK, "scapula_l", "Omoplate gauche (dos)"))
        add(one(PainZone.MID_BACK, "ribs_r", "Côtes droites (dos)")); add(one(PainZone.MID_BACK, "ribs_l", "Côtes gauches (dos)"))
        add(one(PainZone.LUMBAR, "upper", "Lombaires hautes (L1–L3)")); add(one(PainZone.LUMBAR, "lower", "Lombaires basses (L4–L5)"))
        add(one(PainZone.LUMBAR, "side_r", "Côté droit du bas du dos")); add(one(PainZone.LUMBAR, "side_l", "Côté gauche du bas du dos"))
        add(one(PainZone.SACRUM, "si_r", "Sacro-iliaque droite")); add(one(PainZone.SACRUM, "si_l", "Sacro-iliaque gauche")); add(one(PainZone.SACRUM, "coccyx", "Coccyx"))
        addAll(sided("p_glute", "upper", "Haut du fessier {s}", masculine = true)); addAll(sided("p_glute", "lower", "Bas du fessier {s}", masculine = true))
        addAll(sided("p_hip", "side", "Côté de la hanche {s}", masculine = false)); addAll(sided("p_hip", "groin", "Pli de l'aine {s}", masculine = true))
        addAll(sided("p_thigh", "front", "Devant de la cuisse {s}", masculine = false)); addAll(sided("p_thigh", "back", "Arrière de la cuisse {s}", masculine = false))
        addAll(sided("p_thigh", "outer", "Extérieur de la cuisse {s}", masculine = false)); addAll(sided("p_thigh", "inner", "Intérieur de la cuisse {s}", masculine = false))
        addAll(sided("p_knee", "kneecap", "Rotule {s}", masculine = false)); addAll(sided("p_knee", "hollow", "Creux du genou {s}", masculine = true))
        addAll(sided("p_knee", "inner", "Intérieur du genou {s}", masculine = true)); addAll(sided("p_knee", "outer", "Extérieur du genou {s}", masculine = true))
        addAll(sided("p_calf", "shin", "Tibia {s}", masculine = true)); addAll(sided("p_calf", "calf", "Mollet {s}", masculine = true))
        addAll(sided("p_ankle", "inner", "Cheville {s}, côté intérieur", masculine = false)); addAll(sided("p_ankle", "outer", "Cheville {s}, côté extérieur", masculine = false))
        addAll(sided("p_ankle", "achilles", "Tendon d'Achille {s}", masculine = true))
        addAll(sided("p_foot", "heel", "Talon {s}", masculine = true)); addAll(sided("p_foot", "arch", "Voûte du pied {s}", masculine = false))
        addAll(sided("p_foot", "sole", "Plante du pied {s}", masculine = false)); addAll(sided("p_foot", "top", "Dessus du pied {s}", masculine = true))
        addAll(sided("p_foot", "bigtoe", "Gros orteil {s}", masculine = true)); addAll(sided("p_foot", "toes", "Autres orteils, pied {s}", masculine = true))
    }

    val ALL: List<PainPlace> = ZONES + DETAILS
    private val BY_ID = ALL.associateBy { it.id }

    fun byId(id: String): PainPlace? = BY_ID[id]

    fun childrenOf(zoneId: String): List<PainPlace> = DETAILS.filter { it.parent == zoneId }

    /** The zone of the figure a place belongs to (itself for a zone). */
    fun zoneIdOf(id: String): String? = byId(id)?.let { it.parent ?: it.id }

    /** The places whose name has every word typed (accents and case aside): « genou », « pouce droit », « lombaires basses ». */
    fun search(text: String): List<PainPlace> {
        fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(java.util.Locale.FRANCE), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val words = norm(text).split(Regex("\\s+")).filter { it.length >= 2 }
        if (words.isEmpty()) return emptyList()
        return ALL.filter { p -> norm(p.label).let { n -> words.all { it in n } } }
    }
}
