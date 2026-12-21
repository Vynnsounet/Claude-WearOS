package com.medipote.app.domain

/** What someone looks for when they breathe on purpose. */
enum class BreathGoal(val emoji: String, val label: String, val hint: String) {
    CALM("🌿", "Me calmer", "Stress, tension, énervement"),
    HEART("💗", "Me détendre", "Un calme qui dure"),
    SLEEP("🌙", "M'endormir", "Ralentir le soir, ou après un réveil"),
    FOCUS("🎯", "Me concentrer", "Reprendre le fil, se centrer"),
    BODY("🤲", "Douleur ou nausée", "Détendre le ventre et le corps"),
    BREATHLESS("💨", "Souffle court", "Quand le souffle est court, sans urgence"),
}

/** One way of breathing: what it is for, how to do it, its rhythm, and what to watch for. */
data class Technique(
    val id: String,
    val goal: BreathGoal,
    val title: String,
    val summary: String,
    val how: String,
    val pattern: BreathPattern,
    val defaultMinutes: Int,
    val caution: String? = null,
)

/** The breathing page: the techniques by goal, the lengths of a session, and the words around them. Support, never a treatment. */
object Breathing {
    val MINUTES = listOf(1, 3, 5, 10)

    const val GENERAL_CAUTION =
        "Respire sans forcer. Si tu as des vertiges, des fourmillements ou le souffle court, reprends une respiration normale. " +
            "Ces exercices aident à se calmer ; ils ne soignent pas."

    const val HOLD_CAUTION =
        "Retenir son souffle est déconseillé en cas de grossesse, de maladie du cœur ou des poumons : choisis plutôt « Apaisante » ou « Souffle qui s'allonge »."

    val TECHNIQUES: List<Technique> = listOf(
        Technique(
            "sigh", BreathGoal.CALM, "Soupir apaisant",
            "Deux inspirations, une longue expiration : l'un des moyens les plus rapides de se calmer.",
            "Inspire par le nez, puis une petite inspiration en plus pour finir de remplir. Souffle longuement par la bouche.",
            BreathPattern("sigh", "Soupir apaisant", "Inspire 2 s, un peu plus 1 s, expire 6 s", 2, 0, 6, 0, topUp = 1), 3,
        ),
        Technique(
            "calm", BreathGoal.CALM, "Apaisante",
            "Expirer plus longtemps qu'on n'inspire, doucement.",
            "Inspire par le nez, souffle plus longtemps par la bouche ou le nez, sans forcer.",
            BreathPattern("calm", "Apaisante", "Inspire 4 s, expire 6 s", 4, 0, 6, 0), 3,
        ),
        Technique(
            "coherence", BreathGoal.HEART, "Cohérence cardiaque",
            "Six respirations par minute, pendant cinq minutes.",
            "Inspire et expire à la même vitesse, par le nez, sans pause.",
            BreathPattern("coherence", "Cohérence cardiaque", "Inspire 5 s, expire 5 s", 5, 0, 5, 0), 5,
        ),
        Technique(
            "sleep-soft", BreathGoal.SLEEP, "Souffle qui s'allonge",
            "Une expiration deux fois plus longue que l'inspiration, sans pause. Écran sombre.",
            "Inspire par le nez, laisse l'air sortir lentement. Pas besoin de chercher le sommeil.",
            BreathPattern("sleep-soft", "Souffle qui s'allonge", "Inspire 4 s, expire 8 s", 4, 0, 8, 0), 5,
        ),
        Technique(
            "sleep478", BreathGoal.SLEEP, "4-7-8",
            "Avec une pause poumons pleins. Écran sombre.",
            "Inspire par le nez, retiens ton souffle sans crispation, puis expire lentement par la bouche.",
            BreathPattern("sleep478", "4-7-8", "Inspire 4 s, retiens 7 s, expire 8 s", 4, 7, 8, 0), 3, HOLD_CAUTION,
        ),
        Technique(
            "box", BreathGoal.FOCUS, "Respiration carrée",
            "Quatre temps égaux, pour se recentrer.",
            "Inspire, retiens, expire, pause : chacun quatre secondes, par le nez.",
            BreathPattern("box", "Respiration carrée", "4 s · 4 s · 4 s · 4 s", 4, 4, 4, 4), 3, HOLD_CAUTION,
        ),
        Technique(
            "belly", BreathGoal.BODY, "Respiration du ventre",
            "Lente, avec une main sur le ventre, pour détendre le corps.",
            "Pose une main sur le ventre : il se gonfle à l'inspiration et se creuse à l'expiration. Épaules relâchées.",
            BreathPattern("belly", "Respiration du ventre", "Inspire 4 s, expire 6 s", 4, 0, 6, 0), 5,
        ),
        Technique(
            "pursed", BreathGoal.BREATHLESS, "Lèvres pincées",
            "Pour reprendre son souffle : expirer comme à travers une paille.",
            "Inspire par le nez, bouche fermée. Souffle doucement les lèvres pincées, deux fois plus longtemps.",
            BreathPattern("pursed", "Lèvres pincées", "Inspire 2 s, expire 4 s", 2, 0, 4, 0), 3,
            "Si l'essoufflement est nouveau, fort, ou s'il s'accompagne d'une douleur dans la poitrine, de lèvres bleutées ou de confusion : appelle le 15. " +
                "Cet exercice ne remplace pas ton traitement.",
        ),
    )

    fun technique(id: String?): Technique? = TECHNIQUES.firstOrNull { it.id == id }

    fun forGoal(goal: BreathGoal): List<Technique> = TECHNIQUES.filter { it.goal == goal }

    fun sessionMillis(minutes: Int): Long = minutes * 60_000L

    /** How full the lungs look, 0.55 (empty) to 1 (full), at a point of the cycle: the circle follows it. */
    fun fill(pattern: BreathPattern, state: BreathState): Float {
        val e = smooth(state.progress)
        val firstTop = if (pattern.topUp > 0) 0.85f else 1f
        return when (state.phase) {
            BreathPhase.INHALE -> 0.55f + (firstTop - 0.55f) * e
            BreathPhase.TOP_UP -> 0.85f + 0.15f * e
            BreathPhase.HOLD_IN -> 1f
            BreathPhase.EXHALE -> 1f - 0.45f * e
            BreathPhase.HOLD_OUT -> 0.55f
        }
    }

    /** Gentle start and end of each movement. */
    fun smooth(x: Float): Float = x * x * (3f - 2f * x)

    /** What is said after a session, once the person says how it went. Calm, never a score. */
    fun afterWords(technique: Technique, feeling: Feeling): String = when (feeling) {
        Feeling.BETTER -> "Garde ce calme un instant avant de repartir."
        Feeling.SAME -> "Ça arrive : une séance ne change pas toujours tout. Essaie une autre façon, ou laisse passer quelques minutes."
        Feeling.NOT_YET -> "Merci d'avoir essayé. Tu peux tenter une autre façon de respirer." +
            if (technique.goal == BreathGoal.BREATHLESS) " Si le souffle reste court ou s'aggrave, appelle le 15." else ""
    }

    enum class Feeling(val label: String) { BETTER("Plus calme"), SAME("Pareil"), NOT_YET("Pas encore") }
}
